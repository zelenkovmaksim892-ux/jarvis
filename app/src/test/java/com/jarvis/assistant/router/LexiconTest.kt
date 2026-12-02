package com.jarvis.assistant.router

import org.junit.Assert.assertEquals
import org.junit.Test

class LexiconTest {
    @Test fun preservesCyrillicDuringNormalization() {
        assertEquals("открой youtube", Lexicon.clean("Открой YouTube!"))
    }

    @Test fun removesRussianWakeNameAndPoliteWordsWithoutLosingCommand() {
        assertEquals(
            "открой youtube",
            Lexicon.clean("Привет, Джарвис, открой ютуб, пожалуйста")
        )
    }

    @Test fun normalizesRussianPunctuationAndWhitespace() {
        assertEquals("включи фонарик", Lexicon.clean("  Включи,   фонарик! "))
    }
}
