package com.jarvis.assistant.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SensitiveActionsTest {
    @Test fun sendingCallingAndPayingNeedConfirmation() {
        for (label in listOf("Send", "send message", "Call", "Dial", "Post", "Reply", "Pay now", "Place order", "Delete", "  Send  ", "Отправить", "Перевести", "Подтвердить платёж")) {
            assertTrue(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun ordinaryControlsDoNot() {
        for (label in listOf("", "Search", "Back", "Messages", "Calls", "Sender name", "Type a message", "View your location settings")) {
            assertFalse(label, SensitiveActions.needsConfirmation(label))
        }
    }

    @Test fun onlyAClearYesConfirms() {
        for (answer in listOf("yes", "Yeah go ahead", "ok send it", "да", "ага, отправляй", "подтверждаю")) {
            assertTrue(answer, SensitiveActions.isYes(answer))
        }
        for (answer in listOf(null, "", "no", "no don't send it", "yes no wait", "maybe", "нет", "не отправляй", "не да", "задача", "передача данных", "hmm let me think")) {
            assertFalse(answer.toString(), SensitiveActions.isYes(answer))
        }
    }
}
