package com.example.zephyr_bbb.admin

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

// admin screen for switching between the admin, owner and entrant views
// outstanding: none

/**
 * Lets an admin use the app as a campsite owner or entrant with their
 * admin profile (US 03.11.01). Picking a role and pressing Switch opens
 * that role's screens. The admin keeps all of their roles; nothing is
 * changed in the database.
 *
 * @param onBackClick called when the admin presses back
 * @param onAdminSelected called when the admin switches to the admin view
 * @param onOwnerSelected called when the admin switches to the owner view
 * @param onEntrantSelected called when the admin switches to the entrant view
 */
@Composable
fun AdminRoleSwitchScreen(
    onBackClick: () -> Unit,
    onAdminSelected: () -> Unit,
    onOwnerSelected: () -> Unit,
    onEntrantSelected: () -> Unit
) {

    // which role is picked, starts on admin
    var selectedRole by remember {
        mutableStateOf("admin")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Button(
            onClick = onBackClick
        ) {
            Text("Back")
        }

        Text("Switch Role")
        Text("Signed in as Admin")

        RoleOption(
            title = "Admin",
            description = "Manage profiles, campsites, images, messages and notifications",
            selected = selectedRole == "admin",
            onClick = { selectedRole = "admin" }
        )

        RoleOption(
            title = "Campsite Owner",
            description = "Manage your campsites, lotteries and reservations",
            selected = selectedRole == "owner",
            onClick = { selectedRole = "owner" }
        )

        RoleOption(
            title = "Campsite Entrant",
            description = "Browse campsites, enter lotteries and view your reservations",
            selected = selectedRole == "entrant",
            onClick = { selectedRole = "entrant" }
        )

        // open the screens for the picked role
        Button(
            onClick = {
                when (selectedRole) {
                    "owner" -> onOwnerSelected()
                    "entrant" -> onEntrantSelected()
                    else -> onAdminSelected()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Switch")
        }
    }
}

/**
 * One selectable role card with a radio button.
 *
 * @param title the role's name
 * @param description what the role can do
 * @param selected true when this role is picked
 * @param onClick called when the card or radio button is tapped
 */
@Composable
private fun RoleOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {

        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(title)
                Text(description)
            }

            RadioButton(
                selected = selected,
                onClick = onClick
            )
        }
    }
}
