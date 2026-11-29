package com.jarvis.assistant

import android.content.Context
import android.annotation.SuppressLint
import android.util.Log
import com.jarvis.assistant.ai.AiMode
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.security.SecureRandom

/** The kind of wire API a provider speaks. */
enum class ApiKind { ANTHROPIC, OPENAI_COMPATIBLE }

/** A built-in provider preset. Every field except [kind] can be overridden by the user. */
data class ProviderPreset(
    val id: String,
    val label: String,
    val kind: ApiKind,
    val defaultBaseUrl: String,
    val defaultModel: String,
    val needsKey: Boolean,
    /** Lock the model to a provider-guaranteed free route; users cannot switch to paid model IDs. */
    val freeOnly: Boolean = false,
)

val PROVIDERS = listOf(
    ProviderPreset("anthropic", "Claude (Anthropic)", ApiKind.ANTHROPIC, "https://api.anthropic.com", "claude-opus-5-5", true),
    ProviderPreset("openai", "OpenAI", ApiKind.OPENAI_COMPATIBLE, "https://api.openai.com/v1", "gpt-5", true),
    ProviderPreset("lmstudio", "LM Studio (local)", ApiKind.OPENAI_COMPATIBLE, "http://127.0.0.1:1234/v1", "local-model", false),
    ProviderPreset("ollama", "Ollama (local)", ApiKind.OPENAI_COMPATIBLE, "http://127.0.0.1:11434/v1", "qwen2.5:14b", false),
    ProviderPreset("openrouter", "OpenRouter", ApiKind.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "anthropic/claude-opus-5-5", true),
    ProviderPreset("openrouter-free", "OpenRouter Free", ApiKind.OPENAI_COMPATIBLE, "https://openrouter.ai/api/v1", "nvidia/nemotron-3.5-super-vl:free", true, freeOnly = true),
    ProviderPreset("gemini", "Google Gemini", ApiKind.OPENAI_COMPATIBLE, "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", true),
    ProviderPreset("gemini-free", "Google Gemini Free", ApiKind.OPENAI_COMPATIBLE, "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-3.8-flash", true, freeOnly = true),
    ProviderPreset("groq", "Groq", ApiKind.OPENAI_COMPATIBLE, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", true),
    ProviderPreset("custom", "Custom (OpenAI-compatible)", ApiKind.OPENAI_COMPATIBLE, "http://localhost:8080/v1", "", false),
)

/** A model the user has saved. Several can exist; one is primary, the rest are fallbacks in order. */
data class ModelProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val providerId: String,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val effort: String = "medium",
) {
    val preset get() = PROVIDERS.firstOrNull { it.id == providerId } ?: PROVIDERS.last()
    fun toConfig() = ProviderConfig(preset, baseUrl, apiKey, if (preset.freeOnly) preset.defaultModel else model, if (preset.kind == ApiKind.ANTHROPIC) effort else "")

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("provider", providerId).put("base", baseUrl)
        .put("key", apiKey).put("model", model).put("effort", effort)

    companion object {
        fun fromJson(o: JSONObject) = ModelProfile(
            o.getString("id"), o.optString("name"), o.optString("provider", "custom"), o.optString("base"),
            o.optString("key"), o.optString("model"), o.optString("effort", "medium"),
        )
    }
}

/** Resolved settings for the provider the agent should talk to. */
data class ProviderConfig(
    val preset: ProviderPreset,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    /** Claude only: "low" | "medium" | "high" | "xhigh" | "max" | "" (omit). */
    val effort: String,
)

class Settings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    private val secretStore = SecretStore()

    init {
        // Migrate every legacy plaintext credential as soon as Settings is opened, not only when a screen uses it.
        migrateLegacyProvider()
        CLOUD_VOICES.forEach { voice ->
            val legacyKey = "tts_${voice.id}_key"
            if (prefs.contains(legacyKey)) readSecret("tts_${voice.id}_key_secure", legacyKey)
        }
        if (prefs.contains("runtime_key")) readSecret("runtime_key_secure", "runtime_key")
        // The bundled Kokoro model is English-only. Jarvis is Russian-first, so migrate old defaults to system TTS.
        if (prefs.getString("voice_engine", "system") == "kokoro") {
            prefs.edit().putString("voice_engine", "system").apply()
        }
        if (!prefs.getBoolean("speech_lang_ru_default_migrated", false)) {
            prefs.edit().putString("speech_lang", "ru").putBoolean("speech_lang_ru_default_migrated", true).apply()
        }
    }

    var maxSteps: Int
        get() = prefs.getInt("max_steps", 40)
        set(v) = prefs.edit().putInt("max_steps", v).apply()

    /** Whether the model may request screenshots (needs a vision-capable model and Android 11+). */
    var allowScreenshots: Boolean
        get() = prefs.getBoolean("screenshots", true)
        set(v) = prefs.edit().putBoolean("screenshots", v).apply()

    var customWakePhrase: String
        get() = prefs.getString("custom_wake_phrase", "").orEmpty()
            .let { if (it.equals("Hey Jarvis", ignoreCase = true)) "" else it }
        set(v) = prefs.edit().putString("custom_wake_phrase", v).apply()

    val wakePromptPhrase get() = customWakePhrase.ifEmpty { com.jarvis.assistant.voice.WakePhrase.DEFAULT }

    var wakeWordEnabled: Boolean
        get() = prefs.getBoolean("wake_enabled", true)
        set(v) = prefs.edit().putBoolean("wake_enabled", v).apply()

    /** Whether the user has Jarvis switched on. Only the user changes this, so "Turn off" sticks. */
    var switchedOn: Boolean
        get() = prefs.getBoolean("switched_on", false)
        set(v) = prefs.edit().putBoolean("switched_on", v).apply()

    var startOnBoot: Boolean
        get() = prefs.getBoolean("boot", false)
        set(v) = prefs.edit().putBoolean("boot", v).apply()

    /** Free-form facts the agent should know, e.g. "My wife is saved as 'Amaka' in WhatsApp". */
    var personalNotes: String
        get() = prefs.getString("notes", "")!!
        set(v) = prefs.edit().putString("notes", v).apply()

    /** The user's own app tips, one per line as "App name: tip". See [com.jarvis.assistant.agent.AppTips]. */
    var appTips: String
        get() = prefs.getString("app_tips", "")!!
        set(v) = prefs.edit().putString("app_tips", v).apply()

    /** Show the task island at the top of the screen while Jarvis works. */
    var showIsland: Boolean
        get() = prefs.getBoolean("island", true)
        set(v) = prefs.edit().putBoolean("island", v).apply()

    var onboarded: Boolean
        get() = prefs.getBoolean("onboarded", false)
        set(v) = prefs.edit().putBoolean("onboarded", v).apply()

    // ---- Models ----

    /** Try the next saved model if the primary one fails mid-task. */
    var fallbackEnabled: Boolean
        get() = prefs.getBoolean("fallback", true)
        set(v) = prefs.edit().putBoolean("fallback", v).apply()

    fun profiles(): List<ModelProfile> {
        migrateLegacyProvider()
        val arr = JSONArray(readProfilesPayload())
        return (0 until arr.length()).map { ModelProfile.fromJson(arr.getJSONObject(it)) }
    }

    var primaryId: String?
        get() = prefs.getString("primary", null)?.takeIf { id -> profiles().any { it.id == id } } ?: profiles().firstOrNull()?.id
        set(v) = prefs.edit().putString("primary", v).apply()

    fun primary(): ModelProfile? = profiles().let { all -> all.firstOrNull { it.id == primaryId } ?: all.firstOrNull() }

    /** Primary first, then the others in the order they were added. */
    fun modelsInOrder(): List<ModelProfile> {
        val all = profiles()
        val p = primary() ?: return all
        return listOf(p) + all.filter { it.id != p.id }
    }

    fun saveProfile(profile: ModelProfile) {
        val all = profiles().toMutableList()
        val i = all.indexOfFirst { it.id == profile.id }
        if (i >= 0) all[i] = profile else all += profile
        writeProfiles(all)
        if (all.size == 1) primaryId = profile.id
    }

    fun deleteProfile(id: String) {
        writeProfiles(profiles().filter { it.id != id })
        if (prefs.getString("primary", null) == id) primaryId = profiles().firstOrNull()?.id
    }

    private fun writeProfiles(list: List<ModelProfile>) {
        val serialized = JSONArray(list.map { it.toJson() }).toString()
        prefs.edit()
            .putString("profiles_secure", secretStore.encrypt(serialized))
            .remove("profiles")
            .apply()
    }

    /** Encrypt credentials from older plaintext preference formats before using them. */
    private fun migrateLegacyProvider() {
        if (prefs.contains("profiles_secure")) {
            val hasLegacyCopies = prefs.contains("profiles") ||
                PROVIDERS.any { prefs.contains("p.${it.id}.key") }
            if (!hasLegacyCopies) return
            // A valid non-empty encrypted profile list is authoritative. Never replace it with stale plaintext.
            val encrypted = prefs.getString("profiles_secure", null)
            val existing = runCatching { JSONArray(secretStore.decrypt(encrypted.orEmpty())) }.getOrNull()
            if (existing != null && existing.length() > 0) {
                val editor = prefs.edit().remove("profiles")
                PROVIDERS.forEach { editor.remove("p.${it.id}.key") }
                editor.apply()
                return
            }
            // An empty secure list can be created by a fresh install/test before legacy preferences are restored.
            // Fall through and migrate those legacy profiles instead of silently deleting the only saved credentials.
            if (existing != null) prefs.edit().remove("profiles_secure").apply()
            else return // Keep unreadable encrypted data and plaintext recovery copies intact.
        }

        // A previous version stored the whole profile list, including API keys, as plaintext JSON.
        val legacyProfiles = prefs.getString("profiles", null)
        if (legacyProfiles != null) {
            val legacyArray = JSONArray(legacyProfiles)
            val migrated = (0 until legacyArray.length())
                .map { ModelProfile.fromJson(legacyArray.getJSONObject(it)) }
                .toMutableList()
            // Preserve old provider keys that were never represented in the newer profile list.
            PROVIDERS.forEach { provider ->
                val legacyKey = prefs.getString("p.${provider.id}.key", "").orEmpty()
                if (legacyKey.isNotBlank() && migrated.none { it.providerId == provider.id }) {
                    val model = prefs.getString("p.${provider.id}.model", null) ?: provider.defaultModel
                    migrated += ModelProfile(
                        name = provider.label.substringBefore(" ("), providerId = provider.id,
                        baseUrl = prefs.getString("p.${provider.id}.base", null) ?: provider.defaultBaseUrl,
                        apiKey = legacyKey, model = model,
                        effort = prefs.getString("p.${provider.id}.effort", "medium").orEmpty().ifEmpty { "medium" },
                    )
                }
            }
            val encryptedProfiles = JSONArray(migrated.map { it.toJson() }).toString()
            val editor = prefs.edit()
                .putString("profiles_secure", secretStore.encrypt(encryptedProfiles))
                .remove("profiles")
            PROVIDERS.forEach { editor.remove("p.${it.id}.key") }
            editor.apply()
            return
        }

        // The oldest version stored one plaintext key per provider.
        val migrated = PROVIDERS.mapNotNull { p ->
            val key = prefs.getString("p.${p.id}.key", "")!!
            val model = prefs.getString("p.${p.id}.model", null)
            if (key.isBlank() && (p.needsKey || model == null)) return@mapNotNull null
            ModelProfile(
                name = p.label.substringBefore(" ("), providerId = p.id,
                baseUrl = prefs.getString("p.${p.id}.base", null) ?: p.defaultBaseUrl, apiKey = key,
                model = model ?: p.defaultModel, effort = prefs.getString("p.${p.id}.effort", "medium")!!.ifEmpty { "medium" },
            )
        }
        val legacyPrimary = prefs.getString("provider", null)
        val editor = prefs.edit()
            .putString("profiles_secure", secretStore.encrypt(JSONArray(migrated.map { it.toJson() }).toString()))
            .putString("primary", migrated.firstOrNull { it.providerId == legacyPrimary }?.id ?: migrated.firstOrNull()?.id)
        PROVIDERS.forEach { editor.remove("p.${it.id}.key") }
        editor.apply()
    }

    private fun readProfilesPayload(): String {
        val encrypted = prefs.getString("profiles_secure", null)
            ?: throw IllegalStateException("Secure model storage was not initialized")
        try {
            return secretStore.decrypt(encrypted)
        } catch (original: Exception) {
            // If a readable legacy copy exists, recover it rather than discarding the user's saved providers.
            val hasLegacy = prefs.contains("profiles") ||
                PROVIDERS.any { prefs.contains("p.${it.id}.key") }
            if (!hasLegacy) throw original
            prefs.edit().remove("profiles_secure").apply()
            migrateLegacyProvider()
            val recovered = prefs.getString("profiles_secure", null)
                ?: throw IllegalStateException("Legacy provider data could not be recovered", original)
            return secretStore.decrypt(recovered)
        }
    }

    private fun readSecret(secureKey: String, legacyKey: String): String {
        val encrypted = prefs.getString(secureKey, null)
        if (encrypted != null) {
            try {
                val value = secretStore.decrypt(encrypted)
                if (prefs.contains(legacyKey)) prefs.edit().remove(legacyKey).apply()
                return value
            } catch (original: Exception) {
                val legacy = prefs.getString(legacyKey, null)
                if (!legacy.isNullOrEmpty()) {
                    writeSecret(secureKey, legacyKey, legacy)
                    return legacy
                }
                if (legacy != null) prefs.edit().remove(legacyKey).apply()
                Log.w("JarvisSettings", "A saved credential could not be decrypted; it must be entered again.")
                return ""
            }
        }
        val legacy = prefs.getString(legacyKey, "").orEmpty()
        prefs.edit()
            .putString(secureKey, secretStore.encrypt(legacy))
            .remove(legacyKey)
            .apply()
        return legacy
    }

    private fun writeSecret(secureKey: String, legacyKey: String, value: String) {
        prefs.edit()
            .putString(secureKey, secretStore.encrypt(value.trim()))
            .remove(legacyKey)
            .apply()
    }

    // ---- Voice ----

    /**
     * "kokoro" (natural on-device neural voice), "system" (Android text-to-speech), or the id of a
     * cloud voice in [CLOUD_VOICES] ("openai", "elevenlabs", "fish", "custom").
     */
    var voiceEngine: String
        get() = prefs.getString("voice_engine", "system")!!
        set(v) = prefs.edit().putString("voice_engine", v).apply()

    var kokoroSpeaker: Int
        get() = prefs.getInt("kokoro_sid", KOKORO_VOICES.first().sid)
        set(v) = prefs.edit().putInt("kokoro_sid", v).apply()

    var voiceSpeed: Float
        get() = prefs.getFloat("voice_speed", 1.0f)
        set(v) = prefs.edit().putFloat("voice_speed", v).apply()

    // ---- Cloud voices ----

    fun cloudVoice(id: String): CloudVoiceConfig {
        val preset = CLOUD_VOICES.first { it.id == id }
        return CloudVoiceConfig(
            id = id,
            apiKey = readSecret("tts_${id}_key_secure", "tts_${id}_key").ifEmpty { if (id == "openai") openAiKeyFromModels() else "" },
            model = prefs.getString("tts_${id}_model", "")!!.ifEmpty { preset.defaultModel },
            voice = prefs.getString("tts_${id}_voice", null) ?: preset.defaultVoice,
            baseUrl = prefs.getString("tts_${id}_url", "")!!.ifEmpty { preset.defaultBaseUrl },
        )
    }

    fun saveCloudVoice(c: CloudVoiceConfig) {
        writeSecret("tts_${c.id}_key_secure", "tts_${c.id}_key", c.apiKey)
        prefs.edit()
            .putString("tts_${c.id}_model", c.model.trim())
            .putString("tts_${c.id}_voice", c.voice.trim())
            .putString("tts_${c.id}_url", c.baseUrl.trim().trimEnd('/'))
            .apply()
    }

    /** Re-use the key of an OpenAI model the user already added, so they don't have to paste it twice. */
    private fun openAiKeyFromModels(): String =
        modelsInOrder().firstOrNull { it.providerId == "openai" && it.apiKey.isNotBlank() }?.apiKey.orEmpty()

    // ---- Conversation ----

    /** Let the user talk over Jarvis to interrupt it (the microphone stays on while it speaks). */
    var interruptByTalking: Boolean
        get() = prefs.getBoolean("barge_in", true)
        set(v) = prefs.edit().putBoolean("barge_in", v).apply()

    /** After answering, keep listening for a few seconds so a follow-up needs no wake word. */
    var followUp: Boolean
        get() = prefs.getBoolean("follow_up", true)
        set(v) = prefs.edit().putBoolean("follow_up", v).apply()

    // ---- Assistant behaviour ----

    /** AUTO, ONLINE or OFFLINE. Controls which model answers; simple phone actions never use a model. */
    var aiMode: AiMode
        get() = AiMode.parse(prefs.getString("ai_mode", null))
        set(v) = prefs.edit().putString("ai_mode", v.name).apply()

    /** Russian is selected by default; legacy language values are reset to Russian when Jarvis starts. */
    var speechLanguage: String
        get() = prefs.getString("speech_lang", "ru") ?: "ru"
        set(v) = prefs.edit().putString("speech_lang", v.takeIf { it in setOf("ru", "hi") } ?: "en").apply()

    /** Ask before placing calls or sending messages. */
    var confirmSensitive: Boolean
        get() = prefs.getBoolean("confirm_sensitive", true)
        set(v) = prefs.edit().putBoolean("confirm_sensitive", v).apply()

    /** Let cloud models see memories you asked Jarvis to keep. Off by default: memories stay on the phone. */
    var shareMemoryWithCloud: Boolean
        get() = prefs.getBoolean("share_memory_cloud", false)
        set(v) = prefs.edit().putBoolean("share_memory_cloud", v).apply()

    // ---- Local model server (llama-server in Termux) ----

    /** Start the local server through Termux when it is needed and not running. */
    var localServerAutoStart: Boolean
        get() = prefs.getBoolean("local_autostart", true)
        set(v) = prefs.edit().putBoolean("local_autostart", v).apply()

    /** Script installed by termux/install-termux.sh. Must be an absolute path inside Termux. */
    var termuxScriptPath: String
        get() = prefs.getString("termux_script", DEFAULT_TERMUX_SCRIPT) ?: DEFAULT_TERMUX_SCRIPT
        set(v) = prefs.edit().putString("termux_script", v.ifBlank { DEFAULT_TERMUX_SCRIPT }).apply()

    /** Local date (yyyy-MM-dd) of the last daily greeting. Kept across restarts so Jarvis greets once per day. */
    var lastGreetingDate: String?
        get() = prefs.getString("last_greeting_date", null)
        set(v) = prefs.edit().putString("last_greeting_date", v).apply()

    /** Speak a chat answer sentence by sentence as it is written, instead of waiting for the whole answer. */
    var streamReplies: Boolean
        get() = prefs.getBoolean("stream_replies", true)
        set(v) = prefs.edit().putBoolean("stream_replies", v).apply()

    /** Save the latest 100 eligible tasks and their replay steps on this device. */
    var rememberTasks: Boolean
        get() = prefs.getBoolean("remember_tasks", true)
        set(v) = prefs.edit().putBoolean("remember_tasks", v).apply()

    // ---- On-device model runtime (llama-server shipped inside the app) ----

    /** Use the model server that ships inside the app. Turn off to rely on Termux or cloud models only. */
    var embeddedRuntimeEnabled: Boolean
        get() = prefs.getBoolean("embedded_runtime", true)
        set(v) = prefs.edit().putBoolean("embedded_runtime", v).apply()

    /** Random key the app uses to talk to its own model server; no other app knows it. */
    var runtimeApiKey: String
        get() = readSecret("runtime_key_secure", "runtime_key").ifBlank {
            val generated = ByteArray(32).also { SecureRandom().nextBytes(it) }
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            writeSecret("runtime_key_secure", "runtime_key", generated)
            generated
        }
        set(v) = writeSecret("runtime_key_secure", "runtime_key", v)

    /** Minutes without a request before the model is unloaded to free about 1 GB of memory. 0 = keep it loaded. */
    var runtimeKeepWarmMinutes: Int
        get() = prefs.getInt("runtime_keep_warm_min", 20)
        set(v) = prefs.edit().putInt("runtime_keep_warm_min", v.coerceAtLeast(0)).apply()

    /** Allow the 1 GB model download on mobile data. Off by default: it waits for Wi-Fi. */
    var downloadModelOnMobile: Boolean
        get() = prefs.getBoolean("model_download_mobile", false)
        set(v) = prefs.edit().putBoolean("model_download_mobile", v).apply()

    companion object {
        // This fixed Termux-owned sandbox path is required by Termux RUN_COMMAND on Android.
        @SuppressLint("SdCardPath")
        const val DEFAULT_TERMUX_SCRIPT = "/data/data/com.termux/files/home/.jarvis/start-llama.sh"
    }
}

data class CloudVoiceConfig(val id: String, val apiKey: String, val model: String, val voice: String, val baseUrl: String)

data class CloudVoicePreset(
    val id: String,
    val name: String,
    val defaultModel: String,
    val defaultVoice: String,
    val defaultBaseUrl: String,
    /** Where to get a key. */
    @androidx.annotation.StringRes val keyHint: Int,
    /** What to put in the voice field. */
    @androidx.annotation.StringRes val voiceHint: Int,
    val needsKey: Boolean = true,
    val editableUrl: Boolean = false,
)

/** Voices that run in the cloud. Audio streams back as it's generated, so speech starts quickly. */
val CLOUD_VOICES = listOf(
    CloudVoicePreset(
        "openai", "OpenAI", "gpt-4o-mini-tts", "onyx", "https://api.openai.com/v1",
        keyHint = R.string.openai_key_hint,
        voiceHint = R.string.openai_voice_hint,
    ),
    CloudVoicePreset(
        "elevenlabs", "ElevenLabs", "eleven_flash_v2_5", "JBFqnCBsd6RMkjVDRZzb", "https://api.elevenlabs.io/v1",
        keyHint = R.string.elevenlabs_key_hint,
        voiceHint = R.string.elevenlabs_voice_hint,
    ),
    CloudVoicePreset(
        "fish", "Fish Audio", "s2.1-pro", "", "https://api.fish.audio/v1",
        keyHint = R.string.fish_key_hint,
        voiceHint = R.string.fish_voice_hint,
    ),
    CloudVoicePreset(
        "custom", "Custom", "tts-1", "alloy", "http://127.0.0.1:8880/v1",
        keyHint = R.string.custom_voice_key_hint,
        voiceHint = R.string.custom_voice_voice_hint,
        needsKey = false, editableUrl = true,
    ),
)

data class KokoroVoice(val sid: Int, val name: String, val accent: String)

/** Speakers in the kokoro-en-v0_19 model; sid is the model's speaker id. British male first: it suits Jarvis. */
val KOKORO_VOICES = listOf(
    KokoroVoice(9, "George", "British male"),
    KokoroVoice(10, "Lewis", "British male"),
    KokoroVoice(7, "Emma", "British female"),
    KokoroVoice(8, "Isabella", "British female"),
    KokoroVoice(5, "Adam", "American male"),
    KokoroVoice(6, "Michael", "American male"),
    KokoroVoice(1, "Bella", "American female"),
    KokoroVoice(2, "Nicole", "American female"),
    KokoroVoice(3, "Sarah", "American female"),
    KokoroVoice(4, "Sky", "American female"),
    KokoroVoice(0, "Default", "American female"),
)
