package com.example.zephyr_bbb.owner

import android.content.Context
import android.location.Geocoder
import com.google.firebase.firestore.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.util.Locale

/**
 * Converts a location name or address into geographic coordinates.
 *
 * @param context Android context used by the geocoder.
 * @param locationName Location or address to search for.
 * @return Geographic coordinates, or null if no location is found.
 */
@Suppress("DEPRECATION")
suspend fun geocodeLocation(
    context: Context,
    locationName: String
): GeoPoint? = withContext(Dispatchers.IO) {
    try {
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = geocoder
            .getFromLocationName(locationName.trim(), 1)
            ?.firstOrNull()

        address?.let {
            GeoPoint(it.latitude, it.longitude)
        }
    } catch (e: IOException) {
        null
    } catch (e: IllegalArgumentException) {
        null
    }
}