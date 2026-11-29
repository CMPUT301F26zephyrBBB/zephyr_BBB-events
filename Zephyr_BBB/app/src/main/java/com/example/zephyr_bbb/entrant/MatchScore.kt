package com.example.zephyr_bbb.entrant

import com.example.zephyr_bbb.database.model.Campsite
import kotlin.math.roundToInt

// Match score for the entrant's search results (WOW factor: match score).
// Gives each campsite a percentage for how well it fits the entrant's filters, so the search
// list can be sorted best match first and each card can show its score.
// Outstanding issues: amenities are compared to the free text tags an owner typed, so "firepit"
// doesn't match "fire pit". Dates are not scored because the search already hides campsites
// that are booked on any of the requested nights.

/**
 * Works out how well a campsite matches the entrant's search filters.
 *
 * The score is a weighted average of the parts the entrant actually filtered on:
 * amenities, number of guests, location and search text. The rating is not a filter, so it is
 * not part of the score; it only orders campsites with the same score.
 * When the entrant has not filtered on anything, there is nothing to match and no score is given.
 */
internal object MatchScore {

    /** Weight of the share of requested amenities the campsite has. */
    const val AMENITY_WEIGHT = 40.0

    /** Weight of how closely the group size fits the campsite's maximum occupancy. */
    const val GUEST_WEIGHT = 20.0

    /** Weight of how closely the campsite's location matches the location filter. */
    const val LOCATION_WEIGHT = 15.0

    /** Weight of where the search text was found (name, tags or description). */
    const val TEXT_WEIGHT = 15.0

    /** Rating used to break ties for a campsite nobody has rated yet, so it is not punished. */
    const val UNRATED_SCORE = 0.5

    /**
     * Splits the amenities filter into the separate amenities the entrant asked for.
     *
     * @param amenities comma separated amenities, for example "fire pit, potable water"
     * @return the trimmed, non-empty amenities
     */
    fun wantedAmenities(amenities: String): List<String> =
        amenities.split(",").map { it.trim() }.filter { it.isNotEmpty() }

    /**
     * Counts how many of the requested amenities the campsite has.
     * An amenity counts when it is part of one of the campsite's tags, ignoring case.
     *
     * @param campsite the campsite to check
     * @param wanted the amenities the entrant asked for
     * @return how many of [wanted] the campsite has
     */
    fun amenitiesMatched(campsite: Campsite, wanted: List<String>): Int =
        wanted.count { amenity -> campsite.tags.any { it.contains(amenity, ignoreCase = true) } }

    /**
     * Share of the requested amenities the campsite has.
     *
     * @param campsite the campsite to check
     * @param amenities the comma separated amenities filter
     * @return a value from 0 to 1, or null when no amenities were requested
     */
    fun amenityScore(campsite: Campsite, amenities: String): Double? {
        val wanted = wantedAmenities(amenities)
        if (wanted.isEmpty()) return null
        return amenitiesMatched(campsite, wanted).toDouble() / wanted.size
    }

    /**
     * How well the group fits the campsite. Fitting at all earns half of the score, and the
     * other half goes to how snug the fit is, so a site for 4 is a better match for 4 guests
     * than a site for 20, without the bigger site being ranked as a poor match.
     *
     * @param campsite the campsite to check
     * @param guests the number of guests the entrant asked for
     * @return a value from 0.5 to 1 when the group fits, 0 when it does not, or null when the
     *   guest filter is not used (1 guest)
     */
    fun guestScore(campsite: Campsite, guests: Long): Double? {
        if (guests <= 1) return null
        if (campsite.maxOccupancy < guests) return 0.0
        return 0.5 + 0.5 * guests.toDouble() / campsite.maxOccupancy
    }

    /**
     * How closely the campsite's location matches the location filter.
     * A whole match of the location or one of its comma separated parts ("Jasper" for
     * "Jasper, Alberta") scores 1, a partial match ("Jas") scores 0.5.
     *
     * @param campsite the campsite to check
     * @param location the location filter
     * @return a value from 0 to 1, or null when no location was entered
     */
    fun locationScore(campsite: Campsite, location: String): Double? {
        val wanted = location.trim()
        if (wanted.isEmpty()) return null
        val name = campsite.locationName.trim()
        val parts = name.split(",").map { it.trim() }
        return when {
            name.equals(wanted, ignoreCase = true) -> 1.0
            parts.any { it.equals(wanted, ignoreCase = true) } -> 1.0
            name.contains(wanted, ignoreCase = true) -> 0.5
            else -> 0.0
        }
    }

    /**
     * Where the search text was found. A match in the name is worth more than one in a tag,
     * which is worth more than one in the description.
     *
     * @param campsite the campsite to check
     * @param searchText the text typed in the search bar
     * @return a value from 0 to 1, or null when the search bar is empty
     */
    fun textScore(campsite: Campsite, searchText: String): Double? {
        val text = searchText.trim()
        if (text.isEmpty()) return null
        return when {
            campsite.name.contains(text, ignoreCase = true) -> 1.0
            campsite.tags.any { it.contains(text, ignoreCase = true) } -> 0.75
            campsite.description.contains(text, ignoreCase = true) -> 0.5
            else -> 0.0
        }
    }

    /**
     * The campsite's average rating scaled to 0 to 1, or [UNRATED_SCORE] if it has no ratings.
     * Used to order campsites that have the same match score.
     *
     * @param campsite the campsite to check
     */
    fun ratingScore(campsite: Campsite): Double =
        campsite.averageRating()?.let { (it / 5.0).coerceIn(0.0, 1.0) } ?: UNRATED_SCORE

    /**
     * The campsite's match score as a whole percentage.
     *
     * @param campsite the campsite to score
     * @param filters the entrant's search filters
     * @return a value from 0 to 100, or null when the entrant has not filtered on anything
     */
    fun score(campsite: Campsite, filters: CampsiteSearchFilters): Int? {
        val parts = listOfNotNull(
            amenityScore(campsite, filters.amenities)?.let { it to AMENITY_WEIGHT },
            guestScore(campsite, filters.guests)?.let { it to GUEST_WEIGHT },
            locationScore(campsite, filters.location)?.let { it to LOCATION_WEIGHT },
            textScore(campsite, filters.searchText)?.let { it to TEXT_WEIGHT }
        )
        if (parts.isEmpty()) return null
        val total = parts.sumOf { (value, weight) -> value * weight }
        val weights = parts.sumOf { (_, weight) -> weight }
        return (100 * total / weights).roundToInt()
    }

    /**
     * Sorts campsites best match first. Ties are broken by rating, then by name.
     * When the entrant has not filtered on anything the order is left unchanged.
     *
     * @param campsites the search results
     * @param filters the filters the search was run with
     * @return the campsites in ranked order
     */
    fun rank(campsites: List<Campsite>, filters: CampsiteSearchFilters): List<Campsite> {
        // Each campsite is scored once here instead of on every comparison
        val scores = campsites.associateWith { score(it, filters) }
        if (scores.values.all { it == null }) return campsites
        return campsites.sortedWith(
            compareByDescending<Campsite> { scores[it] ?: 0 }
                .thenByDescending { ratingScore(it) }
                .thenBy { it.name.lowercase() }
        )
    }

    /**
     * Badge text for a score, for example "92% match".
     *
     * @param score the match score from 0 to 100
     */
    fun label(score: Int): String = "$score% match"

    /**
     * Line saying how many of the requested amenities a campsite has,
     * for example "Has 2 of 3 amenities".
     *
     * @param campsite the campsite to check
     * @param amenities the comma separated amenities filter
     * @return the text, or null when no amenities were requested
     */
    fun amenityText(campsite: Campsite, amenities: String): String? {
        val wanted = wantedAmenities(amenities)
        if (wanted.isEmpty()) return null
        val matched = amenitiesMatched(campsite, wanted)
        return if (wanted.size == 1) {
            if (matched == 1) "Has ${wanted.first()}" else "Missing ${wanted.first()}"
        } else {
            "Has $matched of ${wanted.size} amenities"
        }
    }
}
