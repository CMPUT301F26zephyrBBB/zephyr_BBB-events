package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.AppNotification
import com.example.zephyr_bbb.owner.NOTIFICATION_BODY_MAX_LENGTH
import com.example.zephyr_bbb.owner.NOTIFICATION_TITLE_MAX_LENGTH
import com.example.zephyr_bbb.owner.formatSentAt
import com.example.zephyr_bbb.owner.groupSentNotifications
import com.example.zephyr_bbb.owner.notificationSentText
import com.example.zephyr_bbb.owner.notificationTypeLabel
import com.example.zephyr_bbb.owner.recipientCountText
import com.example.zephyr_bbb.owner.sentNotificationLotteryText
import com.example.zephyr_bbb.owner.validateWaitlistNotification
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date
import java.util.TimeZone

/**
 * Tests for OwnerNotificationUtils.kt: checking a waitlist notification before it is sent,
 * and showing the list of notifications an owner has sent. They run on the computer with no emulator.
 * A notification needs a title and message within their length limits.
 * The owner is told how many entrants were notified.
 * Records from one send are grouped, counted and ordered newest first.
 * Types, recipients, times and lotteries are shown in plain words.
 */
class OwnerNotificationUtilsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    // Nov 26, 2026 15:05 UTC and one hour later
    private val firstSend = Timestamp(Date(1795705500000L))
    private val secondSend = Timestamp(Date(1795709100000L))

    /**
     * Builds one sent notification record.
     *
     * @param recipientId Who received the notification
     * @param createdAt When it was sent, or null
     * @param title The notification title
     * @param type The notification type
     * @return The notification record
     */
    private fun record(
        recipientId: String,
        createdAt: Timestamp?,
        title: String = "Gate code",
        type: String = "owner_announcement"
    ) = AppNotification(
        id = "$recipientId-$title",
        senderId = "owner_a",
        recipientId = recipientId,
        type = type,
        title = title,
        body = "The gate code is 1234.",
        lotteryId = "l1",
        createdAt = createdAt
    )

    /** A title and message within the limits can be sent. */
    @Test
    fun validNotificationHasNoError() {
        assertNull(validateWaitlistNotification("Gate code", "The gate code is 1234."))
    }

    /** A blank title or message is rejected, including one with only spaces. */
    @Test
    fun notificationRequiresTitleAndMessage() {
        assertEquals("Enter a notification title.", validateWaitlistNotification("  ", "Hello"))
        assertEquals("Enter a message.", validateWaitlistNotification("Gate code", "   "))
    }

    /** A title or message over its limit is rejected; one exactly at the limit is allowed. */
    @Test
    fun notificationLengthLimits() {
        assertEquals(
            "The title must be $NOTIFICATION_TITLE_MAX_LENGTH characters or fewer.",
            validateWaitlistNotification("a".repeat(NOTIFICATION_TITLE_MAX_LENGTH + 1), "Hello")
        )
        assertEquals(
            "The message must be $NOTIFICATION_BODY_MAX_LENGTH characters or fewer.",
            validateWaitlistNotification("Gate code", "a".repeat(NOTIFICATION_BODY_MAX_LENGTH + 1))
        )
        assertNull(
            validateWaitlistNotification(
                "a".repeat(NOTIFICATION_TITLE_MAX_LENGTH),
                "a".repeat(NOTIFICATION_BODY_MAX_LENGTH)
            )
        )
    }

    /** The owner is told how many entrants were notified, or why nobody was. */
    @Test
    fun notificationSentTextCountsRecipients() {
        assertEquals(
            "No entrants were notified. They may have turned notifications off.",
            notificationSentText(0)
        )
        assertEquals("Notification sent to 1 entrant.", notificationSentText(1))
        assertEquals("Notification sent to 5 entrants.", notificationSentText(5))
    }

    /** Records from the same send become one notification with its recipient count. */
    @Test
    fun groupSentNotificationsGroupsOneSend() {
        val groups = groupSentNotifications(
            listOf(
                record("e1", firstSend),
                record("e2", firstSend),
                record("e3", firstSend)
            )
        )

        assertEquals(1, groups.size)
        assertEquals(3, groups[0].recipientCount)
        assertEquals("Gate code", groups[0].title)
        assertEquals("l1", groups[0].lotteryId)
        assertEquals(firstSend.toDate(), groups[0].sentAt)
    }

    /** Separate sends stay separate, and the newest comes first. */
    @Test
    fun groupSentNotificationsKeepsSendsApartNewestFirst() {
        val groups = groupSentNotifications(
            listOf(
                record("e1", firstSend, title = "Gate code"),
                record("e1", secondSend, title = "Fire ban"),
                record("e2", secondSend, title = "Fire ban"),
                record("e1", firstSend, title = "You won the lottery!", type = "lottery_won")
            )
        )

        assertEquals(listOf("Fire ban", "Gate code", "You won the lottery!").toSet(), groups.map { it.title }.toSet())
        assertEquals("Fire ban", groups[0].title)
        assertEquals(2, groups[0].recipientCount)
        assertEquals(3, groups.size)
    }

    /** No records means no notifications, and a record without a time is still listed. */
    @Test
    fun groupSentNotificationsEmptyAndMissingTime() {
        assertTrue(groupSentNotifications(emptyList()).isEmpty())

        val groups = groupSentNotifications(listOf(record("e1", null)))
        assertEquals(1, groups.size)
        assertNull(groups[0].sentAt)
    }

    /** Each notification type has a plain label, and unknown types are still readable. */
    @Test
    fun notificationTypeLabels() {
        assertEquals("Announcement", notificationTypeLabel("owner_announcement"))
        assertEquals("Winner notice", notificationTypeLabel("lottery_won"))
        assertEquals("Not selected notice", notificationTypeLabel("lottery_lost"))
        assertEquals("Reservation confirmed", notificationTypeLabel("reservation_confirmed"))
        assertEquals("Reservation rejected", notificationTypeLabel("reservation_rejected"))
    }

    /** One recipient is singular; any other number is plural. */
    @Test
    fun recipientCountTextIsSingularOrPlural() {
        assertEquals("Sent to 1 recipient", recipientCountText(1))
        assertEquals("Sent to 3 recipients", recipientCountText(3))
    }

    /** The send time shows the date and time, or "Unknown time" when it is missing. */
    @Test
    fun formatSentAtShowsDateAndTime() {
        assertEquals("Nov 26, 2026 · 3:05 PM", formatSentAt(firstSend.toDate(), utc))
        assertEquals("Unknown time", formatSentAt(null, utc))
    }

    /** The lottery line names the lottery, says when it is unknown, and is left out when there is none. */
    @Test
    fun sentNotificationLotteryTextNamesLottery() {
        val titles = mapOf("l1" to "October Foothills")

        assertEquals("Lottery: October Foothills", sentNotificationLotteryText("l1", titles))
        assertEquals("Lottery: Unknown lottery", sentNotificationLotteryText("l9", titles))
        assertNull(sentNotificationLotteryText(null, titles))
        assertNull(sentNotificationLotteryText("", titles))
    }
}
