package com.jarvis.assistant.voice

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.jarvis.assistant.router.AlternativePicker
import com.jarvis.assistant.router.FastCommandRouter
import com.jarvis.assistant.router.MemoryIntentParser
import com.jarvis.assistant.tasks.TaskControl

/** One-shot transcription of what the user says after the wake word. Must be used on the main thread. */
class CommandListener(private val context: Context) {
    private var recognizer: SpeechRecognizer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var timeoutRunnable: Runnable? = null
    private var fallbackRunnable: Runnable? = null
    private var generation = 0

    fun listen(onResult: (String?) -> Unit) = listen(null, DEFAULT_MAX_DURATION_MS, onResult)

    /** [language] is an optional BCP-47 tag, for example "ru-RU" or "en-US". */
    fun listen(language: String?, onResult: (String?) -> Unit) =
        listen(language, DEFAULT_MAX_DURATION_MS, onResult)

    /** Stops Android's recognizer at [maxDurationMs], even if it never reports an endpoint. */
    fun listen(language: String?, maxDurationMs: Long, onResult: (String?) -> Unit) {
        cancel()
        val currentGeneration = generation
        if (!SpeechRecognizer.isRecognitionAvailable(context)) { onResult(null); return }
        val r = SpeechRecognizer.createSpeechRecognizer(context)
        recognizer = r
        var delivered = false
        fun deliver(text: String?) {
            if (currentGeneration != generation || delivered) return
            delivered = true
            timeoutRunnable?.let(handler::removeCallbacks)
            fallbackRunnable?.let(handler::removeCallbacks)
            timeoutRunnable = null
            fallbackRunnable = null
            r.destroy()
            if (recognizer === r) recognizer = null
            onResult(text)
        }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onResults(results: Bundle?) {
                // Google returns several guesses. Take the first one Jarvis can act on, not just the first one.
                val alternatives = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                deliver(
                    AlternativePicker.pick(alternatives) { text ->
                        FastCommandRouter.parse(text) != null || MemoryIntentParser.parse(text) != null || TaskControl.parse(text) != null
                    },
                )
            }
            override fun onError(error: Int) = deliver(null)
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: Bundle?) = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1000L)
        if (language != null) {
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, language)
        }
        val timeout = Runnable {
            if (currentGeneration != generation || delivered) return@Runnable
            runCatching { r.stopListening() }
            val fallback = Runnable { deliver(null) }
            fallbackRunnable = fallback
            handler.postDelayed(fallback, RESULT_GRACE_MS)
        }
        timeoutRunnable = timeout
        handler.postDelayed(timeout, maxDurationMs.coerceIn(MIN_MAX_DURATION_MS, MAX_DURATION_MS))
        r.startListening(intent)
    }

    fun cancel() {
        generation++
        timeoutRunnable?.let(handler::removeCallbacks)
        fallbackRunnable?.let(handler::removeCallbacks)
        timeoutRunnable = null
        fallbackRunnable = null
        recognizer?.destroy()
        recognizer = null
    }

    companion object {
        private const val DEFAULT_MAX_DURATION_MS = 20_000L
        private const val MIN_MAX_DURATION_MS = 1_000L
        private const val MAX_DURATION_MS = 60_000L
        private const val RESULT_GRACE_MS = 2_000L
    }
}
