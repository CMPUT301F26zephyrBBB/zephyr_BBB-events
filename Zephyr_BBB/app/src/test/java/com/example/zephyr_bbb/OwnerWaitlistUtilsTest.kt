package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.LotteryEntry
import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.owner.entrantCountText
import com.example.zephyr_bbb.owner.entrantDisplayName
import com.example.zephyr_bbb.owner.entryStatusLabel
import com.example.zephyr_bbb.owner.formatJoinedDate
import com.example.zephyr_bbb.owner.parseLotteryDate
import com.example.zephyr_bbb.owner.waitlistStatusSummary
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.TimeZone

/**
 * Tests for OwnerWaitlistUtils.kt: how entrants on a lottery's waitlist are shown to owners.
 * They run on the computer with no emulator.
 * Entrants show their name, or a placeholder for deleted, removed or unnamed profiles.
 * Entry statuses and join dates are shown in plain words.
 * The summary counts entrants by status.
 */
class OwnerWaitlistUtilsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /**
     * Builds a waitlist entrant with the given status.
     *
     * @param status The entry status
     * @param name The entrant's name, also used as their ID
     * @return The waitlist entrant
     */
    private fun entrant(status: String, name: String = "Faizaan Ruda") = WaitlistEntrant(
        entry = LotteryEntry(entrantId = name, status = status),
        user = User(id = name, name = name)
    )

    /** An active entrant shows their name without extra spaces. */
    @Test
    fun entrantShowsTheirName() {
        assertEquals("Faizaan Ruda", entrantDisplayName(User(name = "  Faizaan Ruda ")))
    }

    /** Deleted, removed and unnamed profiles show a placeholder instead of a name. */
    @Test
    fun entrantPlaceholders() {
        assertEquals("Deleted profile", entrantDisplayName(null))
        assertEquals("Removed profile", entrantDisplayName(User(name = "Manroj Gill", status = "removed")))
        assertEquals("Unnamed entrant", entrantDisplayName(User(name = "  ")))
    }

    /** Every known entry status has a plain label. */
    @Test
    fun entryStatusLabelsKnownStatuses() {
        assertEquals("Waiting", entryStatusLabel("waiting"))
        assertEquals("Selected", entryStatusLabel("selected"))
        assertEquals("Not selected", entryStatusLabel("not_selected"))
        assertEquals("Booked", entryStatusLabel("booked"))
        assertEquals("Declined", entryStatusLabel("declined"))
    }

    /** The join date is shown as a short date, or "Unknown date" when it is missing. */
    @Test
    fun formatJoinedDateShowsShortDate() {
        assertEquals("Oct 3, 2026", formatJoinedDate(parseLotteryDate("2026-10-03", utc), utc))
        assertEquals("Unknown date", formatJoinedDate(null, utc))
    }

    /** One entrant is singular; any other number is plural. */
    @Test
    fun entrantCountTextIsSingularOrPlural() {
        assertEquals("0 entrants", entrantCountText(0))
        assertEquals("1 entrant", entrantCountText(1))
        assertEquals("4 entrants", entrantCountText(4))
    }

    /** The summary counts each status, in a fixed order, and leaves out statuses with no one. */
    @Test
    fun waitlistSummaryCountsByStatus() {
        val entrants = listOf(
            entrant("selected", "a"),
            entrant("waiting", "b"),
            entrant("waiting", "c"),
            entrant("not_selected", "d")
        )

        assertEquals(
            "4 entrants · 2 waiting · 1 selected · 1 not selected",
            waitlistStatusSummary(entrants)
        )
    }

    /** Unknown statuses are counted after the known ones. */
    @Test
    fun waitlistSummaryIncludesUnknownStatuses() {
        assertEquals(
            "2 entrants · 1 booked · 1 on hold",
            waitlistStatusSummary(listOf(entrant("on_hold", "a"), entrant("booked", "b")))
        )
    }
}
