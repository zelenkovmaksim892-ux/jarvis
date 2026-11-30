package com.jarvis.assistant.security

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * One-shot, short-lived approval for one exact action payload.
 * Only an explicit UI callback may issue a token. Spoken "yes", model output,
 * accessibility coordinates and agent messages must never call approveFromUi().
 */
class ActionApprovalGate(
    private val clockMillis: () -> Long = System::currentTimeMillis,
    private val random: SecureRandom = SecureRandom(),
    private val lifetimeMillis: Long = DEFAULT_LIFETIME_MILLIS,
) {
    data class ApprovalRequest internal constructor(
        val id: String,
        val actionType: String,
        val target: String,
        val payloadDigest: String,
        val expiresAtMillis: Long,
    )

    private data class Pending(
        val request: ApprovalRequest,
        val payload: ByteArray,
        var tokenDigest: ByteArray? = null,
    )

    private val pending = mutableMapOf<String, Pending>()

    init { require(lifetimeMillis in 1..MAX_LIFETIME_MILLIS) }

    @Synchronized
    fun request(actionType: String, target: String, payload: ByteArray): ApprovalRequest {
        require(actionType.isNotBlank() && target.isNotBlank())
        require(payload.isNotEmpty())
        val copy = payload.copyOf()
        val request = ApprovalRequest(
            id = randomId(),
            actionType = actionType,
            target = target,
            payloadDigest = sha256(copy).toHex(),
            expiresAtMillis = clockMillis() + lifetimeMillis,
        )
        pending[request.id] = Pending(request, copy)
        return request
    }

    /** Must be called only by a user-confirmation UI handler, never by speech/AI/agent code. */
    @Synchronized
    fun approveFromUi(requestId: String): String? {
        val entry = pending[requestId] ?: return null
        if (clockMillis() >= entry.request.expiresAtMillis) {
            pending.remove(requestId)
            return null
        }
        if (entry.tokenDigest != null) return null
        val token = randomId()
        entry.tokenDigest = sha256(token.toByteArray(Charsets.UTF_8))
        return token
    }

    /** Consumes approval exactly once and only for the identical action, target and payload. */
    @Synchronized
    fun consume(requestId: String, token: String, actionType: String, target: String, payload: ByteArray): Boolean {
        val entry = pending.remove(requestId) ?: return false
        val expected = entry.tokenDigest ?: return false
        if (clockMillis() >= entry.request.expiresAtMillis) return false
        if (entry.request.actionType != actionType || entry.request.target != target) return false
        if (!MessageDigest.isEqual(sha256(entry.payload), sha256(payload))) return false
        return MessageDigest.isEqual(expected, sha256(token.toByteArray(Charsets.UTF_8)))
    }

    @Synchronized
    fun invalidateAll() { pending.clear() }

    private fun randomId(): String = ByteArray(TOKEN_BYTES).also(random::nextBytes).let {
        Base64.getUrlEncoder().withoutPadding().encodeToString(it)
    }

    private fun sha256(bytes: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(bytes)
    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

    companion object {
        const val DEFAULT_LIFETIME_MILLIS = 60_000L
        const val MAX_LIFETIME_MILLIS = 5 * 60_000L
        private const val TOKEN_BYTES = 32
    }
}
