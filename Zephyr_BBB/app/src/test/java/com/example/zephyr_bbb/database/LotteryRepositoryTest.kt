package com.example.zephyr_bbb.database

import android.util.Log
import com.example.zephyr_bbb.database.data.FirebaseProvider
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.LotteryEntry
import com.example.zephyr_bbb.database.model.User
import com.example.zephyr_bbb.database.model.WaitlistEntrant
import com.example.zephyr_bbb.database.repository.JoinCampsitesException
import com.example.zephyr_bbb.database.repository.LotteryRepository
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.OnSuccessListener
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.Timestamp
import com.google.firebase.firestore.*
import io.mockk.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.*

class LotteryRepositoryTest {

    private lateinit var db: FirebaseFirestore
    private lateinit var repository: LotteryRepository
    private lateinit var transaction: Transaction
    private lateinit var lotteriesRef: CollectionReference
    private lateinit var lotteryRef: DocumentReference
    private lateinit var entryRef: DocumentReference
    private lateinit var campsitesRef: CollectionReference
    private lateinit var validLottery: Lottery

    @Before
    fun setup() {
        mockkObject(FirebaseProvider)

        db = mockk(relaxed = true)
        transaction = mockk(relaxed = true)
        lotteriesRef = mockk(relaxed = true)
        lotteryRef = mockk(relaxed = true)
        entryRef = mockk(relaxed = true)
        campsitesRef = mockk(relaxed = true)

        every { FirebaseProvider.db } returns db
        every { FirebaseProvider.requireUid() } returns "test_user"

        // The repository logs failed joins and draws, which plain JVM tests cannot do
        mockkStatic(Log::class)
        every { Log.w(any<String>(), any<String>(), any<Throwable>()) } returns 0

        every {
            db.collection("lotteries")
        } returns lotteriesRef

        every {
            db.collection("campsites")
        } returns campsitesRef

        every {
            lotteriesRef.document("test_lottery")
        } returns lotteryRef

        every {
            lotteryRef.collection("entries")
                .document("test_user")
        } returns entryRef

        val now = Timestamp.now().seconds

        validLottery = Lottery(
            id = "test_lottery",
            ownerId = "test_user",
            title = "Summer Lottery",
            campsiteIds = listOf("test_campsite"),
            registrationOpensAt = Timestamp(now - 3600, 0),
            registrationClosesAt = Timestamp(now + 3600, 0),
            bookingOpensAt = Timestamp(now + 3600, 0),
            bookingClosesAt = Timestamp(now + 7200, 0),
            stayStartDate = "2027-07-01",
            stayEndDate = "2027-07-05",
            winnerCount = 2,
            waitlistCapacity = 10,
            entryCount = 3,
            status = "open"
        )

        repository = LotteryRepository()
    }

    @After
    fun cleanup() {
        unmockkObject(FirebaseProvider)
        unmockkStatic(Tasks::class)
        unmockkStatic(Log::class)
    }

    /**
     * Creates a task that has already succeeded.
     *
     * @param result The value passed to the task's success listener
     * @return A task that calls its success listener straight away
     */
    private fun <T> successfulTask(result: T): Task<T> {
        val task = mockk<Task<T>>(relaxed = true)

        every { task.addOnSuccessListener(any()) } answers {
            firstArg<OnSuccessListener<T>>().onSuccess(result)
            task
        }

        return task
    }

    /**
     * Creates a task that has already failed.
     *
     * @param error The error passed to the task's failure listener
     * @return A task that calls its failure listener straight away
     */
    private fun <T> failedTask(error: Exception): Task<T> {
        val task = mockk<Task<T>>(relaxed = true)

        every { task.addOnSuccessListener(any()) } returns task

        every { task.addOnFailureListener(any()) } answers {
            firstArg<OnFailureListener>().onFailure(error)
            task
        }

        return task
    }

    /**
     * Runs each transaction like Firestore: a thrown check fails the task instead of escaping.
     *
     * @param lottery The lottery the transaction reads
     */
    private fun mockReportingTransaction(lottery: Lottery) {
        every {
            transaction.get(lotteryRef)
                .toObject(Lottery::class.java)
        } returns lottery

        every {
            db.runTransaction<Any>(any())
        } answers {
            try {
                successfulTask(
                    firstArg<Transaction.Function<Any>>().apply(transaction)
                )
            } catch (error: Exception) {
                failedTask(error)
            }
        }
    }

    /**
     * Stubs a campsite read inside the join transaction, and its name for the error message.
     *
     * @param id The campsite's ID
     * @param ownerId The campsite's owner
     * @param name The campsite's name
     * @return The snapshot the repository reads the campsite's name from
     */
    private fun mockCampsite(id: String, ownerId: String, name: String): DocumentSnapshot {
        val campsiteRef = mockk<DocumentReference>(relaxed = true)
        val nameSnapshot = mockk<DocumentSnapshot>(relaxed = true)

        every { campsitesRef.document(id) } returns campsiteRef

        every {
            transaction.get(campsiteRef)
                .toObject(Campsite::class.java)
        } returns Campsite(id = id, ownerId = ownerId, name = name)

        every { nameSnapshot.id } returns id
        every { nameSnapshot.getString("name") } returns name

        return nameSnapshot
    }

    /**
     * Returns the campsite names read before joining.
     *
     * @param snapshots The campsite snapshots holding each campsite's name
     */
    private fun mockCampsiteNames(snapshots: List<DocumentSnapshot>) {
        mockkStatic(Tasks::class)

        val namesTask = mockk<Task<List<DocumentSnapshot>>>(relaxed = true)

        every { namesTask.isSuccessful } returns true
        every { namesTask.result } returns snapshots

        every { namesTask.addOnCompleteListener(any()) } answers {
            firstArg<OnCompleteListener<List<DocumentSnapshot>>>().onComplete(namesTask)
            namesTask
        }

        every {
            Tasks.whenAllSuccess<DocumentSnapshot>(any<Collection<Task<*>>>())
        } returns namesTask
    }

    private val sharedLottery by lazy {
        validLottery.copy(
            ownerId = "owner_a",
            campsiteIds = listOf("a1"),
            campsitesByOwner = mapOf("owner_a" to listOf("a1")),
            sharedWithOwners = true
        )
    }

    private fun mockTransaction(
        lottery: Lottery = validLottery,
        entryExists: Boolean = false
    ) {
        every {
            transaction.get(lotteryRef)
                .toObject(Lottery::class.java)
        } returns lottery

        every {
            transaction.get(entryRef).exists()
        } returns entryExists

        val task = mockk<Task<Boolean>>(relaxed = true)

        every {
            db.runTransaction<Boolean>(any())
        } answers {
            firstArg<Transaction.Function<Boolean>>()
                .apply(transaction)
            task
        }
    }

    private fun assertInvalidLottery(
        lottery: Lottery,
        expectedMessage: String
    ) {
        var error: Exception? = null

        repository.createLottery(
            lottery,
            { fail("Invalid lottery was accepted") },
            { error = it }
        )

        assertTrue(error is IllegalArgumentException)
        assertEquals(expectedMessage, error?.message)

        verify(exactly = 0) {
            lotteriesRef.add(any())
        }
    }

    // Lottery must include at least one campsite
    @Test
    fun testLotteryRequiresCampsite() {
        assertInvalidLottery(
            validLottery.copy(campsiteIds = emptyList()),
            "Choose at least one campsite."
        )
    }

    // Registration must have a valid start and end time
    @Test
    fun testInvalidRegistrationPeriodRejected() {
        assertInvalidLottery(
            validLottery.copy(
                registrationClosesAt =
                    validLottery.registrationOpensAt
            ),
            "Registration must end after it starts."
        )
    }

    // New lotteries have the correct owner and initial state
    @Test
    fun testCreateLotterySetsCorrectDefaults() {
        every {
            lotteriesRef.add(any())
        } returns mockk<Task<DocumentReference>>(relaxed = true)

        repository.createLottery(
            validLottery.copy(
                ownerId = "different_user",
                status = "drawn",
                entryCount = 20
            ),
            {},
            { throw it }
        )

        verify(exactly = 1) {
            lotteriesRef.add(
                match<Lottery> {
                    it.ownerId == "test_user" &&
                            it.status == "open" &&
                            it.entryCount == 0L &&
                            it.id == "" &&
                            it.drawnAt == null &&
                            it.createdAt != null
                }
            )
        }
    }

    // Owner can edit an open lottery without losing existing data
    @Test
    fun testOwnerCanEditOpenLottery() {
        mockTransaction()

        repository.updateLottery(
            validLottery.copy(
                title = "Updated Lottery",
                winnerCount = 4
            ),
            {},
            { throw it }
        )

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["title"] == "Updated Lottery" &&
                            it["winnerCount"] == 4L &&
                            !it.containsKey("entryCount") &&
                            !it.containsKey("createdAt") &&
                            !it.containsKey("ownerId") &&
                            !it.containsKey("status")
                }
            )
        }
    }

    // Users cannot edit another owner's lottery
    @Test
    fun testNonOwnerCannotEditLottery() {
        mockTransaction(
            validLottery.copy(ownerId = "different_owner")
        )

        val error = assertThrows(
            IllegalStateException::class.java
        ) {
            repository.updateLottery(validLottery, {}, {})
        }

        assertEquals(
            "Only the owner can edit this lottery.",
            error.message
        )

        verify(exactly = 0) {
            transaction.update(
                lotteryRef,
                any<Map<String, Any?>>()
            )
        }
    }

    // Completed lotteries cannot be edited
    @Test
    fun testDrawnLotteryCannotBeEdited() {
        mockTransaction(
            validLottery.copy(status = "drawn")
        )

        val error = assertThrows(
            IllegalStateException::class.java
        ) {
            repository.updateLottery(validLottery, {}, {})
        }

        assertEquals(
            "The lottery has already been drawn.",
            error.message
        )
    }

    // Joining creates a waitlist entry and increments the count
    @Test
    fun testJoinWaitlistCreatesEntryAndIncrementsCount() {
        mockTransaction()

        repository.joinWaitlist(
            "test_lottery",
            {},
            { throw it }
        )

        verify(exactly = 1) {
            transaction.set(
                entryRef,
                match<LotteryEntry> {
                    it.entrantId == "test_user" &&
                            it.lotteryId == "test_lottery" &&
                            it.status == "waiting"
                }
            )
        }

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["entryCount"] == 4L
                }
            )
        }
    }

    // Users cannot join the same waitlist twice
    @Test
    fun testDuplicateWaitlistEntryIsNotCreated() {
        mockTransaction(entryExists = true)

        repository.joinWaitlist(
            "test_lottery",
            {},
            { throw it }
        )

        verify(exactly = 0) {
            transaction.set(entryRef, any<LotteryEntry>())
        }

        verify(exactly = 0) {
            transaction.update(
                lotteryRef,
                any<Map<String, Any?>>()
            )
        }
    }

    // Full waitlists cannot accept additional entrants
    @Test
    fun testFullWaitlistRejectsNewEntrants() {
        mockTransaction(
            validLottery.copy(
                entryCount = 10,
                waitlistCapacity = 10
            )
        )

        val error = assertThrows(
            IllegalStateException::class.java
        ) {
            repository.joinWaitlist("test_lottery", {}, {})
        }

        assertEquals("The waitlist is full.", error.message)

        verify(exactly = 0) {
            transaction.set(entryRef, any<LotteryEntry>())
        }
    }

    // Leaving removes the waitlist entry and decrements the count
    @Test
    fun testLeaveWaitlistDeletesEntryAndDecrementsCount() {
        mockTransaction(entryExists = true)

        repository.leaveWaitlist(
            "test_lottery",
            {},
            { throw it }
        )

        verify(exactly = 1) {
            transaction.delete(entryRef)
        }

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["entryCount"] == 2L
                }
            )
        }
    }

    /** New lotteries list every campsite under the creator and start with no co-owners */
    @Test
    fun testCreateLotteryListsCampsitesUnderCreator() {
        every {
            lotteriesRef.add(any())
        } returns mockk<Task<DocumentReference>>(relaxed = true)

        repository.createLottery(
            validLottery.copy(coOwnerIds = listOf("someone_else")),
            {},
            { throw it }
        )

        verify(exactly = 1) {
            lotteriesRef.add(
                match<Lottery> {
                    it.campsiteIds == listOf("test_campsite") &&
                            it.campsitesByOwner == mapOf("test_user" to listOf("test_campsite")) &&
                            it.coOwnerIds.isEmpty()
                }
            )
        }
    }

    /** Editing a shared lottery changes the creator's campsites and keeps the co-owners' */
    @Test
    fun testEditKeepsCoOwnerCampsites() {
        mockTransaction(
            validLottery.copy(
                campsiteIds = listOf("test_campsite", "b1"),
                coOwnerIds = listOf("owner_b"),
                campsitesByOwner = mapOf(
                    "test_user" to listOf("test_campsite"),
                    "owner_b" to listOf("b1")
                )
            )
        )

        repository.updateLottery(
            validLottery.copy(campsiteIds = listOf("test_campsite", "a2")),
            {},
            { throw it }
        )

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["campsiteIds"] == listOf("test_campsite", "a2", "b1") &&
                            it["campsitesByOwner"] == mapOf(
                        "test_user" to listOf("test_campsite", "a2"),
                        "owner_b" to listOf("b1")
                    ) &&
                            !it.containsKey("coOwnerIds")
                }
            )
        }
    }

    /** Joining adds the owner's campsite under their ID and makes them a co-owner */
    @Test
    fun testJoinSharedLotteryAddsOwnCampsite() {
        mockReportingTransaction(sharedLottery)
        mockCampsiteNames(listOf(mockCampsite("t1", "test_user", "Tamarack")))

        var joined = false

        repository.joinSharedLottery(
            "test_lottery",
            listOf("t1"),
            { joined = true },
            { throw it }
        )

        assertTrue(joined)

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["campsiteIds"] == listOf("a1", "t1") &&
                            it["coOwnerIds"] == listOf("test_user") &&
                            it["campsitesByOwner"] == mapOf(
                        "owner_a" to listOf("a1"),
                        "test_user" to listOf("t1")
                    )
                }
            )
        }
    }

    /** A campsite that is not the owner's is reported, and the next campsite is still added */
    @Test
    fun testJoinContinuesAfterCampsiteFailure() {
        mockReportingTransaction(sharedLottery)
        mockCampsiteNames(
            listOf(
                mockCampsite("c1", "owner_c", "Cedar Flats"),
                mockCampsite("t1", "test_user", "Tamarack")
            )
        )

        var error: Exception? = null

        repository.joinSharedLottery(
            "test_lottery",
            listOf("c1", "t1"),
            { fail("The join should report the refused campsite.") },
            { error = it }
        )

        val joinError = error as JoinCampsitesException
        assertEquals(1, joinError.addedCount)
        assertEquals(listOf("c1"), joinError.failures.map { it.campsiteId })
        assertEquals(
            "Added 1 of 2 campsites. Not added: Cedar Flats (you can only add your own campsites).",
            joinError.message
        )

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["campsiteIds"] == listOf("a1", "t1")
                }
            )
        }
    }

    /** A failure that applies to the whole lottery stops the join without trying the rest */
    @Test
    fun testJoinStopsWhenRegistrationClosed() {
        val now = Timestamp.now().seconds
        mockReportingTransaction(
            sharedLottery.copy(registrationClosesAt = Timestamp(now - 60, 0))
        )
        mockCampsiteNames(
            listOf(
                mockCampsite("t1", "test_user", "Tamarack"),
                mockCampsite("t2", "test_user", "Spruce Hollow")
            )
        )

        var error: Exception? = null

        repository.joinSharedLottery(
            "test_lottery",
            listOf("t1", "t2"),
            { fail("A closed lottery should not accept campsites.") },
            { error = it }
        )

        val joinError = error as JoinCampsitesException
        assertEquals(0, joinError.addedCount)
        assertEquals(listOf("t1", "t2"), joinError.failures.map { it.campsiteId })
        assertTrue(
            joinError.failures.all {
                it.reason == "this lottery is no longer accepting campsites from other owners"
            }
        )

        verify(exactly = 1) {
            db.runTransaction<Any>(any())
        }

        verify(exactly = 0) {
            transaction.update(lotteryRef, any<Map<String, Any?>>())
        }
    }

    /** Choosing no campsites is rejected before anything is read */
    @Test
    fun testJoinRequiresCampsite() {
        var error: Exception? = null

        repository.joinSharedLottery("test_lottery", emptyList(), {}, { error = it })

        assertEquals("Choose at least one campsite.", error?.message)

        verify(exactly = 0) {
            db.runTransaction<Any>(any())
        }
    }

    /** Leaving removes only the co-owner's own campsites and their entry */
    @Test
    fun testLeaveSharedLotteryRemovesOnlyOwnCampsites() {
        mockTransaction(
            sharedLottery.copy(
                campsiteIds = listOf("a1", "t1"),
                coOwnerIds = listOf("test_user"),
                campsitesByOwner = mapOf(
                    "owner_a" to listOf("a1"),
                    "test_user" to listOf("t1")
                )
            )
        )

        repository.leaveSharedLottery("test_lottery", {}, { throw it })

        verify(exactly = 1) {
            transaction.update(
                lotteryRef,
                match<Map<String, Any?>> {
                    it["campsiteIds"] == listOf("a1") &&
                            it["coOwnerIds"] == emptyList<String>() &&
                            it["campsitesByOwner"] == mapOf("owner_a" to listOf("a1"))
                }
            )
        }
    }

    /** Only co-owners can leave a shared lottery */
    @Test
    fun testNonCoOwnerCannotLeave() {
        mockTransaction(sharedLottery)

        val error = assertThrows(IllegalStateException::class.java) {
            repository.leaveSharedLottery("test_lottery", {}, {})
        }

        assertEquals("You have not added campsites to this lottery.", error.message)
    }

    /** A shared lottery must keep at least one campsite */
    @Test
    fun testLeaveCannotEmptyLottery() {
        mockTransaction(
            sharedLottery.copy(
                campsiteIds = listOf("t1"),
                coOwnerIds = listOf("test_user"),
                campsitesByOwner = mapOf("owner_a" to emptyList(), "test_user" to listOf("t1"))
            )
        )

        val error = assertThrows(IllegalStateException::class.java) {
            repository.leaveSharedLottery("test_lottery", {}, {})
        }

        assertEquals("The lottery must keep at least one campsite.", error.message)
    }

    /** Only other owners' open, shared lotteries that are still taking campsites are listed */
    @Test
    fun testGetSharedLotteriesListsJoinableOnly() {
        val now = Timestamp.now().seconds
        val query = mockk<Query>(relaxed = true)
        val snapshot = mockk<QuerySnapshot>(relaxed = true)

        every { lotteriesRef.whereEqualTo("sharedWithOwners", true) } returns query
        every { query.get() } returns successfulTask(snapshot)

        every {
            snapshot.toObjects(Lottery::class.java)
        } returns listOf(
            sharedLottery.copy(id = "joinable"),
            sharedLottery.copy(id = "mine", ownerId = "test_user"),
            sharedLottery.copy(id = "joined", coOwnerIds = listOf("test_user")),
            sharedLottery.copy(id = "closed", registrationClosesAt = Timestamp(now - 60, 0)),
            sharedLottery.copy(id = "drawn", status = "drawn")
        )

        var result: List<Lottery>? = null

        repository.getSharedLotteries({ result = it }, { throw it })

        assertEquals(listOf("joinable"), result?.map { it.id })
    }

    /** My Lotteries includes lotteries the owner created and shared ones they co-host, once each */
    @Test
    fun testGetMyLotteriesIncludesCoHostedLotteries() {
        mockkStatic(Tasks::class)

        val owned = mockk<QuerySnapshot>(relaxed = true)
        val coOwned = mockk<QuerySnapshot>(relaxed = true)

        every { owned.toObjects(Lottery::class.java) } returns listOf(
            validLottery.copy(id = "created")
        )
        every { coOwned.toObjects(Lottery::class.java) } returns listOf(
            sharedLottery.copy(id = "co_hosted"),
            validLottery.copy(id = "created")
        )

        every {
            Tasks.whenAllSuccess<QuerySnapshot>(*anyVararg<Task<*>>())
        } returns successfulTask(listOf(owned, coOwned))

        var result: List<Lottery>? = null

        repository.getMyLotteries({ result = it }, { throw it })

        assertEquals(listOf("created", "co_hosted"), result?.map { it.id })

        verify(exactly = 1) {
            lotteriesRef.whereArrayContains("coOwnerIds", "test_user")
        }
    }

    /** Hosts see each entrant on the waitlist with their profile */
    @Test
    fun testGetWaitlistEntrantsPairsEntriesWithProfiles() {
        mockkStatic(Tasks::class)

        val lotterySnapshot = mockk<DocumentSnapshot>(relaxed = true)
        val entriesSnapshot = mockk<QuerySnapshot>(relaxed = true)
        val profile1 = mockk<DocumentSnapshot>(relaxed = true)
        val profile2 = mockk<DocumentSnapshot>(relaxed = true)

        every {
            lotterySnapshot.toObject(Lottery::class.java)
        } returns sharedLottery.copy(coOwnerIds = listOf("test_user"))

        every { lotteryRef.get() } returns successfulTask(lotterySnapshot)
        every { lotteryRef.collection("entries").get() } returns successfulTask(entriesSnapshot)

        every {
            entriesSnapshot.toObjects(LotteryEntry::class.java)
        } returns listOf(
            LotteryEntry(entrantId = "e1", status = "waiting"),
            LotteryEntry(entrantId = "e2", status = "selected")
        )

        every { profile1.toObject(User::class.java) } returns User(id = "e1", name = "Faizaan Ruda")
        every { profile2.toObject(User::class.java) } returns null

        every {
            Tasks.whenAllSuccess<DocumentSnapshot>(any<Collection<Task<*>>>())
        } returns successfulTask(listOf(profile1, profile2))

        var result: List<WaitlistEntrant>? = null

        repository.getWaitlistEntrants("test_lottery", { result = it }, { throw it })

        assertEquals(listOf("e1", "e2"), result?.map { it.entry.entrantId })
        assertEquals("Faizaan Ruda", result?.get(0)?.user?.name)
        assertNull(result?.get(1)?.user)
    }

    /** Owners who do not host the lottery cannot see its waitlist */
    @Test
    fun testNonHostCannotViewWaitlist() {
        val lotterySnapshot = mockk<DocumentSnapshot>(relaxed = true)

        every { lotterySnapshot.toObject(Lottery::class.java) } returns sharedLottery
        every { lotteryRef.get() } returns successfulTask(lotterySnapshot)

        var error: Exception? = null

        repository.getWaitlistEntrants("test_lottery", { fail("Waitlist should be hidden.") }, { error = it })

        assertEquals("Only the lottery's owners can view its waitlist.", error?.message)
    }
}
