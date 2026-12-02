package com.jarvis.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.exp

/** Android's built-in text-to-speech. Completion callbacks run on the main thread. */
class SystemVoice(context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, () -> Unit>()
    private val pendingText = ConcurrentHashMap<String, String>()
    @Volatile private var lastSpeechLevel = 0f
    @Volatile private var lastSpeechLevelAt = 0L
    @Volatile private var activeUtteranceId: String? = null
    @Volatile var lastError: String? = null
        private set
    private var initDone = false
    private var ready = false
    private val queued = mutableListOf<Pair<String, () -> Unit>>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            initDone = true
            ready = status == TextToSpeech.SUCCESS
            lastError = if (ready) null else "Системный синтезатор речи Android не удалось запустить."
            queued.forEach { (t, cb) -> if (ready) speak(t, cb) else cb() }
            queued.clear()
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                activeUtteranceId = utteranceId
                lastSpeechLevel = 0.18f
                lastSpeechLevelAt = SystemClock.elapsedRealtime()
            }
            override fun onRangeStart(utteranceId: String?, start: Int, end: Int, frame: Int) {
                if (utteranceId != activeUtteranceId) return
                val spoken = utteranceId?.let { pendingText[it] } ?: return
                val from = start.coerceIn(0, spoken.length)
                val to = end.coerceIn(from, spoken.length)
                val chunk = spoken.substring(from, to).lowercase(Locale.ROOT)
                val vowels = chunk.count { it in "аеёиоуыэюяaeiou" }
                val consonants = chunk.count { it.isLetter() } - vowels
                lastSpeechLevel = (0.16f + vowels * 0.10f + consonants.coerceAtLeast(0) * 0.025f).coerceIn(0.18f, 0.82f)
                lastSpeechLevelAt = SystemClock.elapsedRealtime()
            }
            override fun onStop(utteranceId: String?, interrupted: Boolean) {
                val key = utteranceId ?: return
                pending.remove(key)
                pendingText.remove(key)
                if (activeUtteranceId == key) {
                    activeUtteranceId = null
                    lastSpeechLevel = 0f
                    lastSpeechLevelAt = 0L
                }
            }
            override fun onDone(utteranceId: String?) = finish(utteranceId)
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                lastError = "Системный синтезатор речи завершил озвучку с ошибкой."
                finish(utteranceId)
            }
            override fun onError(utteranceId: String?, errorCode: Int) {
                lastError = "Ошибка системной озвучки Android (код $errorCode)."
                finish(utteranceId)
            }
        })
    }

    private fun finish(id: String?) {
        val key = id ?: return
        pendingText.remove(key)
        if (activeUtteranceId == key) {
            activeUtteranceId = null
            lastSpeechLevel = 0f
            lastSpeechLevelAt = 0L
        }
        val cb = pending.remove(key) ?: return
        main.post(cb)
    }

    override fun speak(text: String, onDone: () -> Unit) {
        main.post {
            if (!initDone) { queued += text to onDone; return@post }
            if (!ready) { onDone(); return@post }

            // Select a Russian voice for Cyrillic replies; keep the phone locale for other text.
            val locale = if (text.any { it in '\u0400'..'\u04FF' }) {
                Locale.forLanguageTag("ru-RU")
            } else {
                Locale.getDefault()
            }
            val availability = tts.isLanguageAvailable(locale)
            if (availability >= TextToSpeech.LANG_AVAILABLE) {
                tts.language = locale
            } else if (locale.language == "ru") {
                // Do not silently pronounce Russian text with an unrelated English voice.
                lastError = "На устройстве не найден установленный русский голос. Добавьте русский голос в настройках синтеза речи Android."
                onDone()
                return@post
            }
            lastError = null

            val id = UUID.randomUUID().toString()
            pending[id] = onDone
            pendingText[id] = text
            val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            if (result == TextToSpeech.ERROR) {
                lastError = "Android не смог начать воспроизведение синтезированной речи."
                finish(id)
            }
        }
    }

    /** Approximate speech envelope driven by Android TTS word/character range callbacks. */
    fun level(): Float? {
        val at = lastSpeechLevelAt
        if (at == 0L) return null
        val age = (SystemClock.elapsedRealtime() - at).coerceAtLeast(0L)
        if (age > 500L) return null
        return (lastSpeechLevel * exp(-age / 260f)).coerceIn(0f, 1f)
    }

    fun stop() {
        pending.clear()
        pendingText.clear()
        queued.clear()
        activeUtteranceId = null
        lastSpeechLevel = 0f
        lastSpeechLevelAt = 0L
        tts.stop()
    }

    override fun shutdown() {
        stop()
        tts.shutdown()
    }
}
