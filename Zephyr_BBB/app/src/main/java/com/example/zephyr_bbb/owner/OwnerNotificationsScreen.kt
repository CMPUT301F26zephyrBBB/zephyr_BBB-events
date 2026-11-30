package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.repository.LotteryRepository
import com.example.zephyr_bbb.database.repository.NotificationRepository
import com.example.zephyr_bbb.database.repository.UserRepository

/**
 * Composable function that creates the screen seen by the owner when they click Notifications
 * on the owner dashboard.
 * Loads every notification sent under the owner's ID, including announcements they sent to
 * waitlists and automatic lottery and reservation notices, and the titles of their lotteries.
 * Records from the same send are grouped so each notification appears once.
 *
 * @param onBackClick is invoked when the user clicks the back button
 */
@Composable
fun OwnerNotificationsScreen(
    onBackClick: () -> Unit,
) {
    val userRepository = remember {
        UserRepository()
    }
    val lotteryRepository = remember {
        LotteryRepository()
    }
    val notificationRepository = remember {
        NotificationRepository()
    }
    var notifications by remember {
        mutableStateOf<List<SentNotificationGroup>>(emptyList())
    }
    var lotteryTitles by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    var isLoading by remember {
        mutableStateOf(true)
    }
    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    LaunchedEffect(Unit) {
        try {
            userRepository.getOrCreateCurrentUser(
                onSuccess = {
                    lotteryRepository.getMyLotteries(
                        onSuccess = { list ->
                            lotteryTitles = list.associate { it.id to it.title }
                        },
                        onFailure = { error ->
                            errorMessage = error.message
                        }
                    )

                    notificationRepository.getSentNotifications(
                        onSuccess = { list ->
                            notifications = groupSentNotifications(list)
                            isLoading = false
                        },
                        onFailure = { error ->
                            errorMessage = error.message
                            isLoading = false
                        }
                    )
                },
                onFailure = { error ->
                    errorMessage = error.message
                    isLoading = false
                }
            )
        } catch (e: Exception) {
            errorMessage = e.message
            isLoading = false
        }
    }

    OwnerNotificationsContent(
        notifications = notifications,
        lotteryTitles = lotteryTitles,
        isLoading = isLoading,
        errorMessage = errorMessage,
        onBackClick = onBackClick
    )
}

/**
 * Composable function that shows the list of notifications an owner has sent, newest first.
 * Each notification shows its type, title, message, lottery, number of recipients and send time.
 *
 * @param notifications The sent notifications, already grouped by send
 * @param lotteryTitles Lottery titles keyed by lottery ID
 * @param isLoading True while the notifications are being loaded
 * @param errorMessage An error to show, or null
 * @param onBackClick is invoked when the user clicks the back button
 */
@Composable
fun OwnerNotificationsContent(
    notifications: List<SentNotificationGroup>,
    lotteryTitles: Map<String, String>,
    isLoading: Boolean,
    errorMessage: String?,
    onBackClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        // Back button and text at the top of the screen
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onBackClick
            ) {
                Text("<")
            }

            Text("Sent Notifications")
        }

        val countText = if (notifications.size == 1) {
            "1 notification sent"
        } else {
            "${notifications.size} notifications sent"
        }

        if (!isLoading) {
            Text(countText)
        }

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (isLoading) {
            Text("Loading notifications...")
        } else if (notifications.isEmpty()) {
            Text("You have not sent any notifications yet.")
        }

        // Shows every sent notification in a scrollable list
        LazyColumn(
            modifier = Modifier.weight(1f)
        ) {
            items(notifications) { notification ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(notificationTypeLabel(notification.type))
                    Text(notification.title)
                    Text(notification.body)

                    sentNotificationLotteryText(notification.lotteryId, lotteryTitles)?.let {
                        Text(it)
                    }

                    Text(
                        "${recipientCountText(notification.recipientCount)} · ${
                            formatSentAt(notification.sentAt)
                        }"
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}
