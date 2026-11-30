# Database Functions

All functions also take `onSuccess` and `onFailure` callbacks. IDs and data are passed to `onSuccess`, rather than returned directly. The two `observe` functions directly return `ListenerRegistration`; call `.remove()` when finished listening.

Dates use `YYYY-MM-DD`, with checkout excluded. Missing availability dates count as unavailable. Sign in before using functions that operate on the current user.

## UserRepository

| Function                     | Parameters                                 | Use                                                                                                                              |
|------------------------------|--------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------|
| getOrCreateCurrentUser       | None                                       | Sign in anonymously or reuse the current account, then load/create its profile.                                                  |
| getUser                      | userId: String                             | Get a user's profile.                                                                                                            |
| updateProfile                | name: String, email: String, phone: String | Update the current user's personal information.                                                                                  |
| updateNotificationPreference | enabled: Boolean                           | Enable or disable newly created in-app notifications.                                                                            |
| updateProfileImage           | imageId: String?                           | Set the profile image reference; null clears it. Does not upload or delete image files.                                          |
| deleteCurrentProfile         | None                                       | Delete the Firestore profile and sign out. Does not delete the Authentication account, reservations, listings, or image records. |

## CampsiteRepository

| Function        | Parameters                                                                                                                  | Use                                                                                                                  |
|-----------------|-----------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------|
| createCampsite  | campsite: Campsite                                                                                                          | Create a campsite; passes its ID to onSuccess.                                                                       |
| getCampsite     | campsiteId: String                                                                                                          | Get campsite details.                                                                                                |
| getMyCampsites  | None                                                                                                                        | Get the current owner's campsites.                                                                                   |
| getCampsitesByIds | campsiteIds: List<String>                                                                                                 | Get several campsites, including other owners' (e.g. every campsite in a shared lottery). Missing ones are skipped. |
| searchCampsites | searchText: String = "", location: String = "", guests: Long = 1, checkInDate: String? = null, checkOutDate: String? = null | Browse or filter campsites. Supply both dates or neither. With dates, every requested night must be explicitly open. |
| updateCampsite  | campsite: Campsite                                                                                                          | Update the current owner's campsite. Include its existing ID in the model.                                           |

## AvailabilityRepository

| Function                | Parameters                                              | Use                                                                                  |
|-------------------------|---------------------------------------------------------|--------------------------------------------------------------------------------------|
| getAvailability         | campsiteId: String                                      | Get the campsite's configured nights.                                                |
| setAvailability         | campsiteId: String, date: String, status: String        | Owner sets one night to "open" or "blocked". Cannot overwrite reserved nights.       |
| setAvailabilityForDates | campsiteId: String, dates: List<String>, status: String | Owner sets multiple nights to "open" or "blocked". Cannot overwrite reserved nights. |

## LotteryRepository

Automatic lottery drawing is handled by the deployed Firebase Cloud Function (`automaticLotteryDraw`) in `functions/index.js`. It is scheduled to check for expired lotteries every five minutes, select winners, update lottery entries, and create in-app notifications using Firestore transactions.
The Cloud Function has passed local emulator testing and live draw testing. Existing client-side drawing functions remain available for compatibility.

Each lottery has `campsitesByOwner`, a map from owner ID to the campsites that owner added. `campsiteIds` always lists every campsite in the map and is kept for queries and reservations. Change the two together using the functions in `model/LotteryCampsites.kt` (`withCreatorCampsites`, `withJoinedCampsites`, `withoutCoOwner`, `withoutCampsite`). Lotteries created before the map existed have an empty map.

| Function                      | Parameters         | Use                                                                     |
|-------------------------------|--------------------|-------------------------------------------------------------------------|
| createLottery                 | lottery: Lottery   | Create a lottery; passes its ID to onSuccess. Set sharedWithOwners to let other owners add campsites. |
| updateLottery                 | lottery: Lottery   | Update the owner's undrawn lottery. Include its existing ID. Keeps campsites added by co-owners. |
| getLottery                    | lotteryId: String  | Get lottery details.                                                    |
| getMyLotteries                | None               | Get the current owner's lotteries, including shared lotteries they co-host. |
| getSharedLotteries            | None               | Get other owners' shared lotteries the current owner can still add campsites to. |
| joinSharedLottery             | lotteryId: String, campsiteIds: List<String> | Add the current owner's campsites to a shared lottery and become a co-owner. Registration must not have closed. Adds one campsite per transaction; ones this owner already added are skipped. A campsite-specific failure is recorded and the rest are still tried; a lottery-wide failure (e.g. registration closed) stops the join. If any campsite was not added, onFailure gets a `JoinCampsitesException` listing each one and why. |
| leaveSharedLottery            | lotteryId: String  | Co-owner removes the campsites listed under them in campsitesByOwner from an undrawn shared lottery. The lottery must keep at least one campsite. |
| getActiveLotteriesForCampsite | campsiteId: String | Get lotteries currently accepting registrations for a campsite.         |
| getWaitlist                   | lotteryId: String  | Get the lottery's entries and their statuses.                           |
| getWaitlistEntrants           | lotteryId: String  | Owner or co-owner gets the lottery's entries paired with each entrant's profile (null if deleted). |
| getMyEntry                    | lotteryId: String  | Get the current user's entry/result.                                    |
| joinWaitlist                  | lotteryId: String  | Join the lottery's waiting list during registration if capacity allows. |
| leaveWaitlist                 | lotteryId: String  | Leave an undrawn lottery's waiting list.                                |
| drawWinners                   | lotteryId: String  | Draw after registration closes; passes winner user IDs to onSuccess.    |
| decline                       | lotteryId: String  | Decline an unused winning opportunity.                                  |
| drawDueLotteries              | None               | Draw all of the owner's undrawn lotteries whose registration has closed; passes drawn lottery IDs to onSuccess. |

## ReservationRepository

| Function             | Parameters                                                                                                                 | Use                                                                                                                                                                                                                                                              |
|----------------------|----------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| createReservation    | lotteryId: String, campsiteId: String, checkInDate: String, checkOutDate: String, guestCount: Long, rulesAccepted: Boolean | Book using an unused winning entry; passes reservation ID to onSuccess. Requires rulesAccepted = true, an open booking period, a valid guest count, and open nights within the lottery's stay period at an included campsite. Automatically reserves the nights. |
| getReservation       | reservationId: String                                                                                                      | Get reservation details.                                                                                                                                                                                                                                         |
| getMyReservations    | None                                                                                                                       | Get the current entrant's reservations.                                                                                                                                                                                                                          |
| getOwnerReservations | None                                                                                                                       | Get reservations for the current owner's campsites.                                                                                                                                                                                                              |
| cancelReservation    | reservationId: String                                                                                                      | Entrant cancels their confirmed reservation and releases its nights. Does not restore the used lottery opportunity.                                                                                                                                              |
| rejectReservation    | reservationId: String, reason: String                                                                                      | Owner rejects a confirmed reservation and releases its nights. Does not restore the used lottery opportunity.                                                                                                                                                    |

## ImageRepository
Firebase Storage is configured and active. Images are stored under images/{userId}/{imageId}. Uploads require an active authenticated user, an image content type, and a maximum file size of 2 MB.
Replacing an existing image automatically attempts to delete the previous Storage file and Firestore metadata. Image upload, replacement, and admin deletion have been successfully tested against the live Firebase project.

| Function    | Parameters                                     | Use                                                                                            |
|-------------|------------------------------------------------|------------------------------------------------------------------------------------------------|
| uploadImage | uri: Uri, targetType: String, targetId: String | Upload and link an image; passes image ID to onSuccess. targetType is "profile" or "campsite". |
| getImage    | imageId: String                                | Get image metadata.                                                                            |
| getImageUrl | imageId: String                                | Get the image's display/download URL.                                                          |
| deleteImage | imageId: String                                | Delete the image file, metadata, and matching profile/campsite reference.                      |

## NotificationRepository

| Function                 | Parameters                                     | Use                                                                                                                                                                 |
|--------------------------|------------------------------------------------|---------------------------------------------------------------------------------------------------------------------------------------------------------------------|
| getMyNotifications       | None                                           | Get the current user's received in-app notifications.                                                                                                               |
| observeMyNotifications   | None                                           | Listen for in-app notifications in real time; returns ListenerRegistration.                                                                                         |
| getSentNotifications     | None                                           | Get notifications sent under the current user's ID. One record per recipient.                                                                                       |
| sendWaitlistNotification | lotteryId: String, title: String, body: String | Owner or co-owner sends an in-app announcement to lottery entrants with active profiles and notifications enabled, regardless of entry status. Title and body must not be blank. Passes the number notified to onSuccess. Does not send phone push alerts. |

## MessageRepository

| Function                      | Parameters                          | Use                                                                         |
|-------------------------------|-------------------------------------|-----------------------------------------------------------------------------|
| sendMessage                   | reservationId: String, body: String | Owner and entrant can message each other regarding a reservation; passes message ID to onSuccess.   |
| getMyMessages                 | None                                | Get messages received by the current entrant.                               |
| getMessagesForReservation     | reservationId: String               | Get messages about a reservation.                                           |
| observeMessagesForReservation | reservationId: String               | Listen for reservation messages in real time; returns ListenerRegistration. |
| observeMyMessagesForReservation | reservationId: String             | Listen in real time for the messages the current user sent or received about a reservation, merged oldest first; returns ListenerRegistration. |

## RatingRepository

| Function     | Parameters                      | Use                                                  |
|--------------|---------------------------------|------------------------------------------------------|
| rateCampsite | campsiteId: String, score: Long | Create/update the current user's rating from 1 to 5. |
| getMyRating  | campsiteId: String              | Get the current user's rating for a campsite.        |
| getRatings   | campsiteId: String              | Get all ratings for a campsite.                      |

## AdminRepository

These functions require an active profile with the admin role.

| Function            | Parameters         | Use                                                                                                                                            |
|---------------------|--------------------|------------------------------------------------------------------------------------------------------------------------------------------------|
| getCampsites        | None               | Browse all campsite listings.                                                                                                                  |
| getUsers            | None               | Browse active profiles.                                                                                                                        |
| getImages           | None               | Browse image metadata.                                                                                                                         |
| getNotificationLogs | None               | Get all saved notification records.                                                                                                            |
| getMessageLogs      | None               | Get all saved owner messages.                                                                                                                  |
| removeCampsite      | campsiteId: String | Remove a listing and its lottery references, including in campsitesByOwner. Cancel lotteries left with no campsites. Existing reservations and historical subcollections remain. |
| removeProfile       | userId: String     | Mark a profile removed, clear personal details, remove owned listings, cancel owned lotteries, and take the owner and their campsites out of shared lotteries they co-host. Reservations, lottery entries, and logs remain. |
| removeOwner         | ownerId: String    | Remove an owner using the same operation as removeProfile.                                                                                     |
| removeImage | imageId: String | Delete the Firebase Storage file and Firestore metadata, and clear the matching profile or campsite image reference. |
| removeRating | campsiteId: String, entrantId: String | Remove an entrant's rating and atomically update the campsite's ratingSum and ratingCount. |
| removeReview | campsiteId: String, entrantId: String | Remove an entrant's written review without affecting numerical ratings. |

## ReviewRepository

Reviews are stored separately from numerical ratings. Each entrant can create or update one written review per campsite. Reviews must contain 1 to 2000 characters.

| Function     | Parameters                       | Use |
|--------------|----------------------------------|-----|
| postReview   | campsiteId: String, text: String | Create or update the current user's written campsite review. |
| getMyReview  | campsiteId: String               | Get the current user's review; returns null if none exists. |
| getReviews   | campsiteId: String               | Get all written reviews for a campsite. |
