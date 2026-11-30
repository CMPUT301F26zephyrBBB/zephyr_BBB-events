package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.campsitesAddedBy
import com.example.zephyr_bbb.database.model.withCreatorCampsites
import com.example.zephyr_bbb.database.model.withJoinedCampsites
import com.example.zephyr_bbb.database.model.withoutCampsite
import com.example.zephyr_bbb.database.model.withoutCoOwner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for LotteryCampsites.kt: how a lottery's campsiteIds and campsitesByOwner are kept in
 * step when owners create, edit, join and leave a shared lottery, and when an admin removes a
 * campsite. They run on the computer with no emulator.
 * Every result is also checked with assertInStep, which is the same rule the Firestore rules rely on:
 * campsiteIds holds exactly the campsites in campsitesByOwner.
 */
class LotteryCampsitesTest {

    // owner_a created the lottery with a1 and a2; owner_b added b1
    private val sharedLottery = Lottery(
        id = "l1",
        ownerId = "owner_a",
        campsiteIds = listOf("a1", "a2", "b1"),
        coOwnerIds = listOf("owner_b"),
        campsitesByOwner = mapOf(
            "owner_a" to listOf("a1", "a2"),
            "owner_b" to listOf("b1")
        ),
        sharedWithOwners = true,
        status = "open"
    )

    /**
     * Checks that campsiteIds lists exactly the campsites in campsitesByOwner.
     *
     * @param lottery The lottery to check
     */
    private fun assertInStep(lottery: Lottery) {
        assertEquals(
            lottery.campsitesByOwner.values.flatten().toSet(),
            lottery.campsiteIds.toSet()
        )
        assertEquals(lottery.campsiteIds.distinct(), lottery.campsiteIds)
    }

    /** An owner's campsites are looked up by their ID; anyone else has none. */
    @Test
    fun campsitesAddedByLooksUpOwner() {
        assertEquals(listOf("a1", "a2"), sharedLottery.campsitesAddedBy("owner_a"))
        assertEquals(listOf("b1"), sharedLottery.campsitesAddedBy("owner_b"))
        assertTrue(sharedLottery.campsitesAddedBy("owner_c").isEmpty())
    }

    /** A new lottery puts every chosen campsite under the creator, once each. */
    @Test
    fun creatingPutsCampsitesUnderCreator() {
        val created = Lottery(ownerId = "owner_a")
            .withCreatorCampsites("owner_a", listOf("a1", "a2", "a1", ""))

        assertEquals(listOf("a1", "a2"), created.campsiteIds)
        assertEquals(mapOf("owner_a" to listOf("a1", "a2")), created.campsitesByOwner)
        assertInStep(created)
    }

    /** The creator can swap their own campsites, and co-owners' campsites are kept. */
    @Test
    fun creatorEditKeepsCoOwnerCampsites() {
        val edited = sharedLottery.withCreatorCampsites("owner_a", listOf("a2", "a3"))

        assertEquals(listOf("a2", "a3"), edited.campsitesAddedBy("owner_a"))
        assertEquals(listOf("b1"), edited.campsitesAddedBy("owner_b"))
        assertEquals(setOf("a2", "a3", "b1"), edited.campsiteIds.toSet())
        assertInStep(edited)
    }

    /** The edit form includes co-owners' campsites, but they stay under the co-owner. */
    @Test
    fun creatorCannotClaimCoOwnerCampsite() {
        val edited = sharedLottery.withCreatorCampsites("owner_a", listOf("a1", "a2", "b1"))

        assertEquals(listOf("a1", "a2"), edited.campsitesAddedBy("owner_a"))
        assertEquals(listOf("b1"), edited.campsitesAddedBy("owner_b"))
        assertInStep(edited)
    }

    /** A lottery saved before campsitesByOwner existed puts the edited campsites under the creator. */
    @Test
    fun creatorEditOfOlderLottery() {
        val older = Lottery(ownerId = "owner_a", campsiteIds = listOf("a1"))
        val edited = older.withCreatorCampsites("owner_a", listOf("a1", "a2"))

        assertEquals(mapOf("owner_a" to listOf("a1", "a2")), edited.campsitesByOwner)
        assertInStep(edited)
    }

    /** Joining adds the owner's new campsites at the end and makes them a co-owner. */
    @Test
    fun joiningAddsCampsitesUnderNewOwner() {
        val joined = sharedLottery.withJoinedCampsites("owner_c", listOf("c1", "c2"))

        assertEquals(listOf("a1", "a2", "b1", "c1", "c2"), joined.campsiteIds)
        assertEquals(listOf("owner_b", "owner_c"), joined.coOwnerIds)
        assertEquals(listOf("c1", "c2"), joined.campsitesAddedBy("owner_c"))
        assertEquals(listOf("b1"), joined.campsitesAddedBy("owner_b"))
        assertInStep(joined)
    }

    /** A co-owner joining again adds to their entry and is listed once. */
    @Test
    fun coOwnerCanAddMoreCampsites() {
        val joined = sharedLottery.withJoinedCampsites("owner_b", listOf("b2"))

        assertEquals(listOf("b1", "b2"), joined.campsitesAddedBy("owner_b"))
        assertEquals(listOf("owner_b"), joined.coOwnerIds)
        assertInStep(joined)
    }

    /** Campsites already in the lottery are skipped, so nobody can claim another owner's campsite. */
    @Test
    fun joiningSkipsCampsitesAlreadyInLottery() {
        val joined = sharedLottery.withJoinedCampsites("owner_c", listOf("a1", "c1", "c1"))

        assertEquals(listOf("c1"), joined.campsitesAddedBy("owner_c"))
        assertEquals(listOf("a1", "a2"), joined.campsitesAddedBy("owner_a"))
        assertInStep(joined)
    }

    /** Joining with only campsites already in the lottery adds nothing. */
    @Test
    fun joiningWithNothingNewAddsNothing() {
        val joined = sharedLottery.withJoinedCampsites("owner_c", listOf("a1", "b1"))

        assertEquals(sharedLottery.campsiteIds, joined.campsiteIds)
        assertTrue(joined.campsitesAddedBy("owner_c").isEmpty())
    }

    /** Leaving removes only the co-owner's own campsites and their entry. */
    @Test
    fun leavingRemovesOnlyOwnCampsites() {
        val left = sharedLottery.withoutCoOwner("owner_b")

        assertEquals(listOf("a1", "a2"), left.campsiteIds)
        assertTrue(left.coOwnerIds.isEmpty())
        assertEquals(mapOf("owner_a" to listOf("a1", "a2")), left.campsitesByOwner)
        assertInStep(left)
    }

    /** Removing a campsite takes it out of the list and the owner's entry. */
    @Test
    fun removingCampsiteUpdatesListAndMap() {
        val removed = sharedLottery.withoutCampsite("a1")

        assertEquals(listOf("a2", "b1"), removed.campsiteIds)
        assertEquals(listOf("a2"), removed.campsitesAddedBy("owner_a"))
        assertEquals(listOf("b1"), removed.campsitesAddedBy("owner_b"))
        assertInStep(removed)
    }

    /** Removing a co-owner's last campsite leaves them an empty entry. */
    @Test
    fun removingLastCampsiteLeavesEmptyEntry() {
        val removed = sharedLottery.withoutCampsite("b1")

        assertEquals(emptyList<String>(), removed.campsitesByOwner["owner_b"])
        assertEquals(listOf("owner_b"), removed.coOwnerIds)
        assertInStep(removed)
    }
}
