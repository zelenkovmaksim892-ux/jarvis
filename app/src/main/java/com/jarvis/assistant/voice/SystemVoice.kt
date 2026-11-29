package com.jarvis.assistant.voice

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** Android's built-in text-to-speech. Completion callbacks run on the main thread. */
class SystemVoice(context: Context) : VoiceEngine {
    private val main = Handler(Looper.getMainLooper())
    private val pending = ConcurrentHashMap<String, () -> Unit>()
    private var initDone = false
    private var ready = false
    private var languageReady = true
    @Volatile var lastError: String? = null
        private set
    @Volatile private var languageTag = Locale.getDefault().toLanguageTag()
    private val queued = mutableListOf<Pair<String, () -> Unit>>()

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            initDone = true
            ready = status == TextToSpeech.SUCCESS
            if (ready) applyLanguage() else lastError = "Android не смог запустить системный синтез речи."
            queued.forEach { (t, cb) -> if (ready) speak(t, cb) else cb() }
            queued.clear()
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) = Unit
            override fun onDone(utteranceId: String?) { lastError = null; finish(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { lastError = "Системный синтез речи завершился с ошибкой."; finish(utteranceId) }
            override fun onError(utteranceId: String?, errorCode: Int) { lastError = "Системный синтез речи завершился с ошибкой ($errorCode)."; finish(utteranceId) }
        })
    }

    fun setLanguage(tag: String) {
        main.post {
            languageTag = tag
            if (initDone && ready) applyLanguage()
        }
    }

    private fun applyLanguage() {
        val locale = Locale.forLanguageTag(languageTag)
        val result = tts.setLanguage(locale)
        languageReady = result != TextToSpeech.LANG_MISSING_DATA && result != TextToSpeech.LANG_NOT_SUPPORTED
        lastError = if (languageReady) null else "На устройстве не установлен голос для языка ${locale.displayLanguage}. Установите его в настройках синтеза речи Android."
    }

    private fun finish(id: String?) {
        val cb = id?.let { pending.remove(it) } ?: return
        main.post(cb)
    }

    override fun speak(text: String, onDone: () -> Unit) {
        main.post {
            if (!initDone) { queued += text to onDone; return@post }
            if (!ready || !languageReady) { onDone(); return@post }
            val id = UUID.randomUUID().toString()
            pending[id] = onDone
            val result = tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
            if (result == TextToSpeech.ERROR) {
                pending.remove(id)
                lastError = "Android не смог произнести ответ системным голосом."
                onDone()
            }
        }
    }

    /** Stops speaking. Callbacks for the interrupted speech are dropped. */
    fun stop() {
        pending.clear()
        queued.clear()
        tts.stop()
    }

    override fun shutdown() {
        tts.stop()
        tts.shutdown()
    }
}
