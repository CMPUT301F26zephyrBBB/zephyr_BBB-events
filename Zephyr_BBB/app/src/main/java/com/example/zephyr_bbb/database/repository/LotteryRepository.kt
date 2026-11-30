package com.example.zephyr_bbb.database.repository

import com.example.zephyr_bbb.database.data.Collections
import com.example.zephyr_bbb.database.data.FirebaseProvider
import com.example.zephyr_bbb.database.model.AppNotification
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.LotteryEntry
import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.database.model.campsitesAddedBy
import com.example.zephyr_bbb.database.model.isHostedBy
import com.example.zephyr_bbb.database.model.withCreatorCampsites
import com.example.zephyr_bbb.database.model.withJoinedCampsites
import com.example.zephyr_bbb.database.model.withoutCoOwner
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import android.util.Log

/**
 * Handles lottery creation, editing, waitlists, results and declines.
 * Lotteries: lotteries/{lotteryId}
 * Entries: lotteries/{lotteryId}/entries/{entrantId}
 * Call after sign-in. Dates supplied by screens use YYYY-MM-DD.
 * Automatic lottery draws are handled by the deployed Firebase Cloud
 * Function automaticLotteryDraw, scheduled to run every five minutes.
 * Eligible lotteries are drawn without requiring owner interaction.
 * Winners and unsuccessful entrants receive in-app notifications
 * when notifications are enabled.
 * Draw transactions are intended for small classroom waitlists.
 * Client-side draw methods are retained for compatibility.
 * A lottery marked sharedWithOwners lets other owners add their own campsites
 * for the same period; those owners are saved in coOwnerIds.
 */
class LotteryRepository {
    private companion object {
        const val TAG = "LotteryRepository"
    }

    private val db = FirebaseProvider.db
    private val lotteriesRef = db.collection(Collections.LOTTERIES)
    private val campsitesRef = db.collection(Collections.CAMPSITES)

    /**
     * Creates a lottery for the owner's selected campsites.
     * A null waitlistCapacity means no application-defined limit.
     * Set sharedWithOwners to let other owners add their campsites later.
     * Returns the generated lottery ID.
     */
    fun createLottery(
        lottery: Lottery,
        onSuccess: (String) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val error = validateLottery(lottery)

        if (error != null) {
            onFailure(IllegalArgumentException(error))
            return
        }

        val now = Timestamp.now()
        val uid = FirebaseProvider.requireUid()

        // Every campsite starts under the creator in campsitesByOwner.
        val newLottery = lottery.copy(
            id = "",
            ownerId = uid,
            entryCount = 0,
            status = "open",
            drawnAt = null,
            coOwnerIds = emptyList(),
            campsitesByOwner = emptyMap(),
            createdAt = now,
            updatedAt = now
        ).withCreatorCampsites(uid, lottery.campsiteIds)

        lotteriesRef.add(newLottery)
            .addOnSuccessListener { onSuccess(it.id) }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Updates an owner's lottery before it has been drawn.
     * Preserves existing entries and creation time.
     * Campsites that co-owners added are kept, using campsitesByOwner,
     * so editing never removes another owner's listing.
     */
    fun updateLottery(
        lottery: Lottery,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val error = validateLottery(lottery)

        if (error != null) {
            onFailure(IllegalArgumentException(error))
            return
        }

        val uid = FirebaseProvider.requireUid()
        val lotteryRef = lotteriesRef.document(lottery.id)

        db.runTransaction { transaction ->
            val existing = transaction.get(lotteryRef)
                .toObject(Lottery::class.java) ?: throw lotteryMissing()

            check(existing.ownerId == uid) {
                "Only the owner can edit this lottery."
            }

            check(existing.status == "open") {
                "The lottery has already been drawn."
            }

            val capacity = lottery.waitlistCapacity

            check(
                capacity == null ||
                        capacity >= existing.entryCount
            ) {
                "Capacity cannot be below the current waitlist size."
            }

            // The form only sets the creator's campsites.
            // Campsites co-owners added are kept under their own IDs.
            val edited = existing.withCreatorCampsites(uid, lottery.campsiteIds)

            transaction.update(
                lotteryRef,
                mapOf(
                    "title" to lottery.title,
                    "campsiteIds" to edited.campsiteIds,
                    "campsitesByOwner" to edited.campsitesByOwner,
                    "sharedWithOwners" to lottery.sharedWithOwners,
                    "registrationOpensAt" to lottery.registrationOpensAt,
                    "registrationClosesAt" to lottery.registrationClosesAt,
                    "bookingOpensAt" to lottery.bookingOpensAt,
                    "bookingClosesAt" to lottery.bookingClosesAt,
                    "stayStartDate" to lottery.stayStartDate,
                    "stayEndDate" to lottery.stayEndDate,
                    "winnerCount" to lottery.winnerCount,
                    "waitlistCapacity" to lottery.waitlistCapacity,
                    "updatedAt" to Timestamp.now()
                )
            )

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Reads a lottery by ID.
     * Returns null if it does not exist.
     */
    fun getLottery(
        lotteryId: String,
        onSuccess: (Lottery?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        lotteriesRef.document(lotteryId)
            .get()
            .addOnSuccessListener {
                onSuccess(it.toObject(Lottery::class.java))
            }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Returns the current owner's lotteries.
     * Includes shared lotteries the owner has added campsites to.
     * Each lottery appears once.
     */
    fun getMyLotteries(
        onSuccess: (List<Lottery>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = FirebaseProvider.requireUid()

        val ownedLotteries = lotteriesRef
            .whereEqualTo("ownerId", uid)
            .get()

        val coOwnedLotteries = lotteriesRef
            .whereArrayContains("coOwnerIds", uid)
            .get()

        Tasks.whenAllSuccess<QuerySnapshot>(ownedLotteries, coOwnedLotteries)
            .addOnSuccessListener { snapshots ->
                onSuccess(
                    snapshots
                        .flatMap { it.toObjects(Lottery::class.java) }
                        .distinctBy { it.id }
                )
            }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Returns other owners' lotteries that the current owner can add campsites to.
     * A lottery qualifies while it is shared, still open and registration has not closed.
     * Lotteries the current owner already runs or co-hosts are left out.
     * Ordered by registration start.
     *
     * @param onSuccess is invoked with the lotteries the owner can join
     * @param onFailure is invoked with the error if they could not be read
     */
    fun getSharedLotteries(
        onSuccess: (List<Lottery>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = FirebaseProvider.requireUid()

        readLotteries(
            query = lotteriesRef.whereEqualTo("sharedWithOwners", true),
            onSuccess = { lotteries ->
                val now = Timestamp.now()

                onSuccess(
                    lotteries
                        .filter { isAcceptingCampsites(it, now) && !it.isHostedBy(uid) }
                        .sortedBy { it.registrationOpensAt }
                )
            },
            onFailure = onFailure
        )
    }

    /**
     * Adds the current owner's campsites to another owner's shared lottery,
     * so they are offered together for the lottery's period.
     * The current owner becomes a co-owner. A co-owner can call this again to add more campsites.
     * The new campsites are recorded under the owner's ID in campsitesByOwner.
     * Only works while the lottery is shared, open and registration has not closed.
     *
     * Campsites are added one per transaction, in the order given, because the Firestore rules
     * check the real owner of exactly one new campsite per write. A campsite this owner already
     * added is skipped, so retrying after a failure is safe.
     *
     * A campsite that fails for its own reason (not the owner's, or already added by someone
     * else) is recorded and the remaining campsites are still tried. A failure that applies to
     * the whole lottery (registration closed, no longer shared, drawn or deleted, or the rules
     * or network refusing the write) stops the join, and the campsites not yet tried are
     * recorded with that reason. If any campsite was not added, onFailure gets a
     * JoinCampsitesException listing every failure; the campsites that were added stay.
     *
     * @param lotteryId The shared lottery to join
     * @param campsiteIds The current owner's campsites to add; at least one is required
     * @param onSuccess is invoked once every campsite is in the lottery
     * @param onFailure is invoked with a JoinCampsitesException if any campsite was not added,
     * or an IllegalArgumentException if no campsites were chosen
     */
    fun joinSharedLottery(
        lotteryId: String,
        campsiteIds: List<String>,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val chosen = campsiteIds.filter { it.isNotBlank() }.distinct()

        if (chosen.isEmpty()) {
            onFailure(IllegalArgumentException("Choose at least one campsite."))
            return
        }

        val uid = FirebaseProvider.requireUid()

        // Reads the campsite names first so failures can name them; IDs are used if this fails.
        Tasks.whenAllSuccess<DocumentSnapshot>(chosen.map { campsitesRef.document(it).get() })
            .addOnCompleteListener { task ->
                val names = if (task.isSuccessful) {
                    task.result.associate { it.id to (it.getString("name") ?: it.id) }
                } else {
                    emptyMap()
                }

                // Firebase listeners run on the main thread, so the writes run one after another.
                joinCampsitesInOrder(
                    campsiteIds = chosen,
                    campsiteNames = names,
                    addOne = { campsiteId, onResult ->
                        addOneCampsite(
                            uid = uid,
                            lotteryId = lotteryId,
                            campsiteId = campsiteId,
                            onSuccess = { onResult(CampsiteJoinResult.Added) },
                            onFailure = { error ->
                                Log.w(TAG, "Could not add campsite $campsiteId to lottery $lotteryId", error)
                                onResult(joinFailureResult(error))
                            }
                        )
                    },
                    onFinished = { addedCount, failures ->
                        if (failures.isEmpty()) {
                            onSuccess()
                        } else {
                            onFailure(JoinCampsitesException(addedCount, chosen.size, failures))
                        }
                    }
                )
            }
    }

    /**
     * Adds one of the current owner's campsites to a shared lottery in its own transaction.
     * Does nothing if this owner already added the campsite.
     * A failed check throws JoinCheckFailed, saying whether it applies to the whole lottery.
     *
     * @param uid The current owner's user ID
     * @param lotteryId The shared lottery to add the campsite to
     * @param campsiteId The campsite to add
     * @param onSuccess is invoked once the campsite is in the lottery
     * @param onFailure is invoked with the error if the campsite was not added
     */
    private fun addOneCampsite(
        uid: String,
        lotteryId: String,
        campsiteId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val lotteryRef = lotteriesRef.document(lotteryId)
        val campsiteRef = campsitesRef.document(campsiteId)

        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef)
                .toObject(Lottery::class.java)
                ?: throw JoinCheckFailed("this lottery no longer exists", stopsJoin = true)

            val campsite = transaction.get(campsiteRef)
                .toObject(Campsite::class.java)

            val now = Timestamp.now()

            // These apply to the whole lottery, so the remaining campsites are not tried
            if (lottery.ownerId == uid) {
                throw JoinCheckFailed("you already run this lottery", stopsJoin = true)
            }

            if (!isAcceptingCampsites(lottery, now)) {
                throw JoinCheckFailed(
                    "this lottery is no longer accepting campsites from other owners",
                    stopsJoin = true
                )
            }

            // These apply to this campsite only, so the next campsite is still tried
            if (campsite == null || campsite.ownerId != uid) {
                throw JoinCheckFailed("you can only add your own campsites", stopsJoin = false)
            }

            // Already added by this owner, e.g. when retrying after a failure
            if (campsiteId in lottery.campsiteIds && campsiteId in lottery.campsitesAddedBy(uid)) {
                return@runTransaction true
            }

            if (campsiteId in lottery.campsiteIds) {
                throw JoinCheckFailed("already in this lottery", stopsJoin = false)
            }

            // Records the campsite under this owner in campsitesByOwner.
            val joined = lottery.withJoinedCampsites(uid, listOf(campsiteId))

            transaction.update(
                lotteryRef,
                mapOf(
                    "campsiteIds" to joined.campsiteIds,
                    "coOwnerIds" to joined.coOwnerIds,
                    "campsitesByOwner" to joined.campsitesByOwner,
                    "updatedAt" to now
                )
            )

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Turns a failure to add one campsite into the reason shown to the owner, and whether
     * it should stop the join. Uses the check that failed inside the transaction when there
     * is one; Firestore may wrap it, so its causes are searched too.
     * A rejection by the Firestore rules means the lottery changed meanwhile, and any other
     * error (such as no network) would also affect the rest, so both stop the join.
     *
     * @param error The error from adding the campsite
     * @return The reason to show and whether the join should stop
     */
    private fun joinFailureResult(error: Exception): CampsiteJoinResult.Failed {
        val failedCheck = generateSequence<Throwable>(error) { it.cause }
            .filterIsInstance<JoinCheckFailed>()
            .firstOrNull()

        if (failedCheck != null) {
            return CampsiteJoinResult.Failed(failedCheck.reason, failedCheck.stopsJoin)
        }

        val permissionDenied = generateSequence<Throwable>(error) { it.cause }
            .any {
                it is FirebaseFirestoreException &&
                        it.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
            }

        if (permissionDenied) {
            return CampsiteJoinResult.Failed(
                "the lottery changed or stopped accepting campsites, so refresh and try again",
                stopsJoin = true
            )
        }

        return CampsiteJoinResult.Failed(
            "could not be saved: ${error.message ?: "unknown error"}",
            stopsJoin = true
        )
    }

    /**
     * Removes the current co-owner and all of their campsites from a shared lottery.
     * Their campsites are the ones listed under their ID in campsitesByOwner.
     * Only allowed before winners are drawn, and the lottery must keep at least one campsite.
     * The lottery's creator cannot leave; they edit or cancel the lottery instead.
     *
     * @param lotteryId The shared lottery to leave
     * @param onSuccess is invoked once the co-owner and their campsites are removed
     * @param onFailure is invoked with the error if the co-owner could not leave
     */
    fun leaveSharedLottery(
        lotteryId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = FirebaseProvider.requireUid()
        val lotteryRef = lotteriesRef.document(lotteryId)

        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef)
                .toObject(Lottery::class.java) ?: throw lotteryMissing()

            check(uid in lottery.coOwnerIds) {
                "You have not added campsites to this lottery."
            }

            check(lottery.status == "open") {
                "The lottery has already been drawn."
            }

            // Removes only the campsites listed under this owner in campsitesByOwner.
            val left = lottery.withoutCoOwner(uid)

            check(left.campsiteIds.isNotEmpty()) {
                "The lottery must keep at least one campsite."
            }

            transaction.update(
                lotteryRef,
                mapOf(
                    "campsiteIds" to left.campsiteIds,
                    "coOwnerIds" to left.coOwnerIds,
                    "campsitesByOwner" to left.campsitesByOwner,
                    "updatedAt" to Timestamp.now()
                )
            )

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Returns lotteries accepting registrations for a campsite.
     */
    fun getActiveLotteriesForCampsite(
        campsiteId: String,
        onSuccess: (List<Lottery>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        readLotteries(
            query = lotteriesRef.whereArrayContains(
                "campsiteIds",
                campsiteId
            ),
            onSuccess = { lotteries ->
                val now = Timestamp.now()

                onSuccess(
                    lotteries.filter { isRegistrationOpen(it, now) }
                )
            },
            onFailure = onFailure
        )
    }

    /**
     * Returns a lottery's entries, ordered by join time.
     * Use entrantId with UserRepository to display entrant profiles.
     */
    fun getWaitlist(
        lotteryId: String,
        onSuccess: (List<LotteryEntry>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        lotteriesRef.document(lotteryId)
            .collection(Collections.ENTRIES)
            .get()
            .addOnSuccessListener {
                onSuccess(
                    it.toObjects(LotteryEntry::class.java)
                        .sortedBy { entry -> entry.joinedAt }
                )
            }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Returns a lottery's entries together with each entrant's profile,
     * ordered by join time, so owners can see who joined the waitlist.
     * Only the lottery's owner and co-owners can call this.
     * The profile is null when an entrant's profile no longer exists.
     *
     * @param lotteryId The lottery whose waitlist to read
     * @param onSuccess is invoked with the entrants, ordered by join time
     * @param onFailure is invoked with the error if the waitlist could not be read
     */
    fun getWaitlistEntrants(
        lotteryId: String,
        onSuccess: (List<WaitlistEntrant>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = FirebaseProvider.requireUid()

        getLottery(
            lotteryId = lotteryId,
            onSuccess = { lottery ->
                if (lottery == null) {
                    onFailure(lotteryMissing())
                    return@getLottery
                }

                if (!lottery.isHostedBy(uid)) {
                    onFailure(
                        IllegalStateException("Only the lottery's owners can view its waitlist.")
                    )
                    return@getLottery
                }

                getWaitlist(
                    lotteryId = lotteryId,
                    onSuccess = { entries ->
                        if (entries.isEmpty()) {
                            onSuccess(emptyList())
                            return@getWaitlist
                        }

                        // Entry IDs match the entrant's user ID.
                        val profileReads = entries.map { entry ->
                            db.collection(Collections.USERS)
                                .document(entry.entrantId.ifBlank { entry.id })
                                .get()
                        }

                        Tasks.whenAllSuccess<DocumentSnapshot>(profileReads)
                            .addOnSuccessListener { profiles ->
                                onSuccess(
                                    entries.mapIndexed { index, entry ->
                                        WaitlistEntrant(
                                            entry = entry,
                                            user = profiles[index].toObject(User::class.java)
                                        )
                                    }
                                )
                            }
                            .addOnFailureListener { onFailure(it) }
                    },
                    onFailure = onFailure
                )
            },
            onFailure = onFailure
        )
    }

    /**
     * Reads the current user's entry and result.
     * Returns null if the user has not joined.
     */
    fun getMyEntry(
        lotteryId: String,
        onSuccess: (LotteryEntry?) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        lotteriesRef.document(lotteryId)
            .collection(Collections.ENTRIES)
            .document(FirebaseProvider.requireUid())
            .get()
            .addOnSuccessListener {
                onSuccess(it.toObject(LotteryEntry::class.java))
            }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Joins during registration if waitlist capacity allows.
     * Using the user's ID prevents duplicate entries.
     */
    fun joinWaitlist(
        lotteryId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val uid = FirebaseProvider.requireUid()
        val lotteryRef = lotteriesRef.document(lotteryId)

        val entryRef = lotteryRef
            .collection(Collections.ENTRIES)
            .document(uid)

        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef)
                .toObject(Lottery::class.java) ?: throw lotteryMissing()

            val existingEntry = transaction.get(entryRef)
            val now = Timestamp.now()

            check(isRegistrationOpen(lottery, now)) {
                "Registration is not open."
            }

            if (!existingEntry.exists()) {
                val capacity = lottery.waitlistCapacity

                check(
                    capacity == null ||
                            lottery.entryCount < capacity
                ) {
                    "The waitlist is full."
                }

                transaction.set(
                    entryRef,
                    LotteryEntry(
                        entrantId = uid,
                        lotteryId = lotteryId,
                        status = "waiting",
                        joinedAt = now,
                        createdAt = now,
                        updatedAt = now
                    )
                )

                transaction.update(
                    lotteryRef,
                    mapOf(
                        "entryCount" to lottery.entryCount + 1,
                        "updatedAt" to now
                    )
                )
            }

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Removes the current user from an undrawn waitlist.
     */
    fun leaveWaitlist(
        lotteryId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val lotteryRef = lotteriesRef.document(lotteryId)

        val entryRef = lotteryRef
            .collection(Collections.ENTRIES)
            .document(FirebaseProvider.requireUid())

        db.runTransaction { transaction ->
            val lottery = transaction.get(lotteryRef)
                .toObject(Lottery::class.java)!!

            val entry = transaction.get(entryRef)

            check(lottery.status == "open") {
                "The lottery has already been drawn."
            }

            if (entry.exists()) {
                transaction.delete(entryRef)

                transaction.update(
                    lotteryRef,
                    mapOf(
                        "entryCount" to lottery.entryCount - 1,
                        "updatedAt" to Timestamp.now()
                    )
                )
            }

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }

    /**
     * Draws winners after registration closes.
     *
     * Saves entry results and win/loss notifications together.
     * Respects notification preferences and excludes removed profiles.
     * Repeated calls return the existing winners.
     */
    fun drawWinners(
        lotteryId: String,
        onSuccess: (List<String>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val lotteryRef = lotteriesRef.document(lotteryId)

        lotteryRef.collection(Collections.ENTRIES)
            .get()
            .addOnSuccessListener { snapshot ->
                val entryRefs = snapshot.documents
                    .map { it.reference }
                    .shuffled()

                db.runTransaction { transaction ->
                    val lottery = transaction.get(lotteryRef)
                        .toObject(Lottery::class.java) ?: throw lotteryMissing()

                    val entryResults = entryRefs.map {
                        transaction.get(it)
                            .toObject(LotteryEntry::class.java)
                    }

                    check(
                        entryResults.none { it == null } &&
                                entryResults.size.toLong() == lottery.entryCount
                    ) {
                        "The waitlist changed. Try the draw again."
                    }

                    val entries = entryResults.filterNotNull()

                    if (lottery.status == "drawn") {
                        entries.filter {
                            it.status in listOf(
                                "selected",
                                "booked",
                                "declined"
                            )
                        }.map { it.entrantId }
                    } else {
                        val now = Timestamp.now()

                        val closesAt = lottery.registrationClosesAt

                        check(
                            lottery.status == "open" &&
                                    closesAt != null &&
                                    now >= closesAt
                        ) {
                            "Registration has not ended."
                        }

                        // Read profiles before writing any results.
                        val users = entries.associate { entry ->
                            val userRef = db.collection(Collections.USERS)
                                .document(entry.entrantId)

                            entry.entrantId to transaction.get(userRef)
                                .toObject(User::class.java)
                        }

                        val eligibleEntries = entries.filter {
                            users[it.entrantId]?.status == "active"
                        }

                        val winnerCount = minOf(
                            lottery.winnerCount,
                            eligibleEntries.size.toLong()
                        ).toInt()

                        val winners = eligibleEntries
                            .take(winnerCount)
                            .map { it.entrantId }
                            .toSet()

                        entries.forEach { entry ->
                            val won = entry.entrantId in winners
                            val user = users[entry.entrantId]

                            val entryRef = lotteryRef
                                .collection(Collections.ENTRIES)
                                .document(entry.entrantId)

                            transaction.update(
                                entryRef,
                                mapOf(
                                    "status" to if (won) {
                                        "selected"
                                    } else {
                                        "not_selected"
                                    },
                                    "selectedAt" to if (won) now else null,
                                    "updatedAt" to now
                                )
                            )

                            if (
                                user != null &&
                                user.status == "active" &&
                                user.notificationsEnabled
                            ) {
                                val notificationRef = db
                                    .collection(Collections.NOTIFICATIONS)
                                    .document()

                                transaction.set(
                                    notificationRef,
                                    AppNotification(
                                        senderId = lottery.ownerId,
                                        recipientId = entry.entrantId,
                                        type = if (won) {
                                            "lottery_won"
                                        } else {
                                            "lottery_lost"
                                        },
                                        title = if (won) {
                                            "You won the lottery!"
                                        } else {
                                            "Lottery result"
                                        },
                                        body = if (won) {
                                            "You can reserve a stay from ${lottery.title}."
                                        } else {
                                            "You were not selected for ${lottery.title}."
                                        },
                                        lotteryId = lotteryId,
                                        deliveryStatus = "in_app",
                                        createdAt = now,
                                        updatedAt = now
                                    )
                                )
                            }
                        }

                        transaction.update(
                            lotteryRef,
                            mapOf(
                                "status" to "drawn",
                                "drawnAt" to now,
                                "updatedAt" to now
                            )
                        )

                        winners.toList()
                    }
                }
                    .addOnSuccessListener { onSuccess(it) }
                    .addOnFailureListener {
                        Log.w(TAG, "Draw failed for lottery $lotteryId", it)
                        onFailure(it)
                    }
            }
            .addOnFailureListener {
                Log.w(TAG, "Could not read the entries for lottery $lotteryId", it)
                onFailure(it)
            }
    }
    /**
     * Draws every one of the current owner's lotteries whose registration has closed
     * but which has not been drawn yet. Shared lotteries the owner co-hosts are included.
     *
     * Screens call this when they load so winners are drawn without the owner pressing anything.
     * Passes the IDs of the lotteries drawn by this call to onSuccess.
     * If any draw fails, the others still run and the first error is passed to onFailure.
     */
    fun drawDueLotteries(
        onSuccess: (List<String>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        getMyLotteries(
            onSuccess = { lotteries ->
                val now = Timestamp.now()

                val dueLotteries = lotteries.filter { lottery ->
                    val closesAt = lottery.registrationClosesAt
                    lottery.status == "open" && closesAt != null && now >= closesAt
                }

                if (dueLotteries.isEmpty()) {
                    onSuccess(emptyList())
                    return@getMyLotteries
                }

                val drawnIds = mutableListOf<String>()
                var remaining = dueLotteries.size
                var firstError: Exception? = null

                // Firebase listeners run on the main thread, so these counters are not shared
                // between threads.
                /** Counts one lottery as finished, and reports the result once all of them are. */
                fun finishOne() {
                    remaining -= 1

                    if (remaining == 0) {
                        val error = firstError

                        if (error != null) {
                            onFailure(error)
                        } else {
                            onSuccess(drawnIds)
                        }
                    }
                }

                dueLotteries.forEach { lottery ->
                    drawWinners(
                        lotteryId = lottery.id,
                        onSuccess = {
                            drawnIds.add(lottery.id)
                            finishOne()
                        },
                        onFailure = { error ->
                            if (firstError == null) {
                                firstError = error
                            }
                            finishOne()
                        }
                    )
                }
            },
            onFailure = onFailure
        )
    }
    /**
     * Declines an unused winning reservation opportunity.
     */
    fun decline(
        lotteryId: String,
        onSuccess: () -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        val entryRef = lotteriesRef.document(lotteryId)
            .collection(Collections.ENTRIES)
            .document(FirebaseProvider.requireUid())

        db.runTransaction { transaction ->
            val entry = transaction.get(entryRef)
                .toObject(LotteryEntry::class.java)
                ?: throw IllegalStateException("You have not joined this lottery.")

            check(entry.status == "selected") {
                "Only an unused winning opportunity can be declined."
            }

            val now = Timestamp.now()

            transaction.update(
                entryRef,
                mapOf(
                    "status" to "declined",
                    "respondedAt" to now,
                    "updatedAt" to now
                )
            )

            true
        }
            .addOnSuccessListener { onSuccess() }
            .addOnFailureListener { onFailure(it) }
    }
    /**
     * True while the lottery is open and the current time is inside its registration period.
     * A lottery missing either registration date is treated as not open, instead of crashing.
     */
    private fun isRegistrationOpen(lottery: Lottery, now: Timestamp): Boolean {
        val opensAt = lottery.registrationOpensAt ?: return false
        val closesAt = lottery.registrationClosesAt ?: return false
        return lottery.status == "open" && now >= opensAt && now < closesAt
    }

    /**
     * True while other owners may add campsites: the lottery is shared, still open,
     * and registration has not closed. A lottery with no closing time is treated as closed.
     *
     * @param lottery The lottery to check
     * @param now The current time
     * @return True if other owners can add campsites now
     */
    private fun isAcceptingCampsites(lottery: Lottery, now: Timestamp): Boolean {
        val closesAt = lottery.registrationClosesAt ?: return false
        return lottery.sharedWithOwners && lottery.status == "open" && now < closesAt
    }

    /** The error used when a lottery document a transaction needs has been deleted. */
    private fun lotteryMissing(): IllegalStateException {
        return IllegalStateException("This lottery no longer exists.")
    }
    private fun readLotteries(
        query: Query,
        onSuccess: (List<Lottery>) -> Unit,
        onFailure: (Exception) -> Unit
    ) {
        query.get()
            .addOnSuccessListener {
                onSuccess(it.toObjects(Lottery::class.java))
            }
            .addOnFailureListener { onFailure(it) }
    }

    private fun validateLottery(lottery: Lottery): String? {
        if (lottery.campsiteIds.isEmpty()) {
            return "Choose at least one campsite."
        }

        if (lottery.winnerCount < 1) {
            return "Choose at least one winner."
        }

        val capacity = lottery.waitlistCapacity

        if (capacity != null && capacity < 1) {
            return "Capacity must be positive or left unset."
        }

        val registrationStart = lottery.registrationOpensAt
            ?: return "Set the registration start time."

        val registrationEnd = lottery.registrationClosesAt
            ?: return "Set the registration end time."

        val bookingStart = lottery.bookingOpensAt
            ?: return "Set the booking start time."

        val bookingEnd = lottery.bookingClosesAt
            ?: return "Set the booking end time."

        if (registrationStart >= registrationEnd) {
            return "Registration must end after it starts."
        }

        if (bookingStart >= bookingEnd) {
            return "Booking must end after it starts."
        }

        if (bookingEnd <= registrationEnd) {
            return "Booking must remain open after registration ends."
        }

        if (
            lottery.stayStartDate.isBlank() ||
            lottery.stayEndDate.isBlank() ||
            lottery.stayStartDate >= lottery.stayEndDate
        ) {
            return "Set the stay dates using YYYY-MM-DD, with the end after the start."
        }

        return null
    }
}

/**
 * Thrown inside the transaction that adds one campsite to a shared lottery when a check fails.
 *
 * @property reason Why the campsite was not added, as a short lowercase phrase
 * @property stopsJoin True when the reason applies to the whole lottery, so the remaining
 * campsites are not tried
 */
private class JoinCheckFailed(
    val reason: String,
    val stopsJoin: Boolean
) : IllegalStateException(reason)
