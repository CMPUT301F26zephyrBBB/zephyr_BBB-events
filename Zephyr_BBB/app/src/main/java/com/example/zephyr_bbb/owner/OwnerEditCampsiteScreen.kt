package com.example.zephyr_bbb.owner

import android.R.attr.onClick
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.rememberImagePainter
import com.example.zephyr_bbb.R
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.repository.CampsiteRepository
import com.example.zephyr_bbb.database.repository.ImageRepository
import com.google.firebase.firestore.GeoPoint
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
/**
 * A composable function that creates a screen for users with owner permissions to use to edit their
 * existing campsite objects
 * has a multiple text input fields that allow the user to input or change the information that is
 * on their campsite listing.
 *
 * @param campsiteEditId The unique id of the campsite that the user wants to edit
 * @param onBackClick is invoked when the user clicks the back button
 */
@Composable
fun OwnerEditCampsiteScreen(
    campsiteEditId: String,
    onBackClick: () -> Unit
){
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    val campsiteRepository = remember{
        CampsiteRepository()
    }
    val imageRepository = remember{
        ImageRepository()
    }
    var editName by remember{
        mutableStateOf("")
    }
    var editLocation by remember{
        mutableStateOf("")
    }
    var editCoordinates by remember {
        mutableStateOf("")
    }
    var editDescription by remember{
        mutableStateOf("")
    }
    var editPrice by remember{
        mutableStateOf("")
    }
    var editOccupancy by remember{
        mutableStateOf("")
    }
    var editRules by remember{
        mutableStateOf("")
    }
    var editPolicy by remember{
        mutableStateOf("")
    }
    var editImage by remember{
        mutableStateOf("")
    }
    var imageUrl by remember{
        mutableStateOf<String?>("")
    }
    var editTags by remember{
        mutableStateOf("")
    }
    var isLoading by remember{
        mutableStateOf(true)
    }
    var errorMessage by remember{
        mutableStateOf<String?>(null)
    }
    var selectedImageUri by remember {
        mutableStateOf<Uri?>(null)
    }
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) {
            uri: Uri? -> selectedImageUri = uri
    }

    LaunchedEffect(campsiteEditId){
        campsiteRepository.getCampsite(
            campsiteId = campsiteEditId,
            onSuccess = {campsite->
                if (campsite != null){
                    editName = campsite.name
                    editLocation = campsite.locationName
                    editCoordinates = campsite.coordinates?.let { "${it.latitude}, ${it.longitude}" } ?: ""
                    editDescription = campsite.description
                    editOccupancy = campsite.maxOccupancy.toString()
                    editPrice = campsite.pricePerNightCents.toString()
                    editRules = campsite.rules
                    editPolicy = campsite.cancellationPolicy
                    editImage = campsite.promoImageId ?: ""
                    editTags = campsite.tags.joinToString(", ")
                }
                isLoading = false
            },
            onFailure = {error->
                errorMessage = error.message
                isLoading = false
            }
        )
    }
    LaunchedEffect(editImage) {
        if (editImage.isNotBlank()){
            imageRepository.getImageUrl(
                imageId = editImage,
                onSuccess = {url -> imageUrl = url},
                onFailure = {}
            )
        } else{
            imageUrl = ""
        }
    }

    // Creates the column which everything sits in
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ){
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = {
                    onBackClick()
                }
            ) {
                Text("<")
            }

            Text("Edit Campsite")
        }
        // A input field for editing the name
        OutlinedTextField(
            value = editName,
            onValueChange = {editName = it},
            label = {Text("Campsite Name")},
            modifier = Modifier.fillMaxWidth()
        )
        // A input field for editing the location
        OutlinedTextField(
            value = editLocation,
            onValueChange = {editLocation = it
                editCoordinates = ""},
            label = {Text("Campsite Location")},
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = editCoordinates,
            onValueChange = { editCoordinates = it },
            label = { Text("Map Coordinates (Optional)") },
            placeholder = { Text("51.1784, -115.5708") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        // A input field for editing the description
        OutlinedTextField(
            value = editDescription,
            onValueChange = {editDescription = it},
            label = {Text("Campsite Description")},
            modifier = Modifier.fillMaxWidth()
        )
        // A input field for editing the max occupancy
        OutlinedTextField(
            value = editOccupancy,
            onValueChange = {input->
                if (input.all{it.isDigit()})
                    editOccupancy = input
            },
            label = {Text("Maximum Occupancy")},
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        // A input field for editing the price
        OutlinedTextField(
            value = editPrice,
            onValueChange = {input->
                if (input.all{it.isDigit()})
                    editPrice = input
            },
            label = {Text("Enter Campsite Price (in Cents)")},
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        // A input field for editing the rules
        OutlinedTextField(
            value = editRules,
            onValueChange = {editRules = it},
            label = {Text("Campsite Rules")},
            modifier = Modifier.fillMaxWidth()
        )
        // A input field for editing the cancellation policy
        OutlinedTextField(
            value = editPolicy,
            onValueChange = {editPolicy = it},
            label = {Text("Enter Campsite Cancellation Policy")},
            modifier = Modifier.fillMaxWidth()
        )
        // Knowledge of how to use Image is cited in Seth'sCitations.txt in the doc folder.
        if (!imageUrl.isNullOrBlank()) {
            Image(
                painter = rememberImagePainter(
                    data = imageUrl,
                    builder ={
                        crossfade(false)
                        placeholder(R.drawable.tent)

                    }
                ),
                contentDescription = "Image for $editName",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(200.dp)
            )
        }

        Button(
            onClick = {imagePickerLauncher.launch("image/*")},
            modifier = Modifier.fillMaxWidth()
        ){
            Text(
                when {
                    selectedImageUri != null -> "New Image Selected"
                    editImage.isNotBlank() -> "Change Image"
                    else -> "Select Campsite Image"
                }
            )
        }
        // A input field for editing the tags
        OutlinedTextField(
            value = editTags,
            onValueChange = {editTags = it},
            label = {Text("Enter Tags (comma-separated, Ex wifi, tent)")},
            modifier = Modifier.fillMaxWidth()
        )
        errorMessage?.let {
            Text(
                text = it,
                color = androidx.compose.material3.MaterialTheme.colorScheme.error
            )
        }
        // Button to save the changes
        Button(
            enabled = !isSaving,
            onClick = {
                coroutineScope.launch {
                    isSaving = true
                    errorMessage = null
                    val coordinates = if (editCoordinates.isNotBlank()) {
                        val parts = editCoordinates.split(",")
                        val latitude = parts.getOrNull(0)?.trim()?.toDoubleOrNull()
                        val longitude = parts.getOrNull(1)?.trim()?.toDoubleOrNull()
                        if (parts.size != 2 ||
                            latitude == null || latitude !in -90.0..90.0 ||
                            longitude == null || longitude !in -180.0..180.0
                        ) {
                            errorMessage = "Enter valid latitude and longitude."
                            isSaving = false
                            return@launch
                        }
                        GeoPoint(latitude, longitude)
                    } else {
                        geocodeLocation(context, editLocation)
                    }
                    if (coordinates == null) {
                        errorMessage = "Location not found. Enter coordinates manually."
                        isSaving = false
                        return@launch
                    }
                // Makes a new campsite data object
                val campsiteUpdated = Campsite(
                    id = campsiteEditId,
                    name = editName,
                    locationName = editLocation,
                    coordinates = coordinates,
                    description = editDescription,
                    maxOccupancy = editOccupancy.toLongOrNull() ?: 1L,
                    pricePerNightCents = editPrice.toLongOrNull() ?: 0L,
                    rules = editRules,
                    cancellationPolicy = editPolicy,
                    promoImageId = editImage.ifBlank { null },
                    tags = editTags
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() },
                )
                // Calls the function that updates campsite objects
                campsiteRepository.updateCampsite(
                    campsite = campsiteUpdated,
                    onSuccess = {
                        if (selectedImageUri != null){
                            imageRepository.uploadImage(
                                uri = selectedImageUri!!,
                                targetId = campsiteEditId,
                                targetType = "campsite",
                                onSuccess = {imageId ->
                                    isSaving = false
                                    onBackClick()
                                },
                                onFailure = {
                                    isSaving = false
                                    errorMessage = "Campsite Updated, Image Failed To Upload"
                                }
                            )
                        } else {
                            isSaving = false
                            onBackClick()
                        }
                    },
                    onFailure = {error->
                        isSaving = false
                        errorMessage = error.message
                    }
                )
            }}
        ){
            Text(if (isSaving) "Saving Changes..." else "Save Changes")
        }
    }
}
