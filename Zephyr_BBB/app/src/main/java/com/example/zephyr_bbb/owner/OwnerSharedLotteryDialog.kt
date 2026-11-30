package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery

/**
 * A composable dialog that lets an owner add their campsites to another owner's shared lottery.
 * Shows the lottery's registration period and stay dates, then a checkbox for each campsite
 * that can still be added. Add Campsites is disabled until at least one campsite is ticked.
 *
 * @param lottery The shared lottery being joined
 * @param campsites The owner's campsites that are not already in the lottery
 * @param isSubmitting True while saving, which disables Add Campsites
 * @param errorMessage An error from saving, or null
 * @param onConfirm is invoked with the ticked campsite IDs when the owner clicks Add Campsites
 * @param onDismiss is invoked when the owner clicks Cancel or closes the dialog
 */
@Composable
fun JoinSharedLotteryDialog(
    lottery: Lottery,
    campsites: List<Campsite>,
    isSubmitting: Boolean,
    errorMessage: String?,
    onConfirm: (Set<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedIds by rememberSaveable(lottery.id) {
        mutableStateOf<List<String>>(emptyList())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Campsites to ${lottery.title}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "Registration: ${
                        formatClosingRange(
                            lottery.registrationOpensAt?.toDate(),
                            lottery.registrationClosesAt?.toDate()
                        )
                    }"
                )
                Text("Stay: ${formatStayRange(lottery.stayStartDate, lottery.stayEndDate)}")

                if (campsites.isEmpty()) {
                    Text("You have no campsites that can be added to this lottery.")
                }

                campsites.forEach { campsite ->
                    val checked = campsite.id in selectedIds

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { isChecked ->
                                    selectedIds = if (isChecked) {
                                        selectedIds + campsite.id
                                    } else {
                                        selectedIds - campsite.id
                                    }
                                }
                            )
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = null
                        )
                        Text(campsiteLabel(campsite))
                    }
                }

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(selectedIds.toSet()) },
                enabled = selectedIds.isNotEmpty() && !isSubmitting
            ) {
                Text("Add Campsites")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
