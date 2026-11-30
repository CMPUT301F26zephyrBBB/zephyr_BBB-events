package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.database.repository.CampsiteRepository
import com.example.zephyr_bbb.database.repository.LotteryRepository
import com.example.zephyr_bbb.database.repository.NotificationRepository
import com.example.zephyr_bbb.database.repository.UserRepository
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds

/**
 * Composable function that creates the screen seen by the owner when they click View Lottery.
 * Loads the lottery and the names of its campsites, including campsites other owners added.
 * If registration has ended and winners have not been drawn yet, it draws them automatically
 * before showing the lottery. If registration ends while the screen is open, it waits for the
 * deadline and then draws.
 * Loads the waitlist's entrants and their profiles.
 * Sends notifications to the waitlist's entrants.
 * Lets a co-owner remove their campsites from a shared lottery.
 * @param lotteryId The unique id of the lottery to show
 * @param onBackClick is invoked when the user clicks the back button, or after leaving a shared lottery
 * @param onEditLotteryClick is invoked with the lottery id when the user clicks Edit Lottery
*/
@Composable
fun OwnerLotteryDetailsScreen(
    lotteryId: String,
    onBackClick: () -> Unit,
    onEditLotteryClick: (String) -> Unit) {
    val userRepository = remember {
        UserRepository()
    }
    val campsiteRepository = remember {
        CampsiteRepository()
    }
    val lotteryRepository = remember {
        LotteryRepository()
    }
    val notificationRepository = remember {
        NotificationRepository()
    }
    var lottery by remember {
        mutableStateOf<Lottery?>(null)
    }
    var campsiteNames by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    var currentUserId by remember {
        mutableStateOf("")
    }
    var now by remember {
        mutableStateOf(Date())
    }
    var isLoading by remember {
        mutableStateOf(true)
    }
    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }
    var reloadKey by remember {
        mutableIntStateOf(0)
    }
    // Waitlist state
    var entrants by remember {
        mutableStateOf<List<WaitlistEntrant>>(emptyList())
    }
    var isWaitlistLoading by remember {
        mutableStateOf(true)
    }
    var waitlistError by remember {
        mutableStateOf<String?>(null)
    }
    // Notification state
    var isSendingNotification by remember {
        mutableStateOf(false)
    }
    var notificationResult by remember {
        mutableStateOf<String?>(null)
    }
    var notificationError by remember {
        mutableStateOf<String?>(null)
    }
    var notificationResetKey by remember {
        mutableIntStateOf(0)
    }
    // Leave shared lottery state
    var isLeaving by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(lotteryId, reloadKey) {
        // Loads the entrants and their profiles
        val loadWaitlist = {
            lotteryRepository.getWaitlistEntrants(
                lotteryId = lotteryId,
                onSuccess = { list ->
                    entrants = list
                    waitlistError = null
                    isWaitlistLoading = false
                },
                onFailure = { error ->
                    waitlistError = error.message
                    isWaitlistLoading = false
                }
            )
        }

        // Loads every campsite's name, including other owners' campsites
        val loadCampsiteNames: (List<String>) -> Unit = { ids ->
            campsiteRepository.getCampsitesByIds(
                campsiteIds = ids,
                onSuccess = { list ->
                    campsiteNames = campsiteNames + list.associate { it.id to it.name }
                },
                onFailure = { error ->
                    errorMessage = error.message
                }
            )
        }

        val loadLottery = {
            lotteryRepository.getLottery(
                lotteryId = lotteryId,
                onSuccess = { loaded ->
                    lottery = loaded
                    now = Date()
                    isLoading = false

                    if (loaded == null) {
                        errorMessage = "This lottery could not be found."
                    }
                },
                onFailure = { error ->
                    errorMessage = error.message
                    isLoading = false
                }
            )
        }

        try {
            userRepository.getOrCreateCurrentUser(
                onSuccess = { user ->
                    currentUserId = user.id

                    lotteryRepository.getLottery(
                        lotteryId = lotteryId,
                        onSuccess = { loaded ->
                            // Show the lottery straight away. The automatic draw below runs
                            // alongside it and must never hold the screen up.
                            lottery = loaded
                            now = Date()
                            isLoading = false

                            if (loaded == null) {
                                errorMessage = "This lottery could not be found."
                                isWaitlistLoading = false
                                return@getLottery
                            }

                            loadCampsiteNames(loaded.campsiteIds)
                            loadWaitlist()

                            // If registration has ended, draw the winners, then
                            // reload so the result shows
                            if (
                                isLotteryDrawDue(
                                    loaded.status,
                                    loaded.registrationClosesAt?.toDate(),
                                    Date()
                                )
                            ) {
                                lotteryRepository.drawWinners(
                                    lotteryId = lotteryId,
                                    onSuccess = {
                                        loadLottery()
                                        loadWaitlist()
                                    },
                                    onFailure = { error ->
                                        errorMessage = "Automatic draw failed: ${error.message}"
                                    }
                                )
                            }
                        },
                        onFailure = { error ->
                            errorMessage = error.message
                            isLoading = false
                            isWaitlistLoading = false
                        }
                    )
                },
                onFailure = { error ->
                    errorMessage = error.message
                    isLoading = false
                    isWaitlistLoading = false
                }
            )
        } catch (e: Exception) {
            errorMessage = e.message
            isLoading = false
            isWaitlistLoading = false
        }
    }

    LaunchedEffect(lottery) {
        val current = lottery ?: return@LaunchedEffect
        val closesAt = current.registrationClosesAt?.toDate()?.time ?: return@LaunchedEffect
        val currentTime = System.currentTimeMillis()

        if (current.status == "open" && closesAt > currentTime) {
            delay((closesAt - currentTime + 1000).milliseconds)
            reloadKey += 1
        }
    }

    LotteryDetailsContent(
        lottery = lottery,
        campsiteNames = campsiteNames,
        now = now,
        isLoading = isLoading,
        errorMessage = errorMessage,
        onBackClick = onBackClick,
        onEditLotteryClick = { onEditLotteryClick(lotteryId) },
        currentUserId = currentUserId,
        entrants = entrants,
        isWaitlistLoading = isWaitlistLoading,
        waitlistError = waitlistError,
        isSendingNotification = isSendingNotification,
        notificationResult = notificationResult,
        notificationError = notificationError,
        notificationResetKey = notificationResetKey,
        onSendNotification = { title, body ->
            isSendingNotification = true
            notificationResult = null
            notificationError = null

            try {
                // Sends the announcement to the waitlist's entrants
                notificationRepository.sendWaitlistNotification(
                    lotteryId = lotteryId,
                    title = title,
                    body = body,
                    onSuccess = { count ->
                        isSendingNotification = false
                        notificationResult = notificationSentText(count)
                        notificationResetKey += 1
                    },
                    onFailure = { error ->
                        isSendingNotification = false
                        notificationError = error.message ?: "Failed to send notification"
                    }
                )
            } catch (e: Exception) {
                isSendingNotification = false
                notificationError = e.message ?: "Failed to send notification"
            }
        },
        isLeaving = isLeaving,
        onLeaveSharedLotteryClick = {
            isLeaving = true
            errorMessage = null

            try {
                // Removes this co-owner's campsites from the lottery
                lotteryRepository.leaveSharedLottery(
                    lotteryId = lotteryId,
                    onSuccess = {
                        isLeaving = false
                        onBackClick()
                    },
                    onFailure = { error ->
                        isLeaving = false
                        errorMessage = error.message ?: "Failed to leave the lottery"
                    }
                )
            } catch (e: Exception) {
                isLeaving = false
                errorMessage = e.message ?: "Failed to leave the lottery"
            }
        }
    )
}
/**
 * Composable function that shows a lottery's details: its campsites, stay dates and status.
 * The Edit Lottery button only shows while the lottery can still be changed, and not to co-owners.
 * It shows the registration period.
 * It shows the booking period.
 * It shows the waitlist size and its capacity, or "unlimited".
 * It explains that winners are drawn automatically, and shows the draw date once they have been drawn.
 * Shows how the lottery is shared, and a Leave Shared Lottery button for co-owners.
 * Lists the entrants who joined the waitlist.
 * Lets the owner send a notification to those entrants.
 *
 *  @param lottery The lottery to show, or null while it is loading
 *  @param campsiteNames Campsite names keyed by campsite ID
 *  @param now The current time, used to work out the lottery's status
 *  @param isLoading True while the lottery is being loaded
 *  @param errorMessage An error to show, or null
 *  @param onBackClick is invoked when the user clicks the back button
 *  @param onEditLotteryClick is invoked when the user clicks Edit Lottery
 *  @param currentUserId The signed-in user's ID, used to tell the creator from co-owners
 *  @param entrants The entrants on the waitlist
 *  @param isWaitlistLoading True while the entrants are being loaded
 *  @param waitlistError An error from loading the entrants, or null
 *  @param isSendingNotification True while a notification is being sent
 *  @param notificationResult A message about the last notification sent, or null
 *  @param notificationError An error from sending a notification, or null
 *  @param notificationResetKey Changing this clears the notification form
 *  @param onSendNotification is invoked with the title and message when the owner sends a notification
 *  @param isLeaving True while a co-owner is leaving the lottery
 *  @param onLeaveSharedLotteryClick is invoked when a co-owner confirms leaving the lottery
 */
@Composable
fun LotteryDetailsContent(
    lottery: Lottery?,
    campsiteNames: Map<String, String>,
    now: Date,
    isLoading: Boolean,
    errorMessage: String?,
    onBackClick: () -> Unit,
    onEditLotteryClick: () -> Unit,
    currentUserId: String = "",
    entrants: List<WaitlistEntrant> = emptyList(),
    isWaitlistLoading: Boolean = false,
    waitlistError: String? = null,
    isSendingNotification: Boolean = false,
    notificationResult: String? = null,
    notificationError: String? = null,
    notificationResetKey: Int = 0,
    onSendNotification: (String, String) -> Unit = { _, _ -> },
    isLeaving: Boolean = false,
    onLeaveSharedLotteryClick: () -> Unit = {}
) {
    var showLeaveConfirm by remember {
        mutableStateOf(false)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Back button and text at the top of the screen
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onBackClick
            ) {
                Text("<")
            }

            Text("Lottery Details")
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (lottery == null) {
            if (isLoading) {
                Text("Loading lottery...")
            }
            return@Column
        }

        val status = lotteryStatusLabel(
            lottery.status,
            lottery.registrationOpensAt?.toDate(),
            lottery.registrationClosesAt?.toDate(),
            now
        )
        val names = lottery.campsiteIds.map { campsiteNames[it] ?: "Unknown campsite" }
        val isCoOwner = isLotteryCoOwner(lottery, currentUserId)

        Text(lottery.title)
        Text("Status: $status")

        Text("Campsites")
        Text(names.joinToString(" · "))

        // How the lottery is shared with other owners
        sharedLotteryLabel(lottery, currentUserId)?.let {
            Text(it)
        }

        Text("Registration period")
        Text(
            formatClosingRange(
                lottery.registrationOpensAt?.toDate(),
                lottery.registrationClosesAt?.toDate()
            )
        )
        Text("Booking period")
        Text(
            formatClosingRange(
                lottery.bookingOpensAt?.toDate(),
                lottery.bookingClosesAt?.toDate()
            )
        )
        Text("Stay dates")
        Text(formatStayRange(lottery.stayStartDate, lottery.stayEndDate))

        Text("Winner count: ${lottery.winnerCount}")

        Text("Waitlist size: ${lottery.entryCount}")
        Text("Waitlist capacity: ${lottery.waitlistCapacity?.toString() ?: "unlimited"}")

        val drawText = when (lottery.status) {
            "drawn" -> {
                val drawnAt = lottery.drawnAt?.toDate()

                if (drawnAt != null) {
                    "Winners were drawn on ${
                        SimpleDateFormat("MMM d, yyyy", Locale.US).format(drawnAt)
                    }."
                } else {
                    "Winners have been drawn."
                }
            }
            "cancelled" -> "This lottery was cancelled."
            else -> "Winners drawn automatically when registration closes."
        }
        Text(drawText)

        // Only the lottery's creator can edit it
        if (canEditLottery(lottery.status) && !isCoOwner) {
            Button(
                onClick = onEditLotteryClick,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Edit Lottery")
            }
        }

        // A co-owner can take their campsites back out before the draw
        if (canEditLottery(lottery.status) && isCoOwner) {
            Button(
                onClick = { showLeaveConfirm = true },
                enabled = !isLeaving,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Leave Shared Lottery")
            }
        }

        HorizontalDivider()

        WaitlistEntrantsSection(
            entrants = entrants,
            isLoading = isWaitlistLoading,
            errorMessage = waitlistError
        )

        if (lottery.status != "cancelled") {
            HorizontalDivider()

            WaitlistNotificationSection(
                entrantCount = entrants.size,
                isSending = isSendingNotification,
                resultMessage = notificationResult,
                errorMessage = notificationError,
                resetKey = notificationResetKey,
                onSend = onSendNotification
            )
        }
    }

    if (showLeaveConfirm) {
        AlertDialog(
            onDismissRequest = { showLeaveConfirm = false },
            title = { Text("Leave Shared Lottery?") },
            text = { Text("Your campsites will be removed from this lottery.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveConfirm = false
                        onLeaveSharedLotteryClick()
                    }
                ) {
                    Text("Leave")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
