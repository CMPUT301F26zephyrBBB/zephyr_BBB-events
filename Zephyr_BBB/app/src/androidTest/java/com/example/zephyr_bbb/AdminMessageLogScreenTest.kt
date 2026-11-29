package com.example.zephyr_bbb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.admin.AdminMessageLogScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// ui tests for the admin message log screen (US 03.12.01)
@RunWith(AndroidJUnit4::class)
class AdminMessageLogScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // message log screen opens with its title and back button
    @Test
    fun messageLogShowsTitleAndBack() {
        composeTestRule.setContent {
            AdminMessageLogScreen(
                onBackClick = {}
            )
        }

        composeTestRule.onNodeWithText("All Messages").assertIsDisplayed()
        composeTestRule.onNodeWithText("Back").assertIsDisplayed()
    }

    // back button leaves the message log
    @Test
    fun backButtonLeavesMessageLog() {
        var backClicked = false

        composeTestRule.setContent {
            AdminMessageLogScreen(
                onBackClick = { backClicked = true }
            )
        }

        composeTestRule.onNodeWithText("Back").performClick()

        assertTrue(backClicked)
    }
}
