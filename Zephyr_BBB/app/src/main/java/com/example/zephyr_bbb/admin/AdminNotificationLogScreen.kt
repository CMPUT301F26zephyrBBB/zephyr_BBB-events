package com.example.zephyr_bbb.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.AppNotification
import com.example.zephyr_bbb.database.repository.AdminRepository
import com.example.zephyr_bbb.database.repository.UserRepository

// admin screen for reviewing notification logs
// outstanding: none

/**
 * Lets an admin review every notification sent in the app, newest first.
 * The search box filters by title, message, type, status, sender or recipient.
 *
 * @param onBackClick called when the admin presses back
 */
@Composable
fun AdminNotificationLogScreen(
    onBackClick: () -> Unit
) {

    val adminRepository = remember {
        AdminRepository()
    }

    // state used for notification data and errors
    var notifications by remember {
        mutableStateOf<List<AppNotification>>(emptyList())
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    // text typed in the search box
    var searchText by remember {
        mutableStateOf("")
    }

    // user id to name, so the log shows who sent and received each notification
    var userNames by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }

    // load all notification logs
    fun loadNotifications() {
        isLoading = true
        errorMessage = null

        adminRepository.getNotificationLogs(
            onSuccess = { result ->
                notifications = result
                isLoading = false
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // load names for all active profiles
    fun loadUserNames() {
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
    }

    // name to show for a user id, falls back to the id
    fun nameOf(userId: String): String {
        return userNames[userId] ?: userId
    }

    // sign in first, then load admin data
    LaunchedEffect(Unit) {
        UserRepository().getOrCreateCurrentUser(
            onSuccess = {
                loadNotifications()
                loadUserNames()
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // notifications that match the search box
    val shownNotifications = notifications.filter { notification ->
        matchesSearch(
            searchText,
            notification.title,
            notification.body,
            notification.type,
            notification.deliveryStatus,
            nameOf(notification.senderId),
            nameOf(notification.recipientId)
        )
    }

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
            text = "All Notifications",
            modifier = Modifier.padding(vertical = 12.dp)
        )

        OutlinedTextField(
            value = searchText,
            onValueChange = { searchText = it },
            label = {
                Text("Search notifications")
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        errorMessage?.let { error ->
            Text(
                text = "Error: $error",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        if (isLoading && notifications.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        if (!isLoading) {
            Text(
                text = "${shownNotifications.size} notifications · Newest first",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            items(shownNotifications) { notification ->

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {

                        Text(notification.title)

                        Text(notification.body)

                        Text("Type: ${notification.type}")

                        Text(
                            "From: ${nameOf(notification.senderId)}"
                        )

                        Text(
                            "Recipient: ${nameOf(notification.recipientId)}"
                        )

                        Text(formatMessageTime(notification.createdAt))

                        Text(
                            "Status: ${notification.deliveryStatus}"
                        )
                    }
                }
            }
        }
    }
}

/**
 * Checks whether any of the given fields contain the search text,
 * ignoring upper and lower case. Blank search text matches everything.
 *
 * @param searchText what the admin typed in the search box
 * @param fields the text to search in
 * @return true if the item should be shown
 */
fun matchesSearch(searchText: String, vararg fields: String): Boolean {
    val query = searchText.trim()

    if (query.isEmpty()) {
        return true
    }

    return fields.any { field ->
        field.contains(query, ignoreCase = true)
    }
}
