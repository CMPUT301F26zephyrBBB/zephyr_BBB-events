package com.example.zephyr_bbb.entrant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.CameraPosition
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.rememberCameraPositionState
import com.google.maps.android.compose.rememberUpdatedMarkerState

// Entrant campsite details screen (01.01.05) with the open lotteries of the campsite and the
// buttons to join each one and leave its waiting list (01.01.06, 01.02.01, 01.02.02).
// Shows the campsite's photo at the top when the owner has uploaded one
// Outstanding issues: a campsite with no open lottery has no waiting list to join, because the
// database only has waiting lists that belong to a lottery.
// This meets the user story criteria without implementing the waitlist to get into a full lottery
// we illustrated in our mockups

/**
 * Composable function that creates the details screen for one campsite
 * It loads the campsite when it is opened and passes what was loaded to [CampsiteDetailsContent].
 *
 * @param campsiteId the ID of the campsite to show
 * @param viewModel holds the campsite, its open lotteries, and the entrant's entry in each
 * @param onBackClick is invoked when the user clicks the back button
 */
@Composable
fun CampsiteDetailsScreen(
    campsiteId: String,
    viewModel: CampsiteDetailsViewModel,
    onBackClick: () -> Unit
) {
    LaunchedEffect(campsiteId) {
        viewModel.load(campsiteId)
    }

    CampsiteDetailsContent(
        campsite = viewModel.campsite,
        imageUrl = viewModel.imageUrl,
        lotteries = viewModel.lotteries,
        joinActionFor = { viewModel.joinActionFor(it) },
        isLoading = viewModel.isLoading,
        isWorking = viewModel.isWorking,
        notFound = viewModel.notFound,
        loadError = viewModel.loadError,
        actionError = viewModel.actionError,
        onBackClick = onBackClick,
        onRetryClick = { viewModel.load(campsiteId) },
        onJoinConfirmed = { viewModel.joinLottery(it) },
        onLeaveConfirmed = { viewModel.leaveLottery(it) }
    )
}

/**
 * Composable function that displays the details of a campsite and its open lotteries
 *
 * @param campsite the campsite to show, or null while it is loading or if it was not found
 * @param imageUrl download URL of the campsite's photo, or null to show no photo
 * @param lotteries the open lotteries of the campsite, empty if it has none
 * @param joinActionFor gives the button to show for each lottery
 * @param isLoading true while the campsite is loading
 * @param isWorking true while a join or leave request is running, which disables the buttons
 * @param notFound true when no campsite exists with the requested ID
 * @param loadError message to show if the campsite could not be loaded
 * @param actionError message to show if joining or leaving failed
 * @param onBackClick is invoked when the user clicks the back button
 * @param onRetryClick is invoked when the user clicks retry after a load error
 * @param onJoinConfirmed is invoked with the lottery ID when the user confirms joining a lottery
 * @param onLeaveConfirmed is invoked with the lottery ID when the user confirms leaving a waiting list
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CampsiteDetailsContent(
    campsite: Campsite?,
    imageUrl: String?,
    lotteries: List<Lottery>,
    joinActionFor: (Lottery) -> JoinAction,
    isLoading: Boolean,
    isWorking: Boolean,
    notFound: Boolean,
    loadError: String?,
    actionError: String?,
    onBackClick: () -> Unit,
    onRetryClick: () -> Unit,
    onJoinConfirmed: (String) -> Unit,
    onLeaveConfirmed: (String) -> Unit
) {
    // The lottery the user is being asked to confirm joining or leaving, if any
    var joinTarget by remember { mutableStateOf<Lottery?>(null) }
    var leaveTarget by remember { mutableStateOf<Lottery?>(null) }
    joinTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { joinTarget = null },
            title = { Text("Join lottery?") },
            text = {
                Text(
                    "You will be added to the waiting list for ${lotteryName(target)} at " +
                        "${campsite?.name ?: "this campsite"}. Winners are drawn after registration closes. " +
                        registrationText(
                            target.registrationOpensAt?.toDate()?.time,
                            target.registrationClosesAt?.toDate()?.time
                        )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        joinTarget = null
                        onJoinConfirmed(target.id)
                    }
                ) {
                    Text("Join")
                }
            },
            dismissButton = {
                TextButton(onClick = { joinTarget = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    leaveTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { leaveTarget = null },
            title = { Text("Leave waiting list?") },
            text = {
                Text(
                    "You will leave the waiting list for ${lotteryName(target)}. " +
                        "You can join again while registration is open."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        leaveTarget = null
                        onLeaveConfirmed(target.id)
                    }
                ) {
                    Text("Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { leaveTarget = null }) {
                    Text("Stay")
                }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(onClick = onBackClick) {
                Text("Back")
            }
            Text(
                text = "Campsite Details",
                style = MaterialTheme.typography.headlineSmall
            )
        }

        when {
            isLoading -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Text("Loading campsite...")
                }
            }

            loadError != null -> {
                Text(text = loadError, color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = onRetryClick) {
                    Text("Retry")
                }
            }

            notFound || campsite == null -> {
                Text("This campsite could not be found.")
            }

            else -> {
                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = "Photo of ${campsite.name}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                }
                Text(text = campsite.name, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = campsite.locationName,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                campsite.coordinates?.let { coordinates ->
                    val campsitePosition = LatLng(
                        coordinates.latitude,
                        coordinates.longitude
                    )
                    val cameraPositionState = rememberCameraPositionState {
                        position = CameraPosition.fromLatLngZoom(
                            campsitePosition, 12f
                        )
                    }
                    GoogleMap(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(250.dp),
                        cameraPositionState = cameraPositionState
                    ) {
                        Marker(
                            state = rememberUpdatedMarkerState(
                                position = campsitePosition
                            ),
                            title = campsite.name,
                            snippet = campsite.locationName
                        )
                    }
                }
                Text(
                    text = "Max ${campsite.maxOccupancy} guests · ${campsite.ratingSummary()}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Text(
                    text = priceText(campsite.pricePerNightCents, campsite.currency),
                    style = MaterialTheme.typography.titleMedium
                )

                if (campsite.description.isNotBlank()) {
                    Text(campsite.description)
                }

                if (campsite.tags.isNotEmpty()) {
                    Text("Amenities", style = MaterialTheme.typography.titleSmall)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        campsite.tags.forEach { tag ->
                            SuggestionChip(onClick = {}, label = { Text(tag) })
                        }
                    }
                }

                if (campsite.rules.isNotBlank()) {
                    Text("Rules", style = MaterialTheme.typography.titleSmall)
                    Text(campsite.rules)
                }

                if (campsite.cancellationPolicy.isNotBlank()) {
                    Text("Cancellation policy", style = MaterialTheme.typography.titleSmall)
                    Text(campsite.cancellationPolicy)
                }

                if (lotteries.isEmpty()) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text("Lottery", style = MaterialTheme.typography.titleMedium)
                            Text("No active lottery for this campsite right now.")
                        }
                    }
                } else {
                    Text(
                        text = if (lotteries.size == 1) "Open lottery" else "Open lotteries",
                        style = MaterialTheme.typography.titleMedium
                    )
                    lotteries.forEach { lottery ->
                        LotteryCard(
                            lottery = lottery,
                            joinAction = joinActionFor(lottery),
                            isWorking = isWorking,
                            onJoinClick = { joinTarget = lottery },
                            onLeaveClick = { leaveTarget = lottery }
                        )
                    }
                    actionError?.let {
                        Text(text = it, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

// What a lottery is called in dialogs and cards, since the owner may leave the title blank
private fun lotteryName(lottery: Lottery): String =
    lottery.title.ifBlank { "this lottery" }

// The card for one open lottery of the campsite and the button to join or leave it
@Composable
private fun LotteryCard(
    lottery: Lottery,
    joinAction: JoinAction,
    isWorking: Boolean,
    onJoinClick: () -> Unit,
    onLeaveClick: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = lottery.title.ifBlank { "Lottery" },
                style = MaterialTheme.typography.titleSmall
            )
            Text(
                registrationText(
                    lottery.registrationOpensAt?.toDate()?.time,
                    lottery.registrationClosesAt?.toDate()?.time
                )
            )
            val stay = stayText(lottery.stayStartDate, lottery.stayEndDate)
            if (stay.isNotEmpty()) {
                Text(stay)
            }
            Text(winnersText(lottery.winnerCount))
            Text(entrantsText(lottery.entryCount))

            when (joinAction) {
                JoinAction.JOIN -> {
                    Button(
                        onClick = onJoinClick,
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Join Lottery")
                    }
                }

                JoinAction.LEAVE -> {
                    Text(
                        text = "You are on the waiting list.",
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = onLeaveClick,
                        enabled = !isWorking,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Leave Waiting List")
                    }
                }

                JoinAction.FULL -> {
                    Button(
                        onClick = {},
                        enabled = false,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Waiting list full")
                    }
                }

                JoinAction.NONE -> {
                    Text("You already have a result in this lottery.")
                }
            }
        }
    }
}
