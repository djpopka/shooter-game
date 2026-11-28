package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityUiTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun lobbyButtonsAreVisibleAndPlaySoloEntersMatch() {
        composeRule.onNodeWithTag("play_solo_button").assertIsDisplayed()
        composeRule.onNodeWithTag("host_lan_button").assertIsDisplayed()
        composeRule.onNodeWithTag("join_lan_button").assertIsDisplayed()

        composeRule.onNodeWithTag("play_solo_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hud_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_fire_button").assertIsDisplayed()
    }
}
