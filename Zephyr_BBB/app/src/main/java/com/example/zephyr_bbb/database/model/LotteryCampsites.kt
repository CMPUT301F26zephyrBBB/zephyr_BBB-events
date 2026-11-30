package com.example.zephyr_bbb.database.model

/*
 * Keeps a lottery's campsiteIds and campsitesByOwner in step.
 * Every change to which campsites a lottery offers goes through one of these functions,
 * so the list and the map always agree. The Firestore rules check the same things.
 * None of these functions read or write Firestore; the repositories save the result.
 */

/**
 * Returns the campsites the given owner added to this lottery, or an empty list.
 *
 * @param ownerId The owner to look up
 * @return The IDs of the campsites the owner added
 */
fun Lottery.campsitesAddedBy(ownerId: String): List<String> {
    return campsitesByOwner[ownerId].orEmpty()
}

/**
 * Returns this lottery with the creator's own campsites set to the ones they chose,
 * used when the creator creates or edits the lottery.
 * Campsites that co-owners added are always kept and stay under the co-owner's ID,
 * even if they are in selectedCampsiteIds, because the creator's form cannot remove them.
 *
 * @param creatorId The ID of the owner who created the lottery
 * @param selectedCampsiteIds The campsites chosen on the creator's form
 * @return A copy of the lottery with campsiteIds and campsitesByOwner updated
 */
fun Lottery.withCreatorCampsites(
    creatorId: String,
    selectedCampsiteIds: List<String>
): Lottery {
    val coOwnerCampsites = campsitesByOwner.filterKeys { it != creatorId }
    val coOwnerCampsiteIds = coOwnerCampsites.values.flatten()

    val creatorCampsiteIds = selectedCampsiteIds
        .filter { it.isNotBlank() && it !in coOwnerCampsiteIds }
        .distinct()

    return copy(
        campsiteIds = (creatorCampsiteIds + coOwnerCampsiteIds).distinct(),
        campsitesByOwner = coOwnerCampsites + (creatorId to creatorCampsiteIds)
    )
}

/**
 * Returns this lottery after another owner adds their campsites to it.
 * The owner becomes a co-owner. Campsites already in the lottery are skipped, so an owner
 * can never claim a campsite someone else added. New campsites go on the end of
 * campsiteIds, after the existing ones.
 * If nothing new was added, campsiteIds is unchanged; callers should treat that as an error.
 *
 * @param ownerId The owner joining the lottery
 * @param newCampsiteIds The owner's campsites to add
 * @return A copy of the lottery with the new campsites and co-owner added
 */
fun Lottery.withJoinedCampsites(
    ownerId: String,
    newCampsiteIds: List<String>
): Lottery {
    val added = newCampsiteIds
        .filter { it.isNotBlank() && it !in campsiteIds }
        .distinct()

    return copy(
        campsiteIds = campsiteIds + added,
        coOwnerIds = (coOwnerIds + ownerId).distinct(),
        campsitesByOwner = campsitesByOwner +
                (ownerId to (campsitesAddedBy(ownerId) + added).distinct())
    )
}

/**
 * Returns this lottery after a co-owner leaves it.
 * Removes the co-owner, their entry in campsitesByOwner, and only the campsites they added.
 * Campsites that other owners added are never removed.
 *
 * @param ownerId The co-owner leaving the lottery
 * @return A copy of the lottery without the co-owner or their campsites
 */
fun Lottery.withoutCoOwner(ownerId: String): Lottery {
    val theirCampsites = campsitesAddedBy(ownerId).toSet()

    return copy(
        campsiteIds = campsiteIds.filter { it !in theirCampsites },
        coOwnerIds = coOwnerIds.filter { it != ownerId },
        campsitesByOwner = campsitesByOwner - ownerId
    )
}

/**
 * Returns this lottery with one campsite removed from campsiteIds and from whichever
 * owner's entry in campsitesByOwner it was listed under. Used when an admin removes
 * a campsite listing. Owners whose last campsite is removed keep an empty entry.
 *
 * @param campsiteId The campsite to remove
 * @return A copy of the lottery without the campsite
 */
fun Lottery.withoutCampsite(campsiteId: String): Lottery {
    return copy(
        campsiteIds = campsiteIds.filter { it != campsiteId },
        campsitesByOwner = campsitesByOwner.mapValues { (_, ids) ->
            ids.filter { it != campsiteId }
        }
    )
}
