package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    @get:Rule
    val activityRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `app name and quick settings label match MicLock identity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MicLock", context.getString(R.string.app_name))
        assertEquals("Phone Mic", context.getString(R.string.qs_tile_label))
    }

    @Test
    fun `MainActivity launches cleanly inside MicLockApplication and displays hero toggle`() {
        activityRule.mainClock.autoAdvance = false
        activityRule.mainClock.advanceTimeBy(500L)
        activityRule.onNodeWithTag("force_phone_mic_toggle").assertIsDisplayed()
        activityRule.onNodeWithTag("engine_status_chip").assertIsDisplayed()
        activityRule.onNodeWithTag("signal_path_bar").assertIsDisplayed()
    }
}
