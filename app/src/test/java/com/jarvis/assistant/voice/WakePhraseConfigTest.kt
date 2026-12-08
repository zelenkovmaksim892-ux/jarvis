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

    @Test
    fun russianDefaultIsAcceptedAndMappedToTheModelPronunciation() {
        assertTrue(WakePhrase.isValid(WakePhrase.RUSSIAN_DEFAULT))
        assertEquals("JARVIS", WakePhrase.toModelPhrase(WakePhrase.RUSSIAN_DEFAULT))
    }

    @Test
    fun latinAndCyrillicCustomPhrasesAreAccepted() {
        assertTrue(WakePhrase.isValid("Jarvis"))
        assertTrue(WakePhrase.isValid("ДЖАРВИС"))
        assertTrue(WakePhrase.isValid("Привет Джарвис"))
        assertFalse(WakePhrase.isValid("ДЖАРВИС 123"))
    }
}
