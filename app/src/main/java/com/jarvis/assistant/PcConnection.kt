package com.jarvis.assistant

import android.content.Context
import android.os.Build
import android.os.SystemClock
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException
import java.net.URI
import java.util.UUID
import java.util.concurrent.TimeUnit

data class PcPairingPayload(
    val endpoint: String,
    val pairingSecret: String,
    val expiresAt: Long,
    val computerName: String,
) {
    companion object {
        fun parse(raw: String, nowSeconds: Long = System.currentTimeMillis() / 1000): PcPairingPayload {
            val json = JSONObject(raw)
            require(json.optString("protocol") == "jarvis-pc-pairing-v1") { "Это не QR-код Jarvis." }
            val endpoint = json.optString("endpoint").trim().trimEnd('/')
            val uri = URI(endpoint)
            require(uri.scheme.equals("https", ignoreCase = true)) { "Подключение разрешено только по HTTPS." }
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) { "Некорректный адрес компьютера." }
            require(uri.host?.lowercase()?.endsWith(".ts.net") == true) { "Адрес не относится к закрытой сети Tailscale." }
            require(uri.path == "/jarvis-pc" && uri.port in listOf(-1, 443)) { "Неподдерживаемый адрес Jarvis PC." }
            val secret = json.optString("pairing_secret")
            require(secret.length in 32..160) { "В QR-коде отсутствует ключ сопряжения." }
            val expires = json.optLong("expires_at", 0)
            require(expires >= nowSeconds && expires <= nowSeconds + 300) { "Срок действия QR-кода истёк. Создай новый на компьютере." }
            return PcPairingPayload(
                endpoint = endpoint,
                pairingSecret = secret,
                expiresAt = expires,
                computerName = json.optString("computer_name", "Компьютер").ifBlank { "Компьютер" },
            )
        }
    }
}

data class PcConnection(val endpoint: String, val token: String, val computerName: String)

class PcConnectionStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("jarvis_pc", Context.MODE_PRIVATE)
    private val secrets = SecretStore()

    fun deviceId(): String {
        prefs.getString("device_id", null)?.let { return it }
        val value = UUID.randomUUID().toString()
        prefs.edit().putString("device_id", value).apply()
        return value
    }

    fun save(endpoint: String, token: String, computerName: String) {
        prefs.edit()
            .putString("endpoint", endpoint)
            .putString("token_secure", secrets.encrypt(token))
            .putString("computer_name", computerName)
            .apply()
    }

    fun load(): PcConnection? {
        val endpoint = prefs.getString("endpoint", null) ?: return null
        val encrypted = prefs.getString("token_secure", null) ?: return null
        val token = runCatching { secrets.decrypt(encrypted) }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        return PcConnection(endpoint, token, prefs.getString("computer_name", "Компьютер") ?: "Компьютер")
    }

    fun clear() {
        prefs.edit().remove("endpoint").remove("token_secure").remove("computer_name").apply()
    }
}

/** Pairing and health checks only. Remote task execution is intentionally not exposed yet. */
class PcWorkerClient(context: Context) {
    private val store = PcConnectionStore(context)
    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(15, TimeUnit.SECONDS)
        .build()

    fun pair(qrText: String, onWaitingForApproval: () -> Unit = {}): String {
        val payload = PcPairingPayload.parse(qrText)
        val claim = request(
            payload.endpoint + "/v1/pair/claim",
            JSONObject()
                .put("pairing_secret", payload.pairingSecret)
                .put("device_id", store.deviceId())
                .put("device_name", Build.MODEL.ifBlank { "Android" }),
        )
        val requestId = claim.optString("request_id").takeIf { it.isNotBlank() }
            ?: throw IOException("Компьютер не создал запрос на сопряжение.")

        onWaitingForApproval()
        val deadline = SystemClock.elapsedRealtime() + 180_000
        while (SystemClock.elapsedRealtime() < deadline) {
            val state = request(payload.endpoint + "/v1/pair/status/" + requestId)
            when (state.optString("state")) {
                "pending" -> Thread.sleep(1000)
                "approved" -> {
                    val token = state.optString("device_token").takeIf { it.isNotBlank() }
                        ?: throw IOException("Компьютер не выдал ключ устройства.")
                    store.save(payload.endpoint, token, payload.computerName)
                    // Acknowledgement makes the desktop discard the one-time token from pending memory.
                    runCatching {
                        request(
                            payload.endpoint + "/v1/pair/complete",
                            JSONObject().put("request_id", requestId).put("device_token", token),
                        )
                    }
                    request(payload.endpoint + "/v1/capabilities", token = token)
                    return payload.computerName
                }
                "denied" -> throw IOException("Запрос отклонён на компьютере.")
                else -> throw IOException("Запрос сопряжения истёк. Создай новый QR-код на компьютере.")
            }
        }
        throw IOException("Компьютер не подтвердил подключение за три минуты.")
    }

    fun checkConnection(): String? {
        val connection = store.load() ?: return null
        request(connection.endpoint + "/v1/capabilities", token = connection.token)
        return connection.computerName
    }

    /** Returns true only if the remote computer confirmed revocation. Local credentials are always erased. */
    fun disconnect(): Boolean {
        val connection = store.load() ?: return true
        val revoked = runCatching {
            request(connection.endpoint + "/v1/device/disconnect", JSONObject(), connection.token)
        }.isSuccess
        store.clear()
        return revoked
    }

    private fun request(url: String, json: JSONObject? = null, token: String? = null): JSONObject {
        val builder = Request.Builder().url(url).header("Cache-Control", "no-store")
        if (!token.isNullOrBlank()) builder.header("Authorization", "Bearer $token")
        val request = if (json == null) {
            builder.get().build()
        } else {
            val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            builder.post(body).build()
        }
        http.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val result = runCatching { JSONObject(text) }.getOrElse { JSONObject() }
            if (!response.isSuccessful) {
                val reason = result.optString("error").ifBlank { "HTTP " + response.code }
                throw IOException("Ошибка соединения с компьютером: $reason")
            }
            return result
        }
    }
}
