package dz.kherja.app.ui.screens.passenger.ai

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Callbacks always arrive on the main thread. */
interface VoiceEngine {
    fun recognizerAvailable(): Boolean
    fun startListening(tags: List<String>, onBegin: () -> Unit, onPartial: (String) -> Unit, onFinal: (String) -> Unit, onProblem: (VoiceProblem) -> Unit)
    fun stopListening()
    /** [onDone] is called when speech ends OR is interrupted; [onProblem] if no voice is installed for the language. */
    fun speak(text: String, tags: List<String>, onDone: () -> Unit, onProblem: (VoiceProblem) -> Unit)
    fun stopSpeaking()
    fun release()
}

/** System on-device/OS speech services only: no API key, no audio leaves the app code (the text goes to the backend, never audio). */
class AndroidVoiceEngine(private val context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: (() -> Unit)? = null

    override fun recognizerAvailable() = SpeechRecognizer.isRecognitionAvailable(context)

    override fun startListening(tags: List<String>, onBegin: () -> Unit, onPartial: (String) -> Unit, onFinal: (String) -> Unit, onProblem: (VoiceProblem) -> Unit) {
        if (!recognizerAvailable()) { onProblem(VoiceProblem.NO_RECOGNIZER); return }
        stopListening()
        val r = try { SpeechRecognizer.createSpeechRecognizer(context) } catch (_: Exception) { onProblem(VoiceProblem.NO_RECOGNIZER); return }
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() = onBegin()
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onPartialResults(b: Bundle?) { first(b)?.let(onPartial) }
            override fun onResults(b: Bundle?) { onFinal(first(b).orEmpty()) }
            override fun onError(error: Int) = onProblem(mapError(error))
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tags.first()) // the hint; the OS falls back itself
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
        }
        try { r.startListening(i) } catch (_: Exception) { onProblem(VoiceProblem.ERROR) }
    }

    private fun first(b: Bundle?) = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()

    override fun stopListening() { recognizer?.let { runCatching { it.cancel(); it.destroy() } }; recognizer = null }

    override fun speak(text: String, tags: List<String>, onDone: () -> Unit, onProblem: (VoiceProblem) -> Unit) {
        val go: () -> Unit = {
            val t = tts
            if (t == null) onProblem(VoiceProblem.NO_TTS) else {
                val ok = tags.any { tag -> val l = Locale.forLanguageTag(tag); val r = t.setLanguage(l); r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED }
                if (!ok) onProblem(VoiceProblem.NO_TTS) else {
                    t.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {}
                        override fun onDone(utteranceId: String?) { main.post(onDone) }
                        @Deprecated("deprecated in API") override fun onError(utteranceId: String?) { main.post(onDone) }
                        override fun onStop(utteranceId: String?, interrupted: Boolean) { main.post(onDone) }
                    })
                    t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "bubu-ai")
                }
            }
        }
        if (ttsReady) { go(); return }
        pending = go
        if (tts == null) tts = TextToSpeech(context) { status ->
            ttsReady = status == TextToSpeech.SUCCESS
            main.post { val p = pending; pending = null; if (!ttsReady) { tts = null; onProblem(VoiceProblem.NO_TTS) } else p?.invoke() }
        }
    }

    override fun stopSpeaking() { runCatching { tts?.stop() } }
    override fun release() { stopListening(); runCatching { tts?.stop(); tts?.shutdown() }; tts = null; ttsReady = false }

    companion object {
        fun mapError(code: Int): VoiceProblem = when (code) {
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> VoiceProblem.NO_PERMISSION
            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER -> VoiceProblem.OFFLINE
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> VoiceProblem.NO_SPEECH
            else -> VoiceProblem.ERROR
        }
    }
}
