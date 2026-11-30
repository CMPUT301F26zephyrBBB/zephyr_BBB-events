# Zephyr BBB – Campsite Reservation System

## Overview

Zephyr BBB is an Android application developed for CMPUT 301 at the University of Alberta. The application provides a lottery-based campsite reservation system that gives entrants a fair opportunity to reserve campsites while allowing owners to manage listings, lotteries, and reservations.

## Features

### Entrants
- Search and filter campsites.
- Join and leave lottery waitlists.
- Receive lottery and reservation notifications.
- Book, manage, and cancel reservations.
- Manage profiles and profile images.
- Rate and review campsites.
- Scan promotional QR codes.
- Communicate with campsite owners.
- View campsite locations on interactive Google Maps.
### Campsite Owners
- Create and manage campsite listings.
- Upload promotional images.
- Create individual and shared campsite lotteries.
- Automatically draw lottery winners.
- Manage reservations and waitlists.
- Send notifications and messages to entrants.
- Generate campsite QR codes.
- Set campsite locations using automatic geocoding or manual coordinates.
### Administrators
- Browse and moderate campsites, profiles, and images.
- Remove inappropriate ratings and reviews.
- Review notification and message logs.
- Switch between administrator, entrant, and owner roles.

## Technologies
- Kotlin
- Jetpack Compose
- Firebase Authentication
- Cloud Firestore
- Firebase Storage
- Firebase Cloud Functions
- JUnit and MockK
- Dokka / KDoc
- Google Maps SDK for Android
- Android Geocoder
## Documentation
- [Project Wiki](https://github.com/CMPUT301F26zephyrBBB/zephyr_BBB-events/wiki)
- [KDoc HTML Documentation](doc/KDoc/index.html)

## Getting Started

1. Clone the repository.
2. Open the `Zephyr_BBB` directory in Android Studio.
3. Sync the Gradle dependencies.
4. Configure a Google Maps API key using one of the following options:

   **Option A — Use the existing project API key**
    - Run `.\gradlew.bat :app:signingReport` in the Android Studio terminal.
    - Contact the project team with your SHA1 fingerprint under the `debug` variant to obtain authorization and the API key.

   **Option B — Create your own API key**
    - Visit the [Google Cloud Console](https://console.cloud.google.com/).
    - Create or select a Google Cloud project.
    - Enable billing and Maps SDK for Android.
    - Create an API key and restrict it to Maps SDK for Android.
    - Configure Android application restrictions using the package name `com.example.zephyr_bbb` and your debug SHA1 fingerprint.
    - Refer to the [Google Maps API Key Setup Guide](https://developers.google.com/maps/documentation/android-sdk/get-api-key) for detailed instructions.

5. Add your API key to the `local.properties` file:

   ```properties
   MAPS_API_KEY=YOUR_API_KEY
   ```

6. Sync Gradle and run the application on an Android emulator or physical device.

**Note:** A valid Google Maps API key is required to display embedded campsite maps.
## Project Information

Developed by Team Zephyr BBB for CMPUT 301, Fall 2026, University of Alberta.
