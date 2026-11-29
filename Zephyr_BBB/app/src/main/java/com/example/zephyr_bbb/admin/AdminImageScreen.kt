package com.example.zephyr_bbb.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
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
import com.example.zephyr_bbb.database.model.ImageRecord
import com.example.zephyr_bbb.database.repository.AdminRepository
import com.example.zephyr_bbb.database.repository.ImageRepository
import com.example.zephyr_bbb.database.repository.UserRepository

// admin screen for browsing and removing uploaded images
// outstanding: none

/**
 * Lets an admin browse all uploaded images and remove one after confirming.
 * Each image is shown as a picture with its details. Removing an image
 * deletes the file from Storage, its record, and the profile or campsite
 * reference that pointed to it.
 *
 * @param onBackClick called when the admin presses back
 */
@Composable
fun AdminImageScreen(
    onBackClick: () -> Unit
) {

    val adminRepository = remember {
        AdminRepository()
    }

    val imageRepository = remember {
        ImageRepository()
    }

    // state used for image records and errors
    var images by remember {
        mutableStateOf<List<ImageRecord>>(emptyList())
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }

    var imageToRemove by remember {
        mutableStateOf<ImageRecord?>(null)
    }

    // image id to download url
    // no entry means still loading, null means the file could not be found
    var imageUrls by remember {
        mutableStateOf<Map<String, String?>>(emptyMap())
    }

    // get a download url for each image so it can be shown
    fun loadImageUrls(records: List<ImageRecord>) {
        records.forEach { image ->
            imageRepository.getImageUrl(
                imageId = image.id,
                onSuccess = { url ->
                    imageUrls = imageUrls + (image.id to url)
                },
                onFailure = {
                    imageUrls = imageUrls + (image.id to null)
                }
            )
        }
    }

    // load all uploaded image records
    fun loadImages() {
        isLoading = true
        errorMessage = null

        adminRepository.getImages(
            onSuccess = { result ->
                images = result
                isLoading = false
                loadImageUrls(result)
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // sign in first, then load admin data
    LaunchedEffect(Unit) {
        UserRepository().getOrCreateCurrentUser(
            onSuccess = {
                loadImages()
            },
            onFailure = { error ->
                errorMessage = error.message
                isLoading = false
            }
        )
    }

    // confirmation before removing an image
    imageToRemove?.let { image ->

        AlertDialog(
            onDismissRequest = {
                imageToRemove = null
            },
            title = {
                Text("Remove Image?")
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    // show the picture so the admin sees what they are removing
                    imageUrls[image.id]?.let { url ->
                        AsyncImage(
                            model = url,
                            contentDescription = "Image to remove",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(96.dp)
                        )
                    }

                    Text("Uploaded by: ${image.uploaderId}")
                    Text("Removing this image will delete it from the database.")
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isLoading = true
                        errorMessage = null

                        // remove image file and record, then refresh the list
                        adminRepository.removeImage(
                            imageId = image.id,
                            onSuccess = {
                                imageToRemove = null
                                loadImages()
                            },
                            onFailure = { error ->
                                imageToRemove = null
                                errorMessage = error.message
                                isLoading = false
                            }
                        )
                    }
                ) {
                    Text("Remove")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        imageToRemove = null
                    }
                ) {
                    Text("Cancel")
                }
            }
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

        Text("Manage Images")

        errorMessage?.let { error ->
            Text(
                text = "Error: $error",
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }

        if (isLoading && images.isEmpty()) {
            CircularProgressIndicator(
                modifier = Modifier.padding(top = 16.dp)
            )
        }

        if (!isLoading && images.isEmpty() && errorMessage == null) {
            Text("No uploaded images yet")
        }

        // display all uploaded images
        LazyColumn {
            items(images) { image ->

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {

                    // the picture itself, or a note while it loads or if it is missing
                    if (!imageUrls.containsKey(image.id)) {
                        Text("Loading image...")
                    } else {
                        val url = imageUrls[image.id]

                        if (url == null) {
                            Text("Image file not found")
                        } else {
                            AsyncImage(
                                model = url,
                                contentDescription = "Uploaded image ${image.id}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(120.dp)
                            )
                        }
                    }

                    Text("Image ID: ${image.id}")
                    Text("Uploader ID: ${image.uploaderId}")
                    Text("Target type: ${image.targetType}")
                    Text("Target ID: ${image.targetId}")
                    Text("Status: ${image.status}")

                    Button(
                        onClick = {
                            // ask before removing
                            imageToRemove = image
                        }
                    ) {
                        Text("Remove Image")
                    }

                    HorizontalDivider(
                        modifier = Modifier.padding(top = 12.dp)
                    )
                }
            }
        }
    }
}
