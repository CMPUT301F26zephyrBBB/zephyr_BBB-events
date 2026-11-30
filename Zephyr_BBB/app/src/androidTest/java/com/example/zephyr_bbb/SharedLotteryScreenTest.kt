package com.example.zephyr_bbb

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.owner.JoinSharedLotteryDialog
import com.example.zephyr_bbb.owner.LotteryDetailsContent
import com.example.zephyr_bbb.owner.LotteryForm
import com.example.zephyr_bbb.owner.LotteryFormFields
import com.example.zephyr_bbb.owner.OwnerMyLotteriesContent
import com.example.zephyr_bbb.owner.parseLotteryDate
import com.example.zephyr_bbb.owner.parseLotteryEndDate
import com.example.zephyr_bbb.owner.toFormFields
import com.example.zephyr_bbb.owner.toLottery
import com.google.firebase.Timestamp
import junit.framework.TestCase.assertEquals
import junit.framework.TestCase.assertFalse
import junit.framework.TestCase.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests for listing campsites from several owners in one lottery. They run on the emulator with
 * fake lotteries and campsites, so they do not use Firebase.
 * The lottery form can share a lottery with other owners, and the setting is saved.
 * My Lotteries labels shared lotteries and lists other owners' shared lotteries to join.
 * The join dialog only adds the campsites the owner ticks.
 * On Lottery Details, co-owners can leave the lottery but cannot edit it.
 */
@RunWith(AndroidJUnit4::class)
class SharedLotteryScreenTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Turns a YYYY-MM-DD day into the Timestamp for the start of that day.
     *
     * @param text The day, YYYY-MM-DD
     * @return The Timestamp for the start of that day
     */
    private fun start(text: String) = Timestamp(parseLotteryDate(text)!!)

    /**
     * Turns an inclusive YYYY-MM-DD end day into the Timestamp it closes at.
     *
     * @param text The last open day, YYYY-MM-DD
     * @return The Timestamp for the start of the following day
     */
    private fun end(text: String) = Timestamp(parseLotteryEndDate(text)!!)

    private val myCampsites = listOf(
        Campsite(id = "b1", name = "Willow Bend B04", locationName = "Cochrane"),
        Campsite(id = "b2", name = "Elk Ridge C07", locationName = "Canmore")
    )

    private val campsiteNames = mapOf(
        "a1" to "Pine Creek A12",
        "b1" to "Willow Bend B04",
        "b2" to "Elk Ridge C07"
    )

    private val sharedLottery = Lottery(
        id = "l1",
        ownerId = "owner_a",
        title = "October Foothills",
        campsiteIds = listOf("a1", "b1"),
        coOwnerIds = listOf("owner_b"),
        sharedWithOwners = true,
        registrationOpensAt = start("2026-10-01"),
        registrationClosesAt = end("2026-10-14"),
        bookingOpensAt = start("2026-10-18"),
        bookingClosesAt = end("2026-10-31"),
        stayStartDate = "2026-10-18",
        stayEndDate = "2026-11-01",
        winnerCount = 8,
        status = "open"
    )

    private val validFields = LotteryFormFields(
        title = "October Foothills",
        campsiteIds = setOf("b1"),
        registrationStart = "2026-10-01",
        registrationEnd = "2026-10-14",
        bookingStart = "2026-10-18",
        bookingEnd = "2026-10-31",
        stayStart = "2026-10-18",
        stayEnd = "2026-11-01",
        winnerCount = "8"
    )

    private var latestFields = LotteryFormFields()
    private var joinedLottery: Lottery? = null
    private var confirmedIds: Set<String>? = null
    private var dismissed = false
    private var editClicked = false
    private var leaveClicked = false

    /**
     * Shows the lottery form with real state so ticking the share box updates it.
     *
     * @param startFields The values the form starts with
     */
    private fun showForm(startFields: LotteryFormFields = LotteryFormFields()) {
        latestFields = startFields

        composeTestRule.setContent {
            var fields by remember {
                mutableStateOf(startFields)
            }

            LotteryForm(
                heading = "Create Lottery",
                fields = fields,
                campsites = myCampsites,
                submitLabel = "Publish",
                errorMessage = null,
                isSubmitting = false,
                onFieldsChange = {
                    fields = it
                    latestFields = it
                },
                onSubmit = {},
                onBackClick = {}
            )
        }
    }

    /** Shows My Lotteries as owner_b, with one of the owner's lotteries and one to join. */
    private fun showMyLotteries() {
        composeTestRule.setContent {
            OwnerMyLotteriesContent(
                lotteries = listOf(sharedLottery),
                campsiteNames = campsiteNames,
                now = parseLotteryDate("2026-10-05")!!,
                isLoading = false,
                errorMessage = null,
                onBackClick = {},
                onCreateLotteryClick = {},
                onLotteryClick = {},
                currentUserId = "owner_b",
                sharedLotteries = listOf(
                    sharedLottery.copy(
                        id = "l2",
                        ownerId = "owner_c",
                        title = "Autumn Campout",
                        campsiteIds = listOf("a1"),
                        coOwnerIds = emptyList()
                    )
                ),
                onJoinSharedLotteryClick = { joinedLottery = it }
            )
        }
    }

    /** Shows the join dialog with the owner's campsites. */
    private fun showJoinDialog() {
        composeTestRule.setContent {
            JoinSharedLotteryDialog(
                lottery = sharedLottery,
                campsites = myCampsites,
                isSubmitting = false,
                errorMessage = null,
                onConfirm = { confirmedIds = it },
                onDismiss = { dismissed = true }
            )
        }
    }

    /**
     * Shows Lottery Details for the given viewer.
     *
     * @param currentUserId The ID of the owner viewing the lottery
     */
    private fun showDetails(currentUserId: String) {
        composeTestRule.setContent {
            LotteryDetailsContent(
                lottery = sharedLottery,
                campsiteNames = campsiteNames,
                now = parseLotteryDate("2026-10-05")!!,
                isLoading = false,
                errorMessage = null,
                onBackClick = {},
                onEditLotteryClick = { editClicked = true },
                currentUserId = currentUserId,
                onLeaveSharedLotteryClick = { leaveClicked = true }
            )
        }
    }

    /** The share box starts unticked and ticking it shares the lottery. */
    @Test
    fun lotteryFormCanShareWithOtherOwners() {
        showForm()

        composeTestRule.onNodeWithText("Let other owners add their campsites")
            .performScrollTo()
            .assertIsOff()
            .performClick()
            .assertIsOn()

        assertTrue(latestFields.sharedWithOwners)
    }

    /** The share setting is sent to the database and comes back when the lottery is edited. */
    @Test
    fun sharedSettingConvertsToLotteryAndBack() {
        val fields = validFields.copy(sharedWithOwners = true)
        val lottery = fields.toLottery(id = "l1")

        assertTrue(lottery.sharedWithOwners)
        assertEquals(fields, lottery.toFormFields())
        assertFalse(validFields.toLottery().sharedWithOwners)
    }

    /** A lottery the owner co-hosts shows that they added campsites. */
    @Test
    fun myLotteriesLabelsSharedLottery() {
        showMyLotteries()
        composeTestRule.onNodeWithText("Shared lottery · you added campsites").assertExists()
    }

    /** Other owners' shared lotteries are listed, and Add My Campsites passes the lottery. */
    @Test
    fun myLotteriesListsSharedLotteriesToJoin() {
        showMyLotteries()

        composeTestRule.onNodeWithText("Shared lotteries from other owners").assertExists()
        composeTestRule.onNodeWithText("Autumn Campout").assertExists()
        composeTestRule.onNodeWithText("Add My Campsites").performScrollTo().performClick()

        assertEquals("l2", joinedLottery?.id)
    }

    /** The dialog shows the lottery's periods and the owner's campsites. */
    @Test
    fun joinDialogShowsLotteryAndCampsites() {
        showJoinDialog()

        composeTestRule.onNodeWithText("Add Campsites to October Foothills").assertIsDisplayed()
        composeTestRule.onNodeWithText("Registration: Oct 1–14, 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Stay: Oct 18 – Nov 1, 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Willow Bend B04 · Cochrane").assertIsDisplayed()
        composeTestRule.onNodeWithText("Elk Ridge C07 · Canmore").assertIsDisplayed()
    }

    /** Add Campsites stays disabled until a campsite is ticked, then sends only the ticked ones. */
    @Test
    fun joinDialogAddsOnlyTickedCampsites() {
        showJoinDialog()

        composeTestRule.onNodeWithText("Add Campsites").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Elk Ridge C07 · Canmore").performClick()
        composeTestRule.onNodeWithText("Add Campsites").assertIsEnabled().performClick()

        assertEquals(setOf("b2"), confirmedIds)
    }

    /** Cancel closes the dialog without adding anything. */
    @Test
    fun joinDialogCancelDoesNotAdd() {
        showJoinDialog()

        composeTestRule.onNodeWithText("Cancel").performClick()

        assertTrue(dismissed)
        assertEquals(null, confirmedIds)
    }

    /** An owner with nothing left to add is told so. */
    @Test
    fun joinDialogWithNoCampsites() {
        composeTestRule.setContent {
            JoinSharedLotteryDialog(
                lottery = sharedLottery,
                campsites = emptyList(),
                isSubmitting = false,
                errorMessage = "You can only add your own campsites.",
                onConfirm = {},
                onDismiss = {}
            )
        }

        composeTestRule.onNodeWithText("You have no campsites that can be added to this lottery.")
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("You can only add your own campsites.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Add Campsites").assertIsNotEnabled()
    }

    /** The creator can edit the shared lottery and sees how many owners joined. */
    @Test
    fun creatorCanEditSharedLottery() {
        showDetails(currentUserId = "owner_a")

        composeTestRule.onNodeWithText("Pine Creek A12 · Willow Bend B04").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Shared with 1 other owner").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Leave Shared Lottery").assertDoesNotExist()
        composeTestRule.onNodeWithText("Edit Lottery").performScrollTo().performClick()

        assertTrue(editClicked)
    }

    /** A co-owner cannot edit the lottery, but can leave it after confirming. */
    @Test
    fun coOwnerCanLeaveButNotEdit() {
        showDetails(currentUserId = "owner_b")

        composeTestRule.onNodeWithText("Edit Lottery").assertDoesNotExist()
        composeTestRule.onNodeWithText("Leave Shared Lottery").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Your campsites will be removed from this lottery.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Leave").performClick()

        assertTrue(leaveClicked)
    }

    /** Cancelling the leave confirmation keeps the co-owner in the lottery. */
    @Test
    fun coOwnerLeaveCanBeCancelled() {
        showDetails(currentUserId = "owner_b")

        composeTestRule.onNodeWithText("Leave Shared Lottery").performScrollTo().performClick()
        composeTestRule.onNodeWithText("Cancel").performClick()

        assertFalse(leaveClicked)
        composeTestRule.onNodeWithText("Your campsites will be removed from this lottery.").assertDoesNotExist()
    }
}
