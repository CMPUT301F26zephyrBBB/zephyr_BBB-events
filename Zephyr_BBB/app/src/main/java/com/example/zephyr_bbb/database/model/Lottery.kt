package com.example.zephyr_bbb.database.model

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.ServerTimestamp
/**
 * Stores a lottery offering one or more campsites.
 * Registration and booking have separate time windows.
 * Stay dates use YYYY-MM-DD, with the end date excluded.
 *
 * ownerId is the owner who created the lottery. When sharedWithOwners is true,
 * other campsite owners can add their own campsites to it for the same period;
 * they are then listed in coOwnerIds.
 *
 * campsitesByOwner records which owner added each campsite, keyed by owner ID.
 * campsiteIds always holds every campsite in the map, and is kept for queries and
 * reservations. Update both together with the functions in LotteryCampsites.kt.
 * Lotteries created before this field existed have an empty map.
 *
 * @property coOwnerIds Owners who added their campsites to this lottery, not including ownerId
 * @property sharedWithOwners True when other owners may add their campsites. Not named
 * "isShared", because Firestore would save that property as "shared"
 * @property campsitesByOwner The campsites each owner added, keyed by owner ID
 */
data class Lottery(
    @get:DocumentId
    var id: String = "",

    var ownerId: String = "",
    var title: String = "",
    var campsiteIds: List<String> = emptyList(),

    var registrationOpensAt: Timestamp? = null,
    var registrationClosesAt: Timestamp? = null,

    var bookingOpensAt: Timestamp? = null,
    var bookingClosesAt: Timestamp? = null,

    var stayStartDate: String = "",
    var stayEndDate: String = "",

    var winnerCount: Long = 1,
    var waitlistCapacity: Long? = null,
    var entryCount: Long = 0,

    var status: String = "draft",
    var drawnAt: Timestamp? = null,

    var coOwnerIds: List<String> = emptyList(),
    var sharedWithOwners: Boolean = false,
    var campsitesByOwner: Map<String, List<String>> = emptyMap(),

    @get:ServerTimestamp
    var createdAt: Timestamp? = null,
    @get:ServerTimestamp
    var updatedAt: Timestamp? = null
)

/**
 * True when the user created this lottery or added campsites to it as a co-owner.
 * Hosts can view the waitlist and notify its entrants.
 *
 * @param userId The user to check, normally the signed-in user's ID
 * @return True if the user is the lottery's owner or one of its co-owners
 */
fun Lottery.isHostedBy(userId: String): Boolean {
    if (userId.isBlank()) {
        return false
    }
    return ownerId == userId || userId in coOwnerIds
}
