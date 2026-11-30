package com.example.zephyr_bbb.owner

import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery

/**
 * True when the user added campsites to another owner's shared lottery.
 * The lottery's creator is never a co-owner of their own lottery.
 * Co-owners can view the waitlist and notify entrants, but only the creator can edit the lottery.
 *
 * @param lottery The lottery to check
 * @param userId The signed-in user's ID; a blank ID is never a co-owner
 * @return True if the user is a co-owner but not the creator
 */
fun isLotteryCoOwner(lottery: Lottery, userId: String): Boolean {
    return userId.isNotBlank() &&
            lottery.ownerId != userId &&
            userId in lottery.coOwnerIds
}

/**
 * Counts the owners offering campsites in a lottery: the creator plus each co-owner.
 * Always at least 1.
 *
 * @param lottery The lottery to count owners for
 * @return The number of different owners, at least 1
 */
fun lotteryOwnerCount(lottery: Lottery): Int {
    return (listOf(lottery.ownerId) + lottery.coOwnerIds)
        .filter { it.isNotBlank() }
        .distinct()
        .size
        .coerceAtLeast(1)
}

/**
 * The line shown under a lottery that describes how it is shared, e.g.
 * "Shared with 2 other owners".
 *
 * @param lottery The lottery to describe
 * @param userId The signed-in user's ID
 * @return The label to show, or null for a lottery that is not shared
 */
fun sharedLotteryLabel(lottery: Lottery, userId: String): String? {
    if (isLotteryCoOwner(lottery, userId)) {
        return "Shared lottery · you added campsites"
    }

    val otherOwners = lotteryOwnerCount(lottery) - 1

    return when {
        otherOwners == 1 -> "Shared with 1 other owner"
        otherOwners > 1 -> "Shared with $otherOwners other owners"
        lottery.sharedWithOwners -> "Open to other owners"
        else -> null
    }
}

/**
 * Returns the owner's campsites that are not already in the lottery,
 * so the join dialog only offers campsites that can still be added.
 *
 * @param myCampsites The signed-in owner's campsites
 * @param lottery The shared lottery being joined
 * @return The owner's campsites that can still be added
 */
fun joinableCampsites(myCampsites: List<Campsite>, lottery: Lottery): List<Campsite> {
    return myCampsites.filter { it.id !in lottery.campsiteIds }
}

/**
 * Returns the campsite IDs in any of the lotteries whose names are not known yet,
 * so a screen can look up campsites that belong to other owners.
 *
 * @param lotteries The lotteries being shown
 * @param knownNames Campsite names already loaded, keyed by campsite ID
 * @return Each campsite ID that still needs its name loaded, once
 */
fun missingCampsiteIds(lotteries: List<Lottery>, knownNames: Map<String, String>): List<String> {
    return lotteries
        .flatMap { it.campsiteIds }
        .filter { it.isNotBlank() && it !in knownNames }
        .distinct()
}
