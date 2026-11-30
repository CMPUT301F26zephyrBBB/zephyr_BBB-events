package com.example.zephyr_bbb.entrant



import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Reservation
import com.example.zephyr_bbb.database.repository.CampsiteRepository
import com.example.zephyr_bbb.database.repository.RatingRepository
import com.example.zephyr_bbb.database.repository.ReservationRepository
import com.example.zephyr_bbb.database.repository.ReviewRepository

/**
 * Shows a booked reservation's details, with a button to message the campsite owner.
 * Before the stay, the entrant can cancel it.
 * After the stay is over, the entrant can rate the campsite and post a review.
 * US 01.05.01, US 01.07.01, US 01.07.02, US 01.13.01, US 01.13.02, US 01.14.01.
 *
 * @param reservationId the reservation to show
 * @param onDoneClick is invoked when the user clicks Done
 * @param onMessageOwnerClick is invoked with the reservation's id when the user
 * clicks Message owner
 */
@Composable
fun ReservationConfirmationScreen(
    reservationId: String,
    onDoneClick: () -> Unit,
    onMessageOwnerClick: (reservationId: String) -> Unit = {}
) {
    DeviceIdentityGate {
        val reservationRepository = remember { ReservationRepository() }
        val campsiteRepository = remember { CampsiteRepository() }
        var reservation by remember { mutableStateOf<Reservation?>(null) }
        var campsite by remember { mutableStateOf<Campsite?>(null) }
        var isLoading by remember { mutableStateOf(true) }
        var errorMessage by remember { mutableStateOf<String?>(null) }

        // Cancelling (US 01.07.01)
        var showCancelDialog by remember { mutableStateOf(false) }
        var isCancelling by remember { mutableStateOf(false) }

        // Rating and review (US 01.13.01, US 01.13.02)
        val ratingRepository = remember { RatingRepository() }
        val reviewRepository = remember { ReviewRepository() }
        var selectedScore by remember { mutableStateOf(0) }   // 0 = no stars picked yet
        var reviewText by remember { mutableStateOf("") }
        var isSavingFeedback by remember { mutableStateOf(false) }
        var feedbackMessage by remember { mutableStateOf<String?>(null) }

        // Saves the review if one was written, then shows a thank-you message
        fun saveReview(campsiteId: String) {
            if (reviewText.isBlank()) {
                isSavingFeedback = false
                feedbackMessage = "Thanks for your rating!"
                return
            }
            reviewRepository.postReview(
                campsiteId,
                reviewText.trim(),
                onSuccess = {
                    isSavingFeedback = false
                    feedbackMessage = "Thanks for your feedback!"
                },
                onFailure = { isSavingFeedback = false; errorMessage = it.message }
            )
        }

        // Saves the star rating (if one was picked), then the review
        fun saveFeedback(campsiteId: String) {
            isSavingFeedback = true
            feedbackMessage = null
            errorMessage = null
            if (selectedScore > 0) {
                ratingRepository.rateCampsite(
                    campsiteId,
                    selectedScore.toLong(),
                    onSuccess = { saveReview(campsiteId) },
                    onFailure = { isSavingFeedback = false; errorMessage = it.message }
                )
            } else {
                saveReview(campsiteId)
            }
        }

        LaunchedEffect(reservationId) {
            reservationRepository.getReservation(
                reservationId,
                onSuccess = { loaded ->
                    reservation = loaded
                    isLoading = false
                    loaded?.let {
                        campsiteRepository.getCampsite(
                            it.campsiteId,
                            onSuccess = { site -> campsite = site },
                            onFailure = { e -> errorMessage = e.message }
                        )
                        // Show the entrant's earlier rating and review, if they left one
                        ratingRepository.getMyRating(
                            it.campsiteId,
                            onSuccess = { rating -> selectedScore = rating?.score?.toInt() ?: 0 },
                            onFailure = { e -> errorMessage = e.message }
                        )
                        reviewRepository.getMyReview(
                            it.campsiteId,
                            onSuccess = { review -> reviewText = review?.text ?: "" },
                            onFailure = { e -> errorMessage = e.message }
                        )
                    }
                },
                onFailure = { errorMessage = it.message; isLoading = false }
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val r = reservation
            when {
                isLoading -> Text("Loading…")
                r == null -> Text("Reservation not found.")
                else -> {
                    Text(
                        if (r.status == "confirmed") "Reservation confirmed" else "Reservation ${r.status}",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text("Campsite: ${campsite?.name ?: "…"}")
                    campsite?.locationName?.let { Text("Location: $it") }
                    Text("Check-in: ${r.checkInDate}")
                    Text("Check-out: ${r.checkOutDate}")
                    Text("Guests: ${r.guestCount}")
                    Text("Total: " + EntrantUtils.formatPrice(r.totalPriceCents, r.currency))
                    Text("Confirmation #: ${r.id}", style = MaterialTheme.typography.labelMedium)

                    // Rating and review, only after the stay is over
                    val today = millisToIsoDate(System.currentTimeMillis())
                    val canRate = EntrantUtils.canRate(r, today)

                    // Same rule as the Active list: confirmed and checkout still ahead
                    val isActive = EntrantUtils.isActive(r, today)

                    // Cancel an upcoming stay (US 01.07.01)
                    if (isActive) {
                        OutlinedButton(
                            onClick = { showCancelDialog = true },
                            enabled = !isCancelling,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (isCancelling) "Cancelling…" else "Cancel reservation") }
                    }

                    if (canRate) {
                        Text("Rate your stay", style = MaterialTheme.typography.titleMedium)

                        // Tap a star to pick 1 to 5
                        Row {
                            for (star in 1..5) {
                                Text(
                                    text = "\u2605",
                                    fontSize = 36.sp,
                                    color = if (star <= selectedScore) Color(0xFFFFC107) else Color.LightGray,
                                    modifier = Modifier
                                        .clickable { selectedScore = star; feedbackMessage = null }
                                        .padding(end = 4.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = reviewText,
                            onValueChange = { reviewText = it.take(2000); feedbackMessage = null },
                            label = { Text("Write a review (optional)") },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Button(
                            onClick = { saveFeedback(r.campsiteId) },
                            enabled = !isSavingFeedback && (selectedScore > 0 || reviewText.isNotBlank()),
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(if (isSavingFeedback) "Saving…" else "Submit rating and review") }

                        feedbackMessage?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
                    }
                }
            }

            errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            // Only once the reservation has loaded, since messages are tied to it
            if (r != null) {
                OutlinedButton(
                    onClick = { onMessageOwnerClick(r.id) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Message owner") }
            }

            Button(onClick = onDoneClick, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        }

        // "Are you sure?" popup for cancelling (US 01.07.01)
        if (showCancelDialog) {
            AlertDialog(
                onDismissRequest = { showCancelDialog = false },
                title = { Text("Cancel this reservation?") },
                text = { Text("Your nights will be release") },
                confirmButton = {
                    TextButton(onClick = {
                        showCancelDialog = false
                        isCancelling = true
                        errorMessage = null
                        // Marks it cancelled, frees the nights and sends the
                        // cancellation notification (US 01.07.02)
                        reservationRepository.cancelReservation(
                            reservationId,
                            onSuccess = {
                                isCancelling = false
                                // Back to the list, which reloads without it
                                onDoneClick()
                            },
                            onFailure = { isCancelling = false; errorMessage = it.message }
                        )
                    }) { Text("Cancel reservation") }
                },
                dismissButton = {
                    TextButton(onClick = { showCancelDialog = false }) { Text("Keep it") }
                }
            )
        }
    }
}

fun Row(content: () -> Unit) {}

fun Column(
    modifier: Modifier,
    verticalArrangement: Arrangement.HorizontalOrVertical,
    content: () -> Unit
) {
}
