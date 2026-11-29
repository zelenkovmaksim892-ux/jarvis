package com.jarvis.assistant

import org.junit.Assert.assertEquals
import org.junit.Test

class FreeProviderRoutingTest {
    @Test
    fun openRouterFreeProfileCannotBeRedirectedToPaidModelId() {
        val profile = ModelProfile(
            name = "Free brain",
            providerId = "openrouter-free",
            baseUrl = "https://openrouter.ai/api/v1",
            apiKey = "test-key",
            model = "anthropic/claude-opus-5-5",
        )
        assertEquals("nvidia/nemotron-3.5-super-vl:free", profile.toConfig().model)
    }

    @Test
    fun geminiFreeProfileUsesPinnedFreeTierModel() {
        val profile = ModelProfile(
            name = "Gemini free",
            providerId = "gemini-free",
            baseUrl = "https://generativelanguage.googleapis.com/v1beta/openai",
            apiKey = "test-key",
            model = "some-paid-model",
        )
        assertEquals("gemini-3.8-flash", profile.toConfig().model)
    }
}
