package com.jarvis.assistant

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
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
}
