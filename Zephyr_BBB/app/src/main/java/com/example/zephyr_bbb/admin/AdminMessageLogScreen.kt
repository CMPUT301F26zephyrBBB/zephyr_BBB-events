package com.example.zephyr_bbb.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.OwnerMessage
import com.example.zephyr_bbb.database.model.Reservation
import com.example.zephyr_bbb.database.repository.AdminRepository
import com.example.zephyr_bbb.database.repository.ReservationRepository
import com.example.zephyr_bbb.database.repository.UserRepository
import com.google.firebase.Timestamp
import java.text.SimpleDateFormat
import java.util.Locale

// admin screen for reviewing logs of messages between campsite owners and entrants
// outstanding: none
/**
 * Lets an admin review every message sent between campsite owners and the
 * entrants who reserved their campsites (US 03.12.01).
 * Messages are grouped into one conversation per reservation with the newest first.
 * Opening a conversation shows every message in it (oldest first).
 *
 * @param onBackClick called when the admin presses back on the conversation list
 */
@Composable
fun AdminMessageLogScreen(
    onBackClick: () -> Unit
) {

    val adminRepository = remember {
        AdminRepository()
    }

    val reservationRepository = remember {
        ReservationRepository()
    }

    // state used for message data and errors
    var messages by remember {
        mutableStateOf<List<OwnerMessage>>(emptyList())
    }

    var selectedConversation by remember {
        mutableStateOf<MessageConversation?>(null)
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    // extra details used to show names, campsites and who is the owner
    var userNames by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }

    var campsiteNames by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }

    var reservations by remember {
        mutableStateOf<Map<String, Reservation>>(emptyMap())
    }

    // load the reservation for each conversation, so we know who the owner is
    fun loadReservations(reservationIds: List<String>) {
        reservationIds.forEach { reservationId ->
            reservationRepository.getReservation(
                reservationId = reservationId,
                onSuccess = { reservation ->
                    if (reservation != null) {
                        reservations = reservations + (reservationId to reservation)
                    }
                },
                onFailure = {
                    // without the reservation the log still shows sender and recipient
                }
            )
        }
    }

    // load all owner/entrant messages
    fun loadMessages() {
        isLoading = true
        errorMessage = null

        adminRepository.getMessageLogs(
            onSuccess = { result ->
                messages = result
                isLoading = false
                loadReservations(result.map { it.reservationId }.distinct())
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // load names for profiles and campsites
    fun loadNames() {
        adminRepository.getUsers(
            onSuccess = { result ->
                userNames = result.associate { user ->
                    user.id to user.name.ifEmpty { "Unnamed User" }
                }
            },
            onFailure = { error ->
                errorMessage = error.message
            }
        )

        adminRepository.getCampsites(
            onSuccess = { result ->
                campsiteNames = result.associate { campsite ->
                    campsite.id to campsite.name
                }
            },
            onFailure = { error ->
                errorMessage = error.message
            }
        )
    }

    // name to show for a user, falls back to the id
    fun nameOf(userId: String): String {
        return userNames[userId] ?: userId
    }

    // "Owner" or "Entrant" for whoever sent a message, null if unknown
    fun roleOf(message: OwnerMessage): String? {
        val reservation = reservations[message.reservationId] ?: return null

        return when (message.senderId) {
            reservation.ownerId -> "Owner"
            reservation.entrantId -> "Entrant"
            else -> null
        }
    }

    // sign in first, then load admin data
    LaunchedEffect(Unit) {
        UserRepository().getOrCreateCurrentUser(
            onSuccess = {
                loadMessages()
                loadNames()
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    val conversations = groupConversations(messages)

    // show one conversation's messages
    selectedConversation?.let { conversation ->

        val reservation = reservations[conversation.reservationId]

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            Button(
                onClick = {
                    selectedConversation = null
                }
            ) {
                Text("Back")
            }

            Text("Message Thread")

            Text(
                "Campsite: " + (
                        reservation?.campsiteId?.let { campsiteNames[it] ?: it }
                            ?: "Unknown campsite"
                        )
            )
            Text("Reservation: ${conversation.reservationId}")

            reservation?.let {
                Text("Owner: ${nameOf(it.ownerId)}")
                Text("Entrant: ${nameOf(it.entrantId)}")
            }

            Text("${conversation.messages.size} messages · Read-only")

            HorizontalDivider()

            // every message in the conversation, oldest first
            conversation.messages.forEach { message ->

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {

                        val role = roleOf(message)?.let { " · $it" } ?: ""

                        Text("${nameOf(message.senderId)}$role")
                        Text(formatMessageTime(message.createdAt))
                        Text(message.body)
                    }
                }
            }
        }

        return
    }

    // display all conversations
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {

        Button(
            onClick = onBackClick
        ) {
            Text("Back")
        }

        Text(
            text = "All Messages",
            modifier = Modifier.padding(vertical = 12.dp)
        )

        errorMessage?.let { error ->
            Text(
                text = "Error: $error",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        if (isLoading && messages.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        if (!isLoading && conversations.isEmpty() && errorMessage == null) {
            Text("No messages yet")
        } else if (conversations.isNotEmpty()) {
            Text("${conversations.size} conversations")
        }

        LazyColumn {
            items(conversations) { conversation ->

                val reservation = reservations[conversation.reservationId]
                val latest = conversation.messages.last()

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {

                    // owner -> entrant when we know the reservation,
                    // otherwise sender -> recipient of the first message
                    if (reservation != null) {
                        Text("Owner → Entrant")
                        Text("${nameOf(reservation.ownerId)} → ${nameOf(reservation.entrantId)}")
                    } else {
                        val first = conversation.messages.first()
                        Text("${nameOf(first.senderId)} → ${nameOf(first.recipientId)}")
                    }

                    Text(
                        (reservation?.campsiteId?.let { campsiteNames[it] ?: it }
                            ?: "Unknown campsite") +
                                " · Reservation ${conversation.reservationId}"
                    )

                    Text("\"${latest.body}\"")

                    Text(
                        "${conversation.messages.size} messages · " +
                                formatMessageTime(latest.createdAt)
                    )

                    Button(
                        onClick = {
                            selectedConversation = conversation
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Conversation")
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

/**
 * All the messages about one reservation.
 *
 * @property reservationId the reservation the messages are about
 * @property messages the messages, oldest first
 */
data class MessageConversation(
    val reservationId: String,
    val messages: List<OwnerMessage>
)

/**
 * Groups messages into one conversation per reservation.
 * Messages inside a conversation are oldest first, and conversations are
 * ordered by their newest message.
 * Messages without a time are treated as the oldest.
 *
 * @param messages messages in any order
 * @return the conversations, newest first
 */
fun groupConversations(messages: List<OwnerMessage>): List<MessageConversation> {
    return messages
        .groupBy { it.reservationId }
        .map { (reservationId, group) ->
            MessageConversation(
                reservationId = reservationId,
                messages = group.sortedWith(compareBy(nullsFirst()) { it.createdAt })
            )
        }
        .sortedWith(
            compareByDescending(nullsFirst()) { it.messages.last().createdAt }
        )
}

/**
 * Formats when a message was sent, for example "Oct 17, 2026 · 9:00 AM".
 *
 * @param timestamp the message's time, or null if it has none
 * @return the formatted time, or "No date" when there is no time
 */
fun formatMessageTime(timestamp: Timestamp?): String {
    if (timestamp == null) {
        return "No date"
    }

    return SimpleDateFormat("MMM d, yyyy · h:mm a", Locale.US)
        .format(timestamp.toDate())
}
