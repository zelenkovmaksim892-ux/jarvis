package com.jarvis.assistant.voice

import android.content.Context
import com.jarvis.assistant.CLOUD_VOICES
import com.jarvis.assistant.Settings

interface VoiceEngine {
    /** Speak [text], replacing anything currently being said. [onDone] runs on the main thread. */
    fun speak(text: String, onDone: () -> Unit)
    fun shutdown()
}

/**
 * Routes Cyrillic replies to Android's Russian system TTS. The bundled Kokoro model is English-only,
 * so sending Russian text to it produces the wrong language. Russian speech uses the phone's
 * installed voice and does not require a paid API key.
 */
class Speaker(context: Context) {
    private val app = context.applicationContext
    private val settings = Settings(app)
    private val system by lazy { SystemVoice(app) }
    private val cloud by lazy { CloudVoice() }
    private var usedSystem = false
    private var usedCloud = false
    @Volatile private var lastWasRussian = false
    @Volatile private var lastUsedCloud = false
    @Volatile private var lastUsedSystem = false
    @Volatile private var measurable = false

    val usingKokoro get() = settings.voiceEngine == "kokoro" && kokoroReady && settings.speechLanguage != "ru"
    private val kokoroReady get() = Kokoro.isInstalled(app) && !Kokoro.failed

    private fun isRussianText(text: String): Boolean = text.any { it in '\u0400'..'\u04FF' }

    private fun cloudConfig() = CLOUD_VOICES.firstOrNull { it.id == settings.voiceEngine }?.let { preset ->
        settings.cloudVoice(preset.id).takeIf { !preset.needsKey || it.apiKey.isNotBlank() }
    }

    val lastError: String?
        get() = when {
            lastWasRussian -> system.lastError
            lastUsedCloud -> cloud.lastError
            lastUsedSystem -> system.lastError
            else -> Kokoro.lastError
        }

    fun speak(text: String, onDone: () -> Unit = {}) {
        lastWasRussian = isRussianText(text)
        lastUsedCloud = false
        lastUsedSystem = false
        // Kokoro's bundled model is English-only. Russian must never be sent to it or to a
        // cloud provider just because the user selected one for English speech.
        if (isRussianText(text)) {
            speakSystem(text, onDone)
            return
        }
        val config = cloudConfig()
        if (config != null) {
            usedCloud = true
            lastUsedCloud = true
            measurable = true
            cloud.speak(config, text, settings.voiceSpeed, onDone) { speakLocally(text, onDone) }
        } else {
            speakLocally(text, onDone)
        }
    }

    private fun speakSystem(text: String, onDone: () -> Unit) {
        usedSystem = true
        lastUsedSystem = true
        measurable = false
        system.speak(text, onDone)
    }

    private fun speakLocally(text: String, onDone: () -> Unit) {
        if (kokoroReady && settings.voiceEngine != "system") {
            lastUsedSystem = false
            measurable = true
            Kokoro.speak(app, text, settings.kokoroSpeaker, settings.voiceSpeed, onDone)
        } else {
            speakSystem(text, onDone)
        }
    }

    fun prepare(text: String) {
        if (!isRussianText(text) && cloudConfig() == null && kokoroReady && settings.voiceEngine != "system") {
            Kokoro.prepare(app, text, settings.kokoroSpeaker, settings.voiceSpeed)
        }
    }

    fun warmUp() { if (usingKokoro) Kokoro.warmUp(app) }

    fun stop() {
        Kokoro.stop()
        if (usedCloud) cloud.stop()
        if (usedSystem) system.stop()
    }

    fun level(): Float? = when {
        measurable -> AudioOut.level()
        usedSystem -> system.level()
        else -> null
    }

    fun shutdown() {
        stop()
        if (usedSystem) system.shutdown()
    }
}
