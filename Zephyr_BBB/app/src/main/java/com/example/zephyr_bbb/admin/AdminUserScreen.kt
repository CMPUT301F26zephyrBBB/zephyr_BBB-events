package com.example.zephyr_bbb.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.OwnerMessage
import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.repository.AdminRepository
import com.example.zephyr_bbb.database.repository.ImageRepository
import com.example.zephyr_bbb.database.repository.UserRepository

// admin screen for browsing and removing profiles
// outstanding: none

/**
 * Lets an admin browse all active profiles, filter them by role,
 * view a profile, and remove it.
 * The profile page shows the user's photo, contact details, past messages
 * and registered campsites.
 * Owners are removed with their campsites, entrants are removed on their own.
 *
 * @param onBackClick called when the admin presses back on the profile list
 */
@Composable
fun AdminUserScreen(
    onBackClick: () -> Unit
) {

    val adminRepository = remember {
        AdminRepository()
    }

    // state used for profile data and errors
    var users by remember {
        mutableStateOf<List<User>>(emptyList())
    }

    var selectedUser by remember {
        mutableStateOf<User?>(null)
    }

    var userToRemove by remember {
        mutableStateOf<User?>(null)
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    // which role the profile list is filtered by, null shows everyone
    var roleFilter by remember {
        mutableStateOf<String?>(null)
    }

    // state used for the selected profile's photo, messages and campsites
    var profilePhotoUrl by remember {
        mutableStateOf<String?>(null)
    }

    var userMessages by remember {
        mutableStateOf<List<OwnerMessage>?>(null)
    }

    var userCampsites by remember {
        mutableStateOf<List<Campsite>?>(null)
    }

    var showMessages by remember {
        mutableStateOf(false)
    }

    var showCampsites by remember {
        mutableStateOf(false)
    }

    // load all active users
    fun loadUsers() {
        isLoading = true
        errorMessage = null

        adminRepository.getUsers(
            onSuccess = { result ->
                users = result
                isLoading = false
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // name to show for a user id, falls back to the id
    fun nameOf(userId: String): String {
        return users.firstOrNull { it.id == userId }
            ?.name
            ?.ifEmpty { "Unnamed User" }
            ?: userId
    }

    // load every message the user sent or received, newest first
    fun loadUserMessages(userId: String) {
        adminRepository.getMessageLogs(
            onSuccess = { result ->
                userMessages = result.filter { message ->
                    message.senderId == userId || message.recipientId == userId
                }
            },
            onFailure = { error ->
                errorMessage = error.message
            }
        )
    }

    // load every campsite the user owns
    fun loadUserCampsites(userId: String) {
        adminRepository.getCampsites(
            onSuccess = { result ->
                userCampsites = result.filter { campsite ->
                    campsite.ownerId == userId
                }
            },
            onFailure = { error ->
                errorMessage = error.message
            }
        )
    }

    // reset the profile page and load the photo whenever a profile is opened
    LaunchedEffect(selectedUser?.id) {
        profilePhotoUrl = null
        userMessages = null
        userCampsites = null
        showMessages = false
        showCampsites = false

        val imageId = selectedUser?.profileImageId

        if (!imageId.isNullOrBlank()) {
            ImageRepository().getImageUrl(
                imageId = imageId,
                onSuccess = { url ->
                    profilePhotoUrl = url
                },
                onFailure = {
                    profilePhotoUrl = null
                }
            )
        }
    }

    // sign in first, then load admin data
    LaunchedEffect(Unit) {
        UserRepository().getOrCreateCurrentUser(
            onSuccess = {
                loadUsers()
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // confirmation before removing a profile
    userToRemove?.let { user ->

        AlertDialog(
            onDismissRequest = {
                userToRemove = null
            },
            title = {
                Text("Remove User?")
            },
            text = {
                Text(
                    "Removing this user will remove their profile from the active system."
                )
            },
            confirmButton = {
                Button(
                    onClick = {

                        isLoading = true
                        errorMessage = null

                        // use owner removal when the selected user is an owner
                        if ("owner" in user.roles) {

                            adminRepository.removeOwner(
                                ownerId = user.id,
                                onSuccess = {
                                    userToRemove = null
                                    selectedUser = null
                                    loadUsers()
                                },
                                onFailure = { error ->
                                    userToRemove = null
                                    errorMessage = error.message
                                    isLoading = false
                                }
                            )

                        } else {

                            adminRepository.removeProfile(
                                userId = user.id,
                                onSuccess = {
                                    userToRemove = null
                                    selectedUser = null
                                    loadUsers()
                                },
                                onFailure = { error ->
                                    userToRemove = null
                                    errorMessage = error.message
                                    isLoading = false
                                }
                            )
                        }
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        userToRemove = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // show selected user's profile details
    selectedUser?.let { user ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            Button(
                onClick = {
                    selectedUser = null
                }
            ) {
                Text("Back")
            }

            Text(user.name.ifEmpty { "Profile" })

            // profile photo, if they have one
            profilePhotoUrl?.let { url ->
                AsyncImage(
                    model = url,
                    contentDescription = "Profile photo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp)
                )
            } ?: Text("No profile photo")

            Text("Name: ${user.name}")
            Text("Email: ${user.email.ifEmpty { "Not given" }}")
            Text("Phone: ${user.phone.ifEmpty { "Not given" }}")
            Text("Roles: ${user.roles.joinToString()}")

            // show errors on the profile page too
            errorMessage?.let { error ->
                Text("Error: $error")
            }

            // messages this user sent or received
            OutlinedButton(
                onClick = {
                    showMessages = !showMessages
                    if (showMessages && userMessages == null) {
                        loadUserMessages(user.id)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showMessages) "Hide Past Messages" else "View Past Messages")
            }

            if (showMessages) {

                val messages = userMessages

                if (messages == null) {
                    Text("Loading messages...")
                } else if (messages.isEmpty()) {
                    Text("No messages")
                }

                messages?.forEach { message ->

                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("${nameOf(message.senderId)} → ${nameOf(message.recipientId)}")
                            Text(formatMessageTime(message.createdAt))
                            Text(message.body)
                        }
                    }
                }
            }

            // campsites this user owns
            OutlinedButton(
                onClick = {
                    showCampsites = !showCampsites
                    if (showCampsites && userCampsites == null) {
                        loadUserCampsites(user.id)
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (showCampsites) "Hide Registered Campsites" else "View Registered Campsites")
            }

            if (showCampsites) {

                val campsites = userCampsites

                if (campsites == null) {
                    Text("Loading campsites...")
                } else if (campsites.isEmpty()) {
                    Text("No registered campsites")
                }

                campsites?.forEach { campsite ->

                    Card(
                        modifier = Modifier.fillMaxWidth()
                    ) {

                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(campsite.name)
                            Text(campsite.locationName)
                            Text("Status: ${campsite.status}")
                        }
                    }
                }
            }

            Button(
                onClick = {
                    userToRemove = user
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if ("owner" in user.roles) {
                        "Remove Owner"
                    } else {
                        "Remove User"
                    }
                )
            }
        }

        return
    }

    // display all profiles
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
            text = "All Profiles",
            modifier = Modifier.padding(vertical = 12.dp)
        )

        Text("Filter by profile role")

        // filter chips, tap a selected chip again to show everyone
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            FilterChip(
                selected = roleFilter == "owner",
                onClick = {
                    roleFilter = if (roleFilter == "owner") null else "owner"
                },
                label = {
                    Text("Campsite Owners")
                }
            )

            FilterChip(
                selected = roleFilter == "entrant",
                onClick = {
                    roleFilter = if (roleFilter == "entrant") null else "entrant"
                },
                label = {
                    Text("Entrants")
                }
            )
        }

        errorMessage?.let { error ->
            Text(
                text = "Error: $error",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        if (isLoading && users.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        // owners also have the entrant role, so entrants means non-owners
        val shownUsers = when (roleFilter) {
            "owner" -> users.filter { "owner" in it.roles }
            "entrant" -> users.filter { "owner" !in it.roles }
            else -> users
        }

        LazyColumn {
            items(shownUsers) { user ->

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {

                    Text(
                        if (user.name.isEmpty()) {
                            "Unnamed User"
                        } else {
                            user.name
                        }
                    )

                    Text("Roles: ${user.roles.joinToString()}")

                    Button(
                        onClick = {
                            selectedUser = user
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Profile")
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}