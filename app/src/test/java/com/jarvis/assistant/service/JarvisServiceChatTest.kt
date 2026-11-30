package com.jarvis.assistant.service

import com.jarvis.assistant.service.JarvisService.ChatMessage
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class JarvisServiceChatTest {

    @Before
    fun resetTranscript() {
        JarvisService.resetForTest()
    }

    @Test
    fun keepsUserQuestionsAndAssistantRepliesInOrder() {
        JarvisService.addChatMessage(fromUser = true, text = "Привет, Джарвис")
        JarvisService.addChatMessage(fromUser = false, text = "Здравствуйте. Слушаю вас.")

        assertEquals(
            listOf(
                ChatMessage(fromUser = true, text = "Привет, Джарвис"),
                ChatMessage(fromUser = false, text = "Здравствуйте. Слушаю вас."),
            ),
            JarvisService.chatSnapshot(),
        )
    }

    @Test
    fun boundsTranscriptLengthAndIndividualMessageSize() {
        repeat(35) { JarvisService.addChatMessage(fromUser = true, text = "message-$it") }
        JarvisService.addChatMessage(fromUser = false, text = "x".repeat(4000))

        val messages = JarvisService.chatSnapshot()
        assertEquals(30, messages.size)
        assertEquals("message-6", messages.first().text)
        assertEquals(3000, messages.last().text.length)
    }
}
