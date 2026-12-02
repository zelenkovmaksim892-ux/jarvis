package com.jarvis.assistant.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakePhraseConfigTest {
    @Test
    fun defaultActivationIsOnlyJarvis() {
        assertEquals("Jarvis", WakePhrase.DEFAULT)
        assertTrue(WakeModel.KEYWORDS.contains("@JARVIS"))
        assertFalse(WakeModel.KEYWORDS.contains("@HEY_JARVIS"))
        assertFalse(WakeModel.KEYWORDS.contains("HEY"))
    }
}
