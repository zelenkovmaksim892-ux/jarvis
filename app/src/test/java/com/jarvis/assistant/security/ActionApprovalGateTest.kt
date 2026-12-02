package com.jarvis.assistant.security

import org.junit.Assert.*
import org.junit.Test
import java.security.SecureRandom

class ActionApprovalGateTest {
    private class FixedRandom : SecureRandom() {
        private var value = 0
        override fun nextBytes(bytes: ByteArray) {
            bytes.indices.forEach { bytes[it] = (value++).toByte() }
        }
    }

    @Test fun exactApprovedActionSucceedsOnlyOnce() {
        val gate = ActionApprovalGate(clockMillis = { 100L }, random = FixedRandom())
        val payload = "send:hello".toByteArray()
        val request = gate.request("send_message", "contact:123", payload)
        val token = gate.approveFromUi(request.id)!!
        assertTrue(gate.consume(request.id, token, "send_message", "contact:123", payload))
        assertFalse(gate.consume(request.id, token, "send_message", "contact:123", payload))
    }

    @Test fun wrongActionAttemptInvalidatesApproval() {
        val gate = ActionApprovalGate(clockMillis = { 100L }, random = FixedRandom())
        val payload = "send:hello".toByteArray()
        val request = gate.request("send_message", "contact:123", payload)
        val token = gate.approveFromUi(request.id)!!
        assertFalse(gate.consume(request.id, token, "delete_message", "contact:123", payload))
        assertFalse(gate.consume(request.id, token, "send_message", "contact:123", payload))
    }

    @Test fun approvalCannotBeReused() {
        val gate = ActionApprovalGate(clockMillis = { 100L }, random = FixedRandom())
        val payload = byteArrayOf(1, 2, 3)
        val request = gate.request("purchase", "item:42", payload)
        val token = gate.approveFromUi(request.id)!!
        assertTrue(gate.consume(request.id, token, "purchase", "item:42", payload))
        assertFalse(gate.consume(request.id, token, "purchase", "item:42", payload))
    }

    @Test fun changedPayloadIsRejected() {
        val gate = ActionApprovalGate(clockMillis = { 100L }, random = FixedRandom())
        val request = gate.request("send_message", "contact:123", "hello".toByteArray())
        val token = gate.approveFromUi(request.id)!!
        assertFalse(gate.consume(request.id, token, "send_message", "contact:123", "changed".toByteArray()))
    }

    @Test fun expiredApprovalIsRejected() {
        var now = 100L
        val gate = ActionApprovalGate(clockMillis = { now }, random = FixedRandom(), lifetimeMillis = 10)
        val request = gate.request("call", "contact:123", byteArrayOf(1))
        val token = gate.approveFromUi(request.id)!!
        now = 110L
        assertFalse(gate.consume(request.id, token, "call", "contact:123", byteArrayOf(1)))
    }

    @Test fun approvalCanOnlyBeIssuedOnce() {
        val gate = ActionApprovalGate(clockMillis = { 100L }, random = FixedRandom())
        val request = gate.request("delete", "file:abc", byteArrayOf(1))
        assertNotNull(gate.approveFromUi(request.id))
        assertNull(gate.approveFromUi(request.id))
    }
}
