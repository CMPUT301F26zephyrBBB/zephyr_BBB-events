package com.example.zephyr_bbb.owner

import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * The order entry statuses are counted in on the waitlist summary.
 */
private val ENTRY_STATUS_ORDER = listOf("waiting", "selected", "booked", "declined", "not_selected")

/**
 * The name an owner sees for an entrant on the waitlist.
 * Shows "Deleted profile" when the profile no longer exists, "Removed profile" when an admin
 * removed it, and "Unnamed entrant" when the entrant has not entered a name.
 *
 * @param user The entrant's profile, or null if it was deleted
 * @return The entrant's name, or a placeholder
 */
fun entrantDisplayName(user: User?): String {
    return when {
        user == null -> "Deleted profile"
        user.status != "active" -> "Removed profile"
        user.name.isBlank() -> "Unnamed entrant"
        else -> user.name.trim()
    }
}

/**
 * Turns a stored entry status into the label owners see, e.g. "not_selected" becomes "Not selected".
 *
 * @param status The status saved on the lottery entry
 * @return The status label
 */
fun entryStatusLabel(status: String): String {
    return when (status) {
        "waiting" -> "Waiting"
        "selected" -> "Selected"
        "not_selected" -> "Not selected"
        "booked" -> "Booked"
        "declined" -> "Declined"
        else -> status.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
}

/**
 * Formats when an entrant joined the waitlist, e.g. "Oct 3, 2026".
 *
 * @param joinedAt When the entrant joined, or null if unknown
 * @param timeZone The time zone to show the date in, normally the phone's
 * @return The formatted date, or "Unknown date"
 */
fun formatJoinedDate(
    joinedAt: Date?,
    timeZone: TimeZone = TimeZone.getDefault()
): String {
    if (joinedAt == null) {
        return "Unknown date"
    }

    val format = SimpleDateFormat("MMM d, yyyy", Locale.US)
    format.timeZone = timeZone

    return format.format(joinedAt)
}

/**
 * Formats a number of entrants, e.g. "1 entrant" or "3 entrants".
 *
 * @param count The number of entrants
 * @return The count with "entrant" or "entrants"
 */
fun entrantCountText(count: Int): String {
    return if (count == 1) "1 entrant" else "$count entrants"
}

/**
 * Summarises the waitlist by status, e.g. "3 entrants · 2 waiting · 1 selected".
 * Statuses with no entrants are left out.
 *
 * @param entrants The entrants on the waitlist
 * @return The summary line
 */
fun waitlistStatusSummary(entrants: List<WaitlistEntrant>): String {
    val counts = entrants.groupingBy { it.entry.status }.eachCount()

    val known = ENTRY_STATUS_ORDER.filter { it in counts }
    val other = counts.keys.filter { it !in ENTRY_STATUS_ORDER }.sorted()

    val parts = (known + other).map { status ->
        "${counts.getValue(status)} ${entryStatusLabel(status).lowercase(Locale.US)}"
    }

    return (listOf(entrantCountText(entrants.size)) + parts).joinToString(" · ")
}
