package com.example.zephyr_bbb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.LotteryEntry
import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.owner.LotteryDetailsContent
import com.example.zephyr_bbb.owner.WaitlistEntrantsSection
import com.example.zephyr_bbb.owner.parseLotteryDate
import com.google.firebase.Timestamp
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Tests for OwnerWaitlistSection.kt, the list of entrants on a lottery's waitlist. They run on the
 * emulator with fake entrants, so they do not use Firebase.
 * Each entrant shows their name, status and join date.
 * Loading, empty and error states are shown.
 * The list appears on the Lottery Details screen.
 */
@RunWith(AndroidJUnit4::class)
class OwnerWaitlistSectionTest {
    @get:Rule
    val composeTestRule = createComposeRule()

    /**
     * Turns a YYYY-MM-DD day into the Timestamp for the start of that day.
     *
     * @param text The day, YYYY-MM-DD
     * @return The Timestamp for the start of that day
     */
    private fun start(text: String) = Timestamp(parseLotteryDate(text)!!)

    private val entrants = listOf(
        WaitlistEntrant(
            entry = LotteryEntry(entrantId = "u1", status = "waiting", joinedAt = start("2026-10-02")),
            user = User(id = "u1", name = "Faizaan Ruda")
        ),
        WaitlistEntrant(
            entry = LotteryEntry(entrantId = "u2", status = "selected", joinedAt = start("2026-10-03")),
            user = User(id = "u2", name = "Manroj Gill")
        ),
        WaitlistEntrant(
            entry = LotteryEntry(entrantId = "u3", status = "waiting", joinedAt = start("2026-10-04")),
            user = null
        )
    )

    /**
     * Shows the waitlist section with the given state.
     *
     * @param list The entrants to show
     * @param isLoading True to show the loading state
     * @param errorMessage An error to show, or null
     */
    private fun showSection(
        list: List<WaitlistEntrant> = entrants,
        isLoading: Boolean = false,
        errorMessage: String? = null
    ) {
        composeTestRule.setContent {
            WaitlistEntrantsSection(
                entrants = list,
                isLoading = isLoading,
                errorMessage = errorMessage
            )
        }
    }

    /** Every entrant is listed with their name, status and join date. */
    @Test
    fun waitlistShowsEachEntrant() {
        showSection()

        composeTestRule.onNodeWithText("Waitlist entrants").assertIsDisplayed()
        composeTestRule.onNodeWithText("Faizaan Ruda").assertIsDisplayed()
        composeTestRule.onNodeWithText("Waiting · Joined Oct 2, 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Manroj Gill").assertIsDisplayed()
        composeTestRule.onNodeWithText("Selected · Joined Oct 3, 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("Deleted profile").assertIsDisplayed()
        composeTestRule.onNodeWithText("Waiting · Joined Oct 4, 2026").assertIsDisplayed()
    }

    /** An empty waitlist says that no one has joined. */
    @Test
    fun emptyWaitlistSaysNoOneJoined() {
        showSection(list = emptyList())
        composeTestRule.onNodeWithText("No one has joined the waitlist yet.").assertIsDisplayed()
    }

    /** While loading, a loading message is shown instead of entrants. */
    @Test
    fun waitlistShowsLoading() {
        showSection(isLoading = true)

        composeTestRule.onNodeWithText("Loading entrants...").assertIsDisplayed()
        composeTestRule.onNodeWithText("Faizaan Ruda").assertDoesNotExist()
    }

    /** An error from loading is shown. */
    @Test
    fun waitlistShowsError() {
        showSection(list = emptyList(), errorMessage = "Only the lottery's owners can view its waitlist.")
        composeTestRule.onNodeWithText("Only the lottery's owners can view its waitlist.").assertIsDisplayed()
    }

    /** The entrants are listed on the Lottery Details screen. */
    @Test
    fun lotteryDetailsShowsWaitlistEntrants() {
        composeTestRule.setContent {
            LotteryDetailsContent(
                lottery = Lottery(
                    id = "l1",
                    title = "October Foothills",
                    entryCount = 3,
                    status = "open"
                ),
                campsiteNames = emptyMap(),
                now = parseLotteryDate("2026-10-05")!!,
                isLoading = false,
                errorMessage = null,
                onBackClick = {},
                onEditLotteryClick = {},
                entrants = entrants
            )
        }

        composeTestRule.onNodeWithText("Waitlist entrants").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Manroj Gill").performScrollTo().assertIsDisplayed()
    }
}
