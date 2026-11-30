package com.jarvis.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.jarvis.assistant.core.ListeningMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsPrivacyDefaultsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun cloudScreenshotsAreDisabledUntilUserOptsIn() {
        context.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit().clear().commit()

        val settings = Settings(context)

        assertFalse(settings.allowScreenshots)
        settings.allowScreenshots = true
        assertTrue(settings.allowScreenshots)
    }

    @Test
    fun listeningModeDefaultsToVoiceActivityAndPersistsSelection() {
        context.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit().clear().commit()

        val settings = Settings(context)

        assertEquals(ListeningMode.VOICE_ACTIVITY, settings.listeningMode)
        settings.listeningMode = ListeningMode.FIXED_15_SECONDS
        assertEquals(ListeningMode.FIXED_15_SECONDS, Settings(context).listeningMode)
    }

    @Test
    fun listeningModesUseSafeCaptureLimits() {
        assertEquals(15_000L, ListeningMode.FIXED_15_SECONDS.maxDurationMillis)
        assertEquals(30_000L, ListeningMode.FIXED_30_SECONDS.maxDurationMillis)
        assertEquals(60_000L, ListeningMode.VOICE_ACTIVITY.maxDurationMillis)
    }
}
