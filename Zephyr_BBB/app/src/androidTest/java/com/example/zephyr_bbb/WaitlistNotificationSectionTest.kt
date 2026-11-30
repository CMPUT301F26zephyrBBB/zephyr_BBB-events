package com.example.zephyr_bbb

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.LotteryEntry
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.owner.LotteryDetailsContent
import com.example.zephyr_bbb.owner.WaitlistNotificationSection
import com.example.zephyr_bbb.owner.parseLotteryDate
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests for OwnerWaitlistNotificationSection.kt, where an owner sends a notification to the entrants
 * on a lottery's waitlist. They run on the emulator and do not use Firebase.
 * The section explains when there is no one to notify.
 * Nothing is sent without a title, and the title and message are sent trimmed.
 * The result of sending is shown and the form clears after a successful send.
 * The section appears on Lottery Details, but not for a cancelled lottery.
 */
@RunWith(AndroidJUnit4::class)
class WaitlistNotificationSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private var sent: Pair<String, String>? = null

    /**
     * Shows the section with the given state and records what is sent.
     *
     * @param entrantCount The number of entrants on the waitlist
     * @param isSending True while a notification is being sent
     * @param resultMessage A message about the last send, or null
     * @param errorMessage An error from sending, or null
     */
    private fun showSection(
        entrantCount: Int = 3,
        isSending: Boolean = false,
        resultMessage: String? = null,
        errorMessage: String? = null
    ) {
        composeTestRule.setContent {
            WaitlistNotificationSection(
                entrantCount = entrantCount,
                isSending = isSending,
                resultMessage = resultMessage,
                errorMessage = errorMessage,
                resetKey = 0,
                onSend = { title, body -> sent = title to body }
            )
        }
    }

    /** The section shows how many entrants will be notified and its fields. */
    @Test
    fun notificationSectionShowsFields() {
        showSection()

        composeTestRule.onNodeWithText("Notify waitlist").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sends an in-app notification to 3 entrants.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Notification title").assertIsDisplayed()
        composeTestRule.onNodeWithText("Message").assertIsDisplayed()
        composeTestRule.onNodeWithText("Send Notification").assertIsDisplayed()
    }

    /** With no entrants, the section says there is no one to notify and has no Send button. */
    @Test
    fun notificationSectionWithNoEntrants() {
        showSection(entrantCount = 0)

        composeTestRule.onNodeWithText("No entrants to notify yet.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Send Notification").assertDoesNotExist()
    }

    /** Sending without a title shows an error and sends nothing. */
    @Test
    fun notificationRequiresTitle() {
        showSection()

        composeTestRule.onNodeWithText("Message").performTextInput("The gate code is 1234.")
        composeTestRule.onNodeWithText("Send Notification").performClick()

        composeTestRule.onNodeWithText("Enter a notification title.").assertIsDisplayed()
        assertNull(sent)
    }

    /** A complete notification is sent with extra spaces removed. */
    @Test
    fun notificationSendsTrimmedTitleAndMessage() {
        showSection()

        composeTestRule.onNodeWithText("Notification title").performTextInput("  Gate code ")
        composeTestRule.onNodeWithText("Message").performTextInput(" The gate code is 1234. ")
        composeTestRule.onNodeWithText("Send Notification").performClick()

        assertEquals("Gate code" to "The gate code is 1234.", sent)
    }

    /** While sending, the button is disabled. */
    @Test
    fun notificationButtonDisabledWhileSending() {
        showSection(isSending = true)
        composeTestRule.onNodeWithText("Sending...").assertIsNotEnabled()
    }

    /** The result and errors passed in by the screen are shown. */
    @Test
    fun notificationShowsResultAndError() {
        showSection(
            resultMessage = "Notification sent to 3 entrants.",
            errorMessage = "Only the lottery's owners can notify this waitlist."
        )

        composeTestRule.onNodeWithText("Notification sent to 3 entrants.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Only the lottery's owners can notify this waitlist.").assertIsDisplayed()
    }

    /** Changing the reset key after a send clears the form. */
    @Test
    fun notificationFormClearsAfterSend() {
        composeTestRule.setContent {
            var resetKey by remember { mutableIntStateOf(0) }

            WaitlistNotificationSection(
                entrantCount = 3,
                isSending = false,
                resultMessage = null,
                errorMessage = null,
                resetKey = resetKey,
                onSend = { title, body ->
                    sent = title to body
                    resetKey += 1
                }
            )
        }

        composeTestRule.onNodeWithText("Notification title").performTextInput("Gate code")
        composeTestRule.onNodeWithText("Message").performTextInput("The gate code is 1234.")
        composeTestRule.onNodeWithText("Send Notification").performClick()

        assertEquals("Gate code" to "The gate code is 1234.", sent)
        composeTestRule.onNodeWithText("Gate code").assertDoesNotExist()
        composeTestRule.onNodeWithText("0/500").assertIsDisplayed()
    }

    /** The section is on Lottery Details for an open lottery, and sending reaches the screen. */
    @Test
    fun lotteryDetailsSendsNotification() {
        composeTestRule.setContent {
            LotteryDetailsContent(
                lottery = Lottery(id = "l1", title = "October Foothills", status = "open"),
                campsiteNames = emptyMap(),
                now = parseLotteryDate("2026-10-05")!!,
                isLoading = false,
                errorMessage = null,
                onBackClick = {},
                onEditLotteryClick = {},
                entrants = listOf(WaitlistEntrant(entry = LotteryEntry(entrantId = "u1"))),
                onSendNotification = { title, body -> sent = title to body }
            )
        }

        composeTestRule.onNodeWithText("Notification title").performScrollTo().performTextInput("Gate code")
        composeTestRule.onNodeWithText("Message").performScrollTo().performTextInput("See you soon.")
        composeTestRule.onNodeWithText("Send Notification").performScrollTo().performClick()

        assertEquals("Gate code" to "See you soon.", sent)
    }

    /** A cancelled lottery has no notification section. */
    @Test
    fun cancelledLotteryCannotBeNotified() {
        composeTestRule.setContent {
            LotteryDetailsContent(
                lottery = Lottery(id = "l1", title = "October Foothills", status = "cancelled"),
                campsiteNames = emptyMap(),
                now = parseLotteryDate("2026-10-05")!!,
                isLoading = false,
                errorMessage = null,
                onBackClick = {},
                onEditLotteryClick = {}
            )
        }

        composeTestRule.onNodeWithText("Notify waitlist").assertDoesNotExist()
    }
}
