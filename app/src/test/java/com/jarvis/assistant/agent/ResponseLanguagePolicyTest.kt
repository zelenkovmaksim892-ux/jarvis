package com.jarvis.assistant.agent

import org.junit.Assert.assertTrue
import org.junit.Test

class ResponseLanguagePolicyTest {
    @Test
    fun appendsRussianFirstRulesToEverySystemPrompt() {
        val result = ResponseLanguagePolicy.apply("Base assistant prompt")
        assertTrue(result.contains("Всегда отвечай пользователю на русском языке"))
        assertTrue(result.contains("Названия приложений, брендов"))
        assertTrue(result.contains("Не используй хинди"))
        assertTrue(result.contains("Base assistant prompt"))
    }

    @Test
    fun applyingPolicyTwiceDoesNotDuplicateRules() {
        val once = ResponseLanguagePolicy.apply("Prompt")
        assertTrue(once == ResponseLanguagePolicy.apply(once))
    }
}
