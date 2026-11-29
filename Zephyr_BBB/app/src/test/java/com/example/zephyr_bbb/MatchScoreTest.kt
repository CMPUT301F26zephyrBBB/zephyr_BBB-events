package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.entrant.CampsiteSearchFilters
import com.example.zephyr_bbb.entrant.MatchScore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

// Unit tests for MatchScore.kt
// Checks each part of the match score, the weighted total, the ranking order and the text
// shown on the search result cards.

class MatchScoreTest {

    // Average rating 175 / 38 = 4.6
    private val pineCreek = Campsite(
        name = "Pine Creek A12",
        description = "Quiet forest site near the river",
        locationName = "Jasper, Alberta",
        maxOccupancy = 6,
        tags = listOf("Fire pit", "Potable water", "Nearby toilets", "Family-friendly"),
        ratingSum = 175,
        ratingCount = 38
    )

    // Average rating 40 / 10 = 4.0
    private val lakeview = Campsite(
        name = "Lakeview Group Site",
        description = "Large site on the lake with a fire ring",
        locationName = "Banff, Alberta",
        maxOccupancy = 20,
        tags = listOf("Fire pit", "Lake access"),
        ratingSum = 40,
        ratingCount = 10
    )

    private val willowBend = Campsite(
        name = "Willow Bend B04",
        locationName = "Jasper National Park",
        maxOccupancy = 4
    )

    private val tolerance = 0.0001

    @Test
    fun wantedAmenities_trimsAndDropsBlanks() {
        assertEquals(
            listOf("fire pit", "potable water"),
            MatchScore.wantedAmenities(" fire pit , , potable water ,")
        )
        assertEquals(emptyList<String>(), MatchScore.wantedAmenities(""))
    }

    @Test
    fun amenityScore_isShareOfRequestedAmenities() {
        assertEquals(1.0, MatchScore.amenityScore(pineCreek, "fire pit, potable water")!!, tolerance)
        assertEquals(0.5, MatchScore.amenityScore(lakeview, "fire pit, potable water")!!, tolerance)
        assertEquals(0.0, MatchScore.amenityScore(willowBend, "fire pit")!!, tolerance)
    }

    @Test
    fun amenityScore_ignoresCaseAndMatchesPartOfATag() {
        assertEquals(1.0, MatchScore.amenityScore(pineCreek, "FIRE, water")!!, tolerance)
    }

    @Test
    fun amenityScore_isNullWithoutAmenities() {
        assertNull(MatchScore.amenityScore(pineCreek, " , "))
    }

    @Test
    fun guestScore_rewardsASnugFit() {
        assertEquals(1.0, MatchScore.guestScore(willowBend, 4)!!, tolerance)
        // 0.5 for fitting plus 0.5 * 4/20 for how snug it is
        assertEquals(0.6, MatchScore.guestScore(lakeview, 4)!!, tolerance)
    }

    @Test
    fun guestScore_isZeroWhenTheGroupDoesNotFit() {
        assertEquals(0.0, MatchScore.guestScore(willowBend, 5)!!, tolerance)
    }

    @Test
    fun guestScore_isNullForTheDefaultOfOneGuest() {
        assertNull(MatchScore.guestScore(pineCreek, 1))
    }

    @Test
    fun locationScore_wholeLocationOrPartIsAFullMatch() {
        assertEquals(1.0, MatchScore.locationScore(pineCreek, "Jasper, Alberta")!!, tolerance)
        assertEquals(1.0, MatchScore.locationScore(pineCreek, "jasper")!!, tolerance)
        assertEquals(1.0, MatchScore.locationScore(pineCreek, " Alberta ")!!, tolerance)
    }

    @Test
    fun locationScore_partialMatchIsHalf() {
        assertEquals(0.5, MatchScore.locationScore(pineCreek, "Jas")!!, tolerance)
        assertEquals(0.5, MatchScore.locationScore(willowBend, "Jasper")!!, tolerance)
    }

    @Test
    fun locationScore_noMatchIsZeroAndBlankIsNull() {
        assertEquals(0.0, MatchScore.locationScore(lakeview, "Jasper")!!, tolerance)
        assertNull(MatchScore.locationScore(lakeview, "  "))
    }

    @Test
    fun textScore_nameBeatsTagBeatsDescription() {
        assertEquals(1.0, MatchScore.textScore(pineCreek, "pine creek")!!, tolerance)
        assertEquals(0.75, MatchScore.textScore(pineCreek, "toilets")!!, tolerance)
        assertEquals(0.5, MatchScore.textScore(pineCreek, "river")!!, tolerance)
        assertEquals(0.0, MatchScore.textScore(pineCreek, "beach")!!, tolerance)
        assertNull(MatchScore.textScore(pineCreek, ""))
    }

    @Test
    fun ratingScore_scalesAverageAndIsNeutralWhenUnrated() {
        assertEquals(0.8, MatchScore.ratingScore(lakeview), tolerance)
        assertEquals(MatchScore.UNRATED_SCORE, MatchScore.ratingScore(willowBend), tolerance)
    }

    @Test
    fun score_isNullWithoutFilters() {
        assertNull(MatchScore.score(pineCreek, CampsiteSearchFilters()))
    }

    @Test
    fun score_amenitiesOnly() {
        val filters = CampsiteSearchFilters(amenities = "fire pit, potable water")
        assertEquals(100, MatchScore.score(pineCreek, filters))
        assertEquals(50, MatchScore.score(lakeview, filters))
    }

    @Test
    fun score_ignoresRating() {
        // Same campsite with and without ratings: the rating is not a filter
        val filters = CampsiteSearchFilters(amenities = "fire pit")
        assertEquals(
            MatchScore.score(lakeview, filters),
            MatchScore.score(lakeview.copy(ratingSum = 0, ratingCount = 0), filters)
        )
    }

    @Test
    fun score_combinesEveryActiveFilter() {
        val filters = CampsiteSearchFilters(
            location = "Jasper",
            amenities = "fire pit, potable water",
            guests = 4
        )
        // (1.0 * 40 + (0.5 + 0.5 * 4/6) * 20 + 1.0 * 15) / 75
        assertEquals(96, MatchScore.score(pineCreek, filters))
    }

    @Test
    fun score_unratedPerfectFitIsAFullMatch() {
        val filters = CampsiteSearchFilters(location = "Jasper National Park", guests = 4)
        assertEquals(100, MatchScore.score(willowBend, filters))
    }

    @Test
    fun rank_putsTheBestMatchFirst() {
        val filters = CampsiteSearchFilters(amenities = "fire pit, potable water")
        assertEquals(
            listOf(pineCreek, lakeview, willowBend),
            MatchScore.rank(listOf(willowBend, lakeview, pineCreek), filters)
        )
    }

    @Test
    fun rank_keepsTheOrderWithoutFilters() {
        val campsites = listOf(willowBend, lakeview, pineCreek)
        assertEquals(campsites, MatchScore.rank(campsites, CampsiteSearchFilters()))
    }

    @Test
    fun rank_breaksTiesByRatingThenName() {
        // All three have the fire pit, so they tie at 100% and the rating (4.6 vs 4.55) decides
        val higher = Campsite(name = "Zulu", tags = listOf("Fire pit"), ratingSum = 46, ratingCount = 10)
        val alpha = Campsite(name = "Alpha", tags = listOf("Fire pit"), ratingSum = 91, ratingCount = 20)
        val bravo = Campsite(name = "bravo", tags = listOf("Fire pit"), ratingSum = 91, ratingCount = 20)
        val filters = CampsiteSearchFilters(amenities = "fire pit")
        assertEquals(100, MatchScore.score(higher, filters))
        assertEquals(100, MatchScore.score(alpha, filters))
        // Alpha and bravo tie exactly, so they are ordered by name ignoring case
        assertEquals(
            listOf(higher, alpha, bravo),
            MatchScore.rank(listOf(bravo, alpha, higher), filters)
        )
    }

    @Test
    fun label_showsPercentage() {
        assertEquals("92% match", MatchScore.label(92))
    }

    @Test
    fun amenityText_countsRequestedAmenities() {
        assertEquals("Has 1 of 2 amenities", MatchScore.amenityText(lakeview, "fire pit, potable water"))
        assertEquals("Has 2 of 2 amenities", MatchScore.amenityText(pineCreek, "fire pit, potable water"))
    }

    @Test
    fun amenityText_namesASingleAmenity() {
        assertEquals("Has fire pit", MatchScore.amenityText(pineCreek, "fire pit"))
        assertEquals("Missing fire pit", MatchScore.amenityText(willowBend, "fire pit"))
    }

    @Test
    fun amenityText_isNullWithoutAmenities() {
        assertNull(MatchScore.amenityText(pineCreek, ""))
    }
}
