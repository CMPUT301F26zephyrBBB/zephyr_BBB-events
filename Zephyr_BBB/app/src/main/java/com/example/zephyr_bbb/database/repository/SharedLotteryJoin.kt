package com.example.zephyr_bbb.database.repository

/*
 * Adding several campsites to a shared lottery, one write per campsite.
 * LotteryRepository.joinSharedLottery uses joinCampsitesInOrder to run the writes and
 * JoinCampsitesException to report the campsites that could not be added.
 * Nothing here reads or writes Firestore, so it is unit-tested in SharedLotteryJoinTest.
 */

/**
 * One campsite that could not be added to a shared lottery, and why.
 *
 * @property campsiteId The campsite's ID
 * @property campsiteName The campsite's name, or its ID if the name could not be read
 * @property reason Why it was not added, as a short lowercase phrase, e.g. "already in this lottery"
 */
data class CampsiteJoinFailure(
    val campsiteId: String,
    val campsiteName: String,
    val reason: String
)

/**
 * The result of trying to add one campsite to a shared lottery.
 */
sealed class CampsiteJoinResult {
    /** The campsite is now in the lottery (or this owner had already added it). */
    object Added : CampsiteJoinResult()

    /**
     * The campsite was not added.
     *
     * @property reason Why, as a short lowercase phrase
     * @property stopsJoin True when the reason applies to the whole lottery (for example,
     * registration has closed), so the remaining campsites would fail the same way
     */
    data class Failed(val reason: String, val stopsJoin: Boolean) : CampsiteJoinResult()
}

/**
 * Passed to onFailure by LotteryRepository.joinSharedLottery when one or more of the chosen
 * campsites could not be added. The campsites that were added stay in the lottery.
 * When addedCount is above 0, screens should refresh the lottery so the owner sees what was added.
 *
 * @property addedCount How many of the chosen campsites are now in the lottery
 * @property requestedCount How many campsites the owner chose
 * @property failures Every campsite that was not added, in the order chosen, with its reason
 */
class JoinCampsitesException(
    val addedCount: Int,
    val requestedCount: Int,
    val failures: List<CampsiteJoinFailure>
) : IllegalStateException(joinFailureMessage(addedCount, requestedCount, failures))

/**
 * The message shown when some or all chosen campsites were not added. Campsites that failed
 * for the same reason are listed together, in the order they were chosen. Examples:
 * - "Pine Creek A12 was not added: you can only add your own campsites."
 * - "Added 1 of 4 campsites. Not added: Elk Ridge C07 (already in this lottery);
 *   Cedar Flats, Willow Bend B04 (registration has closed)."
 *
 * @param addedCount How many campsites were added
 * @param requestedCount How many campsites the owner chose
 * @param failures The campsites that were not added
 * @return The message to show the owner, or "" when there are no failures
 */
fun joinFailureMessage(
    addedCount: Int,
    requestedCount: Int,
    failures: List<CampsiteJoinFailure>
): String {
    if (failures.isEmpty()) {
        return ""
    }

    if (requestedCount == 1 && failures.size == 1 && addedCount == 0) {
        val failure = failures.first()
        return "${failure.campsiteName} was not added: ${failure.reason}."
    }

    val chosen = if (requestedCount == 1) "1 campsite" else "$requestedCount campsites"
    val start = if (addedCount == 0) {
        "No campsites were added."
    } else {
        "Added $addedCount of $chosen."
    }

    // groupBy keeps reasons in the order they first appear
    val notAdded = failures
        .groupBy { it.reason }
        .map { (reason, group) ->
            "${group.joinToString(", ") { it.campsiteName }} ($reason)"
        }
        .joinToString("; ")

    return "$start Not added: $notAdded."
}

/**
 * Tries to add each campsite in order, one at a time, waiting for each before the next.
 * A campsite that fails for its own reason is recorded and the next one is still tried.
 * A failure that applies to the whole lottery stops the join: that campsite and every one
 * not yet tried are recorded with that reason.
 *
 * @param campsiteIds The campsites to add, in order
 * @param campsiteNames Campsite names keyed by ID, used in the failures; missing names use the ID
 * @param addOne Tries to add one campsite and reports the result once
 * @param onFinished is invoked once with how many were added and every failure
 */
fun joinCampsitesInOrder(
    campsiteIds: List<String>,
    campsiteNames: Map<String, String>,
    addOne: (campsiteId: String, onResult: (CampsiteJoinResult) -> Unit) -> Unit,
    onFinished: (addedCount: Int, failures: List<CampsiteJoinFailure>) -> Unit
) {
    /**
     * Builds the failure record for one campsite.
     *
     * @param campsiteId The campsite that was not added
     * @param reason Why it was not added
     * @return The failure, named with the campsite's name or its ID
     */
    fun failureFor(campsiteId: String, reason: String): CampsiteJoinFailure {
        return CampsiteJoinFailure(
            campsiteId = campsiteId,
            campsiteName = campsiteNames[campsiteId]?.ifBlank { null } ?: campsiteId,
            reason = reason
        )
    }

    /**
     * Adds campsiteIds[index], then the campsites after it.
     *
     * @param index The position of the campsite to add next
     * @param addedCount How many campsites have been added so far
     * @param failures The failures recorded so far
     */
    fun addFrom(index: Int, addedCount: Int, failures: List<CampsiteJoinFailure>) {
        if (index == campsiteIds.size) {
            onFinished(addedCount, failures)
            return
        }

        addOne(campsiteIds[index]) { result ->
            when (result) {
                is CampsiteJoinResult.Added ->
                    addFrom(index + 1, addedCount + 1, failures)

                is CampsiteJoinResult.Failed -> if (result.stopsJoin) {
                    // The rest would fail the same way, so record them without trying
                    val notTried = campsiteIds.drop(index).map { failureFor(it, result.reason) }
                    onFinished(addedCount, failures + notTried)
                } else {
                    addFrom(
                        index + 1,
                        addedCount,
                        failures + failureFor(campsiteIds[index], result.reason)
                    )
                }
            }
        }
    }

    addFrom(0, 0, emptyList())
}
