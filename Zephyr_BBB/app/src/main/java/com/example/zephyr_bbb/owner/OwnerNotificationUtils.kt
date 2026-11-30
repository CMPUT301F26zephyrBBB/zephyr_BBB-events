package com.example.zephyr_bbb.owner

import com.example.zephyr_bbb.database.model.AppNotification
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** The longest notification title an owner can send. */
const val NOTIFICATION_TITLE_MAX_LENGTH = 80

/** The longest notification message an owner can send. */
const val NOTIFICATION_BODY_MAX_LENGTH = 500

/**
 * Checks a waitlist notification before it is sent, so the owner gets a message first.
 * The title and message must not be blank and must fit their length limits.
 *
 * @param title The notification title the owner typed
 * @param body The notification message the owner typed
 * @return An error message to show the owner, or null if the notification can be sent
 */
fun validateWaitlistNotification(title: String, body: String): String? {
    val cleanTitle = title.trim()
    val cleanBody = body.trim()

    return when {
        cleanTitle.isBlank() -> "Enter a notification title."
        cleanTitle.length > NOTIFICATION_TITLE_MAX_LENGTH ->
            "The title must be $NOTIFICATION_TITLE_MAX_LENGTH characters or fewer."
        cleanBody.isBlank() -> "Enter a message."
        cleanBody.length > NOTIFICATION_BODY_MAX_LENGTH ->
            "The message must be $NOTIFICATION_BODY_MAX_LENGTH characters or fewer."
        else -> null
    }
}

/**
 * The message shown after a waitlist notification is sent.
 * Explains when nobody received it because entrants turned notifications off.
 *
 * @param recipientCount The number of entrants notified
 * @return The message to show the owner
 */
fun notificationSentText(recipientCount: Int): String {
    return when {
        recipientCount <= 0 ->
            "No entrants were notified. They may have turned notifications off."
        recipientCount == 1 -> "Notification sent to 1 entrant."
        else -> "Notification sent to $recipientCount entrants."
    }
}

/**
 * One notification as the owner sent it. The database saves a separate record for each
 * recipient, so records from the same send are grouped into one of these.
 *
 * @property type The notification type, e.g. "owner_announcement"
 * @property title The notification title
 * @property body The notification message
 * @property lotteryId The lottery it was about, or null
 * @property reservationId The reservation it was about, or null
 * @property sentAt When it was sent, or null if unknown
 * @property recipientCount How many people received it
 */
data class SentNotificationGroup(
    val type: String,
    val title: String,
    val body: String,
    val lotteryId: String?,
    val reservationId: String?,
    val sentAt: Date?,
    val recipientCount: Int
)

/**
 * Groups the owner's sent notification records into the notifications they sent.
 * Records from one send share their type, title, message, lottery, reservation and time.
 * Newest first.
 *
 * @param notifications The records returned by NotificationRepository.getSentNotifications
 * @return One group per send, newest first
 */
fun groupSentNotifications(notifications: List<AppNotification>): List<SentNotificationGroup> {
    return notifications
        .groupBy { notification ->
            listOf(
                notification.type,
                notification.title,
                notification.body,
                notification.lotteryId,
                notification.reservationId,
                notification.createdAt
            )
        }
        .values
        .map { records ->
            val first = records.first()

            SentNotificationGroup(
                type = first.type,
                title = first.title,
                body = first.body,
                lotteryId = first.lotteryId,
                reservationId = first.reservationId,
                sentAt = first.createdAt?.toDate(),
                recipientCount = records.map { it.recipientId }.distinct().size
            )
        }
        .sortedByDescending { it.sentAt }
}

/**
 * Turns a notification type into the label owners see, e.g. "lottery_won" becomes "Winner notice".
 *
 * @param type The stored notification type
 * @return The type label
 */
fun notificationTypeLabel(type: String): String {
    return when (type) {
        "owner_announcement" -> "Announcement"
        "lottery_won" -> "Winner notice"
        "lottery_lost" -> "Not selected notice"
        "reservation_confirmed" -> "Reservation confirmed"
        else -> type.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

/**
 * Formats how many people received a notification, e.g. "Sent to 3 recipients".
 *
 * @param count The number of recipients
 * @return The recipient count text
 */
fun recipientCountText(count: Int): String {
    return if (count == 1) "Sent to 1 recipient" else "Sent to $count recipients"
}

/**
 * Formats when a notification was sent, e.g. "Nov 26, 2026 · 3:05 PM".
 *
 * @param sentAt When it was sent, or null if unknown
 * @param timeZone The time zone to show the time in, normally the phone's
 * @return The formatted date and time, or "Unknown time"
 */
fun formatSentAt(
    sentAt: Date?,
    timeZone: TimeZone = TimeZone.getDefault()
): String {
    if (sentAt == null) {
        return "Unknown time"
    }

    val format = SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
    format.timeZone = timeZone

    return format.format(sentAt)
}

/**
 * The line naming the lottery a notification was about, e.g. "Lottery: October Foothills".
 *
 * @param lotteryId The notification's lottery ID, or null
 * @param lotteryTitles Lottery titles keyed by lottery ID
 * @return The lottery line, or null when the notification was not about a lottery
 */
fun sentNotificationLotteryText(
    lotteryId: String?,
    lotteryTitles: Map<String, String>
): String? {
    if (lotteryId.isNullOrBlank()) {
        return null
    }
    return "Lottery: ${lotteryTitles[lotteryId] ?: "Unknown lottery"}"
}
