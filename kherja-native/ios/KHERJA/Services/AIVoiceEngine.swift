import Foundation
#if !APP_DRIVER
import Speech
import AVFoundation
#endif

// BUBU AI voice, ON DEVICE ONLY: SFSpeechRecognizer (speech -> text) + AVSpeechSynthesizer (text -> speech). No keys, no cloud
// speech SDK of ours; the backend only ever receives TEXT. Passenger app only: the driver binary compiles an empty factory
// (its Info.plist has no microphone / speech usage strings).
// NOT VERIFIED: never compiled against the SDK, never run on a device, microphone / recogniser / voices untested.
// Contract with the caller: every callback is delivered on the MAIN thread.

protocol AIVoiceEngine: AnyObject {
    /// True when a recogniser exists for one of the locale tags (it may still need network).
    func recognizerAvailable(tags: [String]) -> Bool
    /// Asks for speech + microphone permission; `.none` = granted.
    func requestPermission(_ done: @escaping (VoiceProblem) -> Void)
    func startListening(tags: [String], onPartial: @escaping (String) -> Void, onFinal: @escaping (String) -> Void,
                        onProblem: @escaping (VoiceProblem) -> Void)
    func stopListening()
    func speak(_ text: String, tags: [String], onDone: @escaping () -> Void, onProblem: @escaping (VoiceProblem) -> Void)
    func stopSpeaking()
    func releaseAudio()
    /// Set by the owner: reachability, used only to tell "offline" from a generic recogniser error.
    var isOnline: () -> Bool { get set }
}

enum AIVoiceFactory {
    static func make() -> AIVoiceEngine? {
        #if APP_DRIVER
        return nil
        #else
        return SystemVoiceEngine()
        #endif
    }
}

#if !APP_DRIVER
final class SystemVoiceEngine: NSObject, AIVoiceEngine, AVSpeechSynthesizerDelegate {
    var isOnline: () -> Bool = { true }

    private let synth = AVSpeechSynthesizer()
    private let audioEngine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var silenceWork: DispatchWorkItem?
    private var startWork: DispatchWorkItem?
    private var lastText = ""
    private var finished = true
    private var speakDone: (() -> Void)?

    /// Seconds without a new partial before the utterance is closed (iOS never ends a stream on its own).
    private let silenceSeconds = 1.6
    /// Seconds to wait for the first words before reporting "no speech".
    private let noSpeechSeconds = 7.0

    override init() {
        super.init()
        synth.delegate = self
    }

    private func makeRecognizer(_ tags: [String]) -> SFSpeechRecognizer? {
        for tag in tags {
            if let r = SFSpeechRecognizer(locale: Locale(identifier: tag)), r.isAvailable { return r }
        }
        return nil
    }

    func recognizerAvailable(tags: [String]) -> Bool { makeRecognizer(tags) != nil }

    func requestPermission(_ done: @escaping (VoiceProblem) -> Void) {
        SFSpeechRecognizer.requestAuthorization { status in
            guard status == .authorized else {
                DispatchQueue.main.async { done(.noPermission) }
                return
            }
            AVAudioApplication.requestRecordPermission { granted in
                DispatchQueue.main.async { done(granted ? .none : .noPermission) }
            }
        }
    }

    // MARK: Listening

    func startListening(tags: [String], onPartial: @escaping (String) -> Void, onFinal: @escaping (String) -> Void,
                        onProblem: @escaping (VoiceProblem) -> Void) {
        teardownListening()
        guard let recognizer = makeRecognizer(tags) else { onProblem(.noRecognizer); return }
        let req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        // Prefer on-device (private, works offline) when the language supports it; else Apple's server recogniser.
        req.requiresOnDeviceRecognition = recognizer.supportsOnDeviceRecognition
        request = req

        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playAndRecord, mode: .voiceChat, options: [.defaultToSpeaker, .allowBluetooth])
            try session.setActive(true, options: .notifyOthersOnDeactivation)
            let input = audioEngine.inputNode
            let format = input.outputFormat(forBus: 0)
            guard format.sampleRate > 0 else { throw NSError(domain: "bubu.voice", code: 1) }
            input.removeTap(onBus: 0)
            input.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak req] buffer, _ in req?.append(buffer) }
            audioEngine.prepare()
            try audioEngine.start()
        } catch {
            teardownListening()
            onProblem(.error)
            return
        }

        finished = false
        lastText = ""
        let noSpeech = DispatchWorkItem { [weak self] in self?.finish(text: "", onFinal: onFinal) }
        startWork = noSpeech
        DispatchQueue.main.asyncAfter(deadline: .now() + noSpeechSeconds, execute: noSpeech)

        task = recognizer.recognitionTask(with: req) { [weak self] result, error in
            DispatchQueue.main.async {
                guard let self, !self.finished else { return }
                if let result {
                    let text = result.bestTranscription.formattedString
                    if !text.isEmpty {
                        self.startWork?.cancel()
                        self.lastText = text
                        onPartial(text)
                        self.armSilence(onFinal)
                    }
                    if result.isFinal { self.finish(text: text.isEmpty ? self.lastText : text, onFinal: onFinal); return }
                }
                if let error {
                    if !self.lastText.isEmpty { self.finish(text: self.lastText, onFinal: onFinal); return }
                    let ns = error as NSError
                    if ns.code == 1110 { self.finish(text: "", onFinal: onFinal); return }   // "No speech detected"
                    self.teardownListening()
                    onProblem(self.isOnline() ? .error : .offline)
                }
            }
        }
    }

    private func armSilence(_ onFinal: @escaping (String) -> Void) {
        silenceWork?.cancel()
        let work = DispatchWorkItem { [weak self] in
            guard let self, !self.finished else { return }
            self.request?.endAudio()
            // The recogniser normally answers with isFinal; if it never does, close with what we have.
            DispatchQueue.main.asyncAfter(deadline: .now() + 2.0) { [weak self] in
                guard let self, !self.finished else { return }
                self.finish(text: self.lastText, onFinal: onFinal)
            }
        }
        silenceWork = work
        DispatchQueue.main.asyncAfter(deadline: .now() + silenceSeconds, execute: work)
    }

    private func finish(text: String, onFinal: (String) -> Void) {
        guard !finished else { return }
        teardownListening()
        onFinal(text)
    }

    private func teardownListening() {
        finished = true
        silenceWork?.cancel(); silenceWork = nil
        startWork?.cancel(); startWork = nil
        if audioEngine.isRunning { audioEngine.stop() }
        audioEngine.inputNode.removeTap(onBus: 0)
        request?.endAudio()
        task?.cancel()
        request = nil
        task = nil
    }

    func stopListening() { teardownListening() }

    // MARK: Speaking

    func speak(_ text: String, tags: [String], onDone: @escaping () -> Void, onProblem: @escaping (VoiceProblem) -> Void) {
        stopSpeaking()
        var voice: AVSpeechSynthesisVoice?
        for tag in tags {
            if let v = AVSpeechSynthesisVoice(language: tag) { voice = v; break }
        }
        guard let voice else { onProblem(.noTTS); return }
        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playAndRecord, mode: .voiceChat, options: [.defaultToSpeaker, .allowBluetooth])
        try? session.setActive(true, options: .notifyOthersOnDeactivation)
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = voice
        speakDone = onDone
        synth.speak(utterance)
    }

    func stopSpeaking() {
        speakDone = nil
        if synth.isSpeaking { synth.stopSpeaking(at: .immediate) }
    }

    func releaseAudio() {
        teardownListening()
        stopSpeaking()
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    // MARK: AVSpeechSynthesizerDelegate

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) {
        DispatchQueue.main.async { [weak self] in
            let done = self?.speakDone
            self?.speakDone = nil
            done?()
        }
    }

    func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) {
        DispatchQueue.main.async { [weak self] in self?.speakDone = nil }
    }
}
#endif
