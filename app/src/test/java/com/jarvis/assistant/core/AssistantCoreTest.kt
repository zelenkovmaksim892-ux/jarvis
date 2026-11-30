package com.jarvis.assistant.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class AssistantCoreTest {
    @Test fun listeningModesAreExplicit() {
        assertEquals(3, ListeningMode.entries.size)
    }

    @Test fun conversationMessageRejectsBlankText() {
        assertThrows(IllegalArgumentException::class.java) {
            ConversationMessage(role = MessageRole.USER, text = "  ", createdAtMillis = 1)
        }
    }

    @Test fun conversationMessageRejectsOversizedText() {
        assertThrows(IllegalArgumentException::class.java) {
            ConversationMessage(role = MessageRole.USER, text = "x".repeat(8_001), createdAtMillis = 1)
        }
    }

    @Test fun conversationMessageAcceptsValidText() {
        val message = ConversationMessage(role = MessageRole.ASSISTANT, text = "Привет", createdAtMillis = 42)
        assertEquals("Привет", message.text)
        assertEquals(MessageRole.ASSISTANT, message.role)
    }
}
