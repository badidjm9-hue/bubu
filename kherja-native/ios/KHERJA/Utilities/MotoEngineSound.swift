import AVFoundation

/// Motorcycle engine + horn sounds for the splash intro.
///
/// `moto-engine.mp3` (engine loop) and `moto-horn.mp3` (one loud horn
/// blast, played at the start of the video when the motorcycle appears)
/// are bundled in the KHERJA target (see the Resources build phase in
/// `KHERJA.xcodeproj/project.pbxproj`). If a file is ever absent, its
/// sound silently does nothing and the intro continues without it.
/// Nothing is faked or synthesised.
///
/// To replace a sound: swap the real recording in the KHERJA target in
/// Xcode, keeping the same filename (`moto-engine.mp3` / `moto-horn.mp3`).
/// They are then copied into the app bundle and picked up automatically
/// on the next build.
final class MotoEngineSound {
    static let shared = MotoEngineSound()

    private var player: AVAudioPlayer?
    private var hornPlayer: AVAudioPlayer?

    private init() {}

    /// Starts the engine loop. No-op when no `moto-engine.mp3` is bundled.
    func play() {
        guard let url = Bundle.main.url(forResource: "moto-engine", withExtension: "mp3") else {
            return // No sound file bundled — intro plays silently.
        }
        do {
            let player = try AVAudioPlayer(contentsOf: url)
            player.numberOfLoops = -1 // loop while the videos play
            player.volume = 0.8
            player.prepareToPlay()
            player.play()
            self.player = player
        } catch {
            // Corrupt / unreadable file — intro continues silently.
            player = nil
        }
    }

    /// One loud horn blast. No-op when no `moto-horn.mp3` is bundled.
    /// Call it when the video starts, as the motorcycle appears.
    func playHorn() {
        guard let url = Bundle.main.url(forResource: "moto-horn", withExtension: "mp3") else {
            return // No horn file bundled — intro plays without the horn.
        }
        do {
            let hornPlayer = try AVAudioPlayer(contentsOf: url)
            hornPlayer.numberOfLoops = 0 // one blast
            hornPlayer.volume = 1.0 // loud, as the scene demands
            hornPlayer.prepareToPlay()
            hornPlayer.play()
            self.hornPlayer = hornPlayer
        } catch {
            // Corrupt / unreadable file — intro continues silently.
            hornPlayer = nil
        }
    }

    func stop() {
        player?.stop()
        player = nil
        hornPlayer?.stop()
        hornPlayer = nil
    }
}
