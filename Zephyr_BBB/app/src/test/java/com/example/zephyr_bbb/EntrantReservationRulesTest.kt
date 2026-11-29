package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.Reservation
import com.example.zephyr_bbb.entrant.EntrantUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Unit tests for the reservation rules in EntrantUtils
// (US 01.04.01, US 01.06.01, US 01.06.02, US 01.07.01, US 01.13.01).
// Runs on the computer only: no emulator, no Firebase, nothing is saved anywhere.

class EntrantReservationRulesTest {

    private val today = "2026-11-28"

    // A fake reservation that only exists in memory for the test
    private fun reservation(status: String, checkOut: String) =
        Reservation(status = status, checkInDate = "2026-11-01", checkOutDate = checkOut)

    @Test
    fun upcomingStay_isActive() {
        assertTrue(EntrantUtils.isActive(reservation("confirmed", "2026-12-12"), today))
    }

    @Test
    fun finishedStay_isNotActive() {
        assertFalse(EntrantUtils.isActive(reservation("confirmed", "2026-11-20"), today))
    }

    @Test
    fun cancelledStay_isNotActive() {
        assertFalse(EntrantUtils.isActive(reservation("cancelled", "2026-12-12"), today))
    }

    @Test
    fun finishedStay_canBeRated() {
        assertTrue(EntrantUtils.canRate(reservation("confirmed", "2026-11-20"), today))
    }

    @Test
    fun upcomingStay_cannotBeRated() {
        assertFalse(EntrantUtils.canRate(reservation("confirmed", "2026-12-12"), today))
    }

    @Test
    fun nightsBetween_listsEveryNight() {
        assertEquals(
            listOf("2026-12-10", "2026-12-11", "2026-12-12"),
            EntrantUtils.nightsBetween("2026-12-10", "2026-12-12")
        )
    }
}
