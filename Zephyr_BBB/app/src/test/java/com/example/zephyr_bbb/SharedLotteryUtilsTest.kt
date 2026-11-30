package com.example.zephyr_bbb

import androidx.compose.runtime.saveable.SaverScope
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.isHostedBy
import com.example.zephyr_bbb.owner.LotteryFormFields
import com.example.zephyr_bbb.owner.LotteryFormFieldsSaver
import com.example.zephyr_bbb.owner.isLotteryCoOwner
import com.example.zephyr_bbb.owner.joinableCampsites
import com.example.zephyr_bbb.owner.lotteryOwnerCount
import com.example.zephyr_bbb.owner.missingCampsiteIds
import com.example.zephyr_bbb.owner.sharedLotteryLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for SharedLotteryUtils.kt and Lottery.isHostedBy: the rules for lotteries that several
 * campsite owners share. They run on the computer with no emulator.
 * The creator and co-owners host the lottery; only co-owners are co-owners.
 * Owners are counted once each, and shared lotteries are labelled for the owner viewing them.
 * The join dialog only offers campsites not already in the lottery.
 * Campsite names that still need loading are found once each.
 * The form's share setting survives screen rotation.
 */
class SharedLotteryUtilsTest {

    private val sharedLottery = Lottery(
        id = "l1",
        ownerId = "owner_a",
        title = "October Foothills",
        campsiteIds = listOf("a1", "b1"),
        coOwnerIds = listOf("owner_b"),
        sharedWithOwners = true,
        status = "open"
    )

    private val privateLottery = Lottery(
        id = "l2",
        ownerId = "owner_a",
        campsiteIds = listOf("a1"),
        status = "open"
    )

    /** The creator and a co-owner host the lottery; anyone else does not. */
    @Test
    fun creatorAndCoOwnersHostLottery() {
        assertTrue(sharedLottery.isHostedBy("owner_a"))
        assertTrue(sharedLottery.isHostedBy("owner_b"))
        assertFalse(sharedLottery.isHostedBy("owner_c"))
    }

    /** A blank user ID never hosts a lottery, even one with a blank owner. */
    @Test
    fun blankUserDoesNotHostLottery() {
        assertFalse(sharedLottery.isHostedBy(""))
        assertFalse(Lottery(ownerId = "").isHostedBy(""))
    }

    /** Only owners in coOwnerIds are co-owners; the creator and strangers are not. */
    @Test
    fun onlyAddedOwnersAreCoOwners() {
        assertTrue(isLotteryCoOwner(sharedLottery, "owner_b"))
        assertFalse(isLotteryCoOwner(sharedLottery, "owner_a"))
        assertFalse(isLotteryCoOwner(sharedLottery, "owner_c"))
        assertFalse(isLotteryCoOwner(sharedLottery, ""))
    }

    /** The creator and each co-owner are counted once. */
    @Test
    fun ownerCountIncludesCreatorAndCoOwners() {
        assertEquals(1, lotteryOwnerCount(privateLottery))
        assertEquals(2, lotteryOwnerCount(sharedLottery))
        assertEquals(
            3,
            lotteryOwnerCount(
                sharedLottery.copy(coOwnerIds = listOf("owner_b", "owner_c", "owner_b", "owner_a"))
            )
        )
    }

    /** The creator sees how many other owners joined; a co-owner sees that they added campsites. */
    @Test
    fun sharedLabelDependsOnViewer() {
        assertEquals("Shared with 1 other owner", sharedLotteryLabel(sharedLottery, "owner_a"))
        assertEquals("Shared lottery · you added campsites", sharedLotteryLabel(sharedLottery, "owner_b"))
        assertEquals(
            "Shared with 2 other owners",
            sharedLotteryLabel(sharedLottery.copy(coOwnerIds = listOf("owner_b", "owner_c")), "owner_a")
        )
    }

    /** A shared lottery nobody has joined is open to other owners; a private one has no label. */
    @Test
    fun sharedLabelForUnjoinedAndPrivateLotteries() {
        assertEquals(
            "Open to other owners",
            sharedLotteryLabel(sharedLottery.copy(coOwnerIds = emptyList()), "owner_a")
        )
        assertNull(sharedLotteryLabel(privateLottery, "owner_a"))
    }

    /** Campsites already in the lottery are not offered again. */
    @Test
    fun joinableCampsitesSkipsCampsitesAlreadyInLottery() {
        val myCampsites = listOf(
            Campsite(id = "b1", name = "Willow Bend B04"),
            Campsite(id = "b2", name = "Elk Ridge C07")
        )

        assertEquals(listOf("b2"), joinableCampsites(myCampsites, sharedLottery).map { it.id })
        assertTrue(joinableCampsites(emptyList(), sharedLottery).isEmpty())
    }

    /** Only campsite IDs without a known name are returned, each once, and blanks are ignored. */
    @Test
    fun missingCampsiteIdsReturnsUnknownIdsOnce() {
        val lotteries = listOf(
            sharedLottery,
            privateLottery.copy(campsiteIds = listOf("a1", "c1", "", "b1"))
        )

        assertEquals(
            listOf("b1", "c1"),
            missingCampsiteIds(lotteries, mapOf("a1" to "Pine Creek A12"))
        )
        assertTrue(missingCampsiteIds(emptyList(), emptyMap()).isEmpty())
    }

    /** The share setting is kept when the form is saved and restored on rotation. */
    @Test
    fun sharedSettingSurvivesSaveAndRestore() {
        val fields = LotteryFormFields(title = "October Foothills", sharedWithOwners = true)
        val saved = with(LotteryFormFieldsSaver) { SaverScope { true }.save(fields) }!!
        assertEquals(fields, LotteryFormFieldsSaver.restore(saved))
    }
}
