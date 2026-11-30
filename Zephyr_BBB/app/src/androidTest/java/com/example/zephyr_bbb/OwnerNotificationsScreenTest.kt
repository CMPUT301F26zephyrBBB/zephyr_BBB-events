package com.example.zephyr_bbb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.owner.OwnerNotificationsContent
import com.example.zephyr_bbb.owner.SentNotificationGroup
import com.example.zephyr_bbb.owner.formatSentAt
import com.example.zephyr_bbb.owner.parseLotteryDate
import junit.framework.TestCase.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests for OwnerNotificationsScreen.kt, the list of notifications an owner has sent. They run on
 * the emulator with fake notifications, so they do not use Firebase.
 * Each notification shows its type, title, message, lottery, recipients and send time.
 * The count, loading and empty states are shown, and the back button works.
 */
@RunWith(AndroidJUnit4::class)
class OwnerNotificationsScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    private val sentAt = parseLotteryDate("2026-10-05")!!

    private val notifications = listOf(
        SentNotificationGroup(
            type = "owner_announcement",
            title = "Gate code",
            body = "The gate code is 1234.",
            lotteryId = "l1",
            reservationId = null,
            sentAt = sentAt,
            recipientCount = 3
        ),
        SentNotificationGroup(
            type = "lottery_won",
            title = "You won the lottery!",
            body = "You can reserve a stay from October Foothills.",
            lotteryId = "l1",
            reservationId = null,
            sentAt = sentAt,
            recipientCount = 1
        )
    )

    private var backClicked = false

    /**
     * Shows the sent notifications screen with the given state.
     *
     * @param list The sent notifications to show
     * @param isLoading True to show the loading state
     * @param errorMessage An error to show, or null
     */
    private fun showNotifications(
        list: List<SentNotificationGroup> = notifications,
        isLoading: Boolean = false,
        errorMessage: String? = null
    ) {
        composeTestRule.setContent {
            OwnerNotificationsContent(
                notifications = list,
                lotteryTitles = mapOf("l1" to "October Foothills"),
                isLoading = isLoading,
                errorMessage = errorMessage,
                onBackClick = { backClicked = true }
            )
        }
    }

    /** Every sent notification is listed with its details. */
    @Test
    fun sentNotificationsListsEachNotification() {
        showNotifications()

        composeTestRule.onNodeWithText("Sent Notifications").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 notifications sent").assertIsDisplayed()
        composeTestRule.onNodeWithText("Announcement").assertIsDisplayed()
        composeTestRule.onNodeWithText("Gate code").assertIsDisplayed()
        composeTestRule.onNodeWithText("The gate code is 1234.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sent to 3 recipients · ${formatSentAt(sentAt)}").assertIsDisplayed()
        composeTestRule.onNodeWithText("Winner notice").assertIsDisplayed()
        composeTestRule.onNodeWithText("You won the lottery!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Sent to 1 recipient · ${formatSentAt(sentAt)}").assertIsDisplayed()
    }

    /** The lottery each notification was about is named. */
    @Test
    fun sentNotificationsNameTheLottery() {
        showNotifications(list = notifications.take(1))

        composeTestRule.onNodeWithText("1 notification sent").assertIsDisplayed()
        composeTestRule.onNodeWithText("Lottery: October Foothills").assertIsDisplayed()
    }

    /** An owner who has sent nothing is told so. */
    @Test
    fun sentNotificationsEmpty() {
        showNotifications(list = emptyList())
        composeTestRule.onNodeWithText("You have not sent any notifications yet.").assertIsDisplayed()
    }

    /** While loading, a loading message is shown. */
    @Test
    fun sentNotificationsLoading() {
        showNotifications(list = emptyList(), isLoading = true)

        composeTestRule.onNodeWithText("Loading notifications...").assertIsDisplayed()
        composeTestRule.onNodeWithText("You have not sent any notifications yet.").assertDoesNotExist()
    }

    /** The back button reports a click. */
    @Test
    fun sentNotificationsBackWorks() {
        showNotifications()
        composeTestRule.onNodeWithText("<").performClick()
        assertTrue(backClicked)
    }
}
