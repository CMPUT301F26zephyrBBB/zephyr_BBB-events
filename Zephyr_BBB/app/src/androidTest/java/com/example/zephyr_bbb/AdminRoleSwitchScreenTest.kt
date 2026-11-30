package com.example.zephyr_bbb

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.zephyr_bbb.admin.AdminRoleSwitchScreen
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// ui tests for the admin role switch screen (US 03.11.01)
@RunWith(AndroidJUnit4::class)
class AdminRoleSwitchScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // tracks which view the screen asked to open
    private var opened: String? = null

    // show the role switch screen before each test
    @Before
    fun setUp() {
        opened = null

        composeTestRule.setContent {
            AdminRoleSwitchScreen(
                onBackClick = { opened = "back" },
                onAdminSelected = { opened = "admin" },
                onOwnerSelected = { opened = "owner" },
                onEntrantSelected = { opened = "entrant" }
            )
        }
    }

    // all three roles should be listed
    @Test
    fun roleSwitchShowsAllRoles() {
        composeTestRule.onNodeWithText("Switch Role").assertIsDisplayed()
        composeTestRule.onNodeWithText("Admin").assertIsDisplayed()
        composeTestRule.onNodeWithText("Campsite Owner").assertIsDisplayed()
        composeTestRule.onNodeWithText("Campsite Entrant").assertIsDisplayed()
        composeTestRule.onNodeWithText("Switch").assertIsDisplayed()
    }

    // switching without picking stays in the admin view
    @Test
    fun switchDefaultsToAdmin() {
        composeTestRule.onNodeWithText("Switch").performClick()
        assertEquals("admin", opened)
    }

    // picking campsite owner opens the owner view
    @Test
    fun switchToOwnerOpensOwnerView() {
        composeTestRule.onNodeWithText("Campsite Owner").performClick()
        composeTestRule.onNodeWithText("Switch").performClick()
        assertEquals("owner", opened)
    }

    // picking campsite entrant opens the entrant view
    @Test
    fun switchToEntrantOpensEntrantView() {
        composeTestRule.onNodeWithText("Campsite Entrant").performClick()
        composeTestRule.onNodeWithText("Switch").performClick()
        assertEquals("entrant", opened)
    }

    // back button leaves the screen
    @Test
    fun backButtonLeavesRoleSwitch() {
        composeTestRule.onNodeWithText("Back").performClick()
        assertEquals("back", opened)
    }
}
