package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.repository.CampsiteJoinFailure
import com.example.zephyr_bbb.database.repository.CampsiteJoinResult
import com.example.zephyr_bbb.database.repository.JoinCampsitesException
import com.example.zephyr_bbb.database.repository.joinCampsitesInOrder
import com.example.zephyr_bbb.database.repository.joinFailureMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Tests for SharedLotteryJoin.kt: adding several campsites to a shared lottery one write at a
 * time, and the message listing the ones that were not added. They run on the computer with
 * no emulator; a fake replaces the Firestore write for each campsite.
 * A campsite-specific failure is recorded and the rest are still tried.
 * A lottery-wide failure stops the join and records the untried campsites with its reason.
 * Failures with the same reason are listed together, in the order chosen.
 */
class SharedLotteryJoinTest {

    private val names = mapOf(
        "c1" to "Pine Creek A12",
        "c2" to "Willow Bend B04",
        "c3" to "Elk Ridge C07",
        "c4" to "Cedar Flats"
    )

    private val notYours = CampsiteJoinResult.Failed("you can only add your own campsites", stopsJoin = false)
    private val alreadyIn = CampsiteJoinResult.Failed("already in this lottery", stopsJoin = false)
    private val closed = CampsiteJoinResult.Failed("registration has closed", stopsJoin = true)

    /**
     * Runs joinCampsitesInOrder with a fake write that returns the given result per campsite.
     *
     * @param campsiteIds The campsites to add, in order
     * @param results The result for each campsite; campsites not listed are added
     * @param campsiteNames Campsite names keyed by ID
     * @return The campsites that were tried, the number added, and the failures
     */
    private fun runJoin(
        campsiteIds: List<String>,
        results: Map<String, CampsiteJoinResult>,
        campsiteNames: Map<String, String> = names
    ): Triple<List<String>, Int, List<CampsiteJoinFailure>> {
        val tried = mutableListOf<String>()
        var finished: Pair<Int, List<CampsiteJoinFailure>>? = null
        var finishCalls = 0

        joinCampsitesInOrder(
            campsiteIds = campsiteIds,
            campsiteNames = campsiteNames,
            addOne = { id, onResult ->
                tried += id
                onResult(results[id] ?: CampsiteJoinResult.Added)
            },
            onFinished = { added, failures ->
                finishCalls += 1
                finished = added to failures
            }
        )

        assertEquals("onFinished must be called exactly once", 1, finishCalls)
        return Triple(tried, finished!!.first, finished.second)
    }

    /**
     * Builds a failure record for the tests.
     *
     * @param id The campsite's ID
     * @param reason Why it was not added
     * @return The failure, using the campsite's test name
     */
    private fun failure(id: String, reason: String) = CampsiteJoinFailure(id, names.getValue(id), reason)

    /** Every campsite is tried in order and all are added. */
    @Test
    fun allCampsitesAdded() {
        val (tried, added, failures) = runJoin(listOf("c1", "c2", "c3"), emptyMap())

        assertEquals(listOf("c1", "c2", "c3"), tried)
        assertEquals(3, added)
        assertTrue(failures.isEmpty())
    }

    /** A campsite-specific failure is recorded and the following campsites are still tried. */
    @Test
    fun campsiteFailureKeepsGoing() {
        val (tried, added, failures) = runJoin(
            listOf("c1", "c2", "c3", "c4"),
            mapOf("c1" to notYours, "c3" to alreadyIn)
        )

        assertEquals(listOf("c1", "c2", "c3", "c4"), tried)
        assertEquals(2, added)
        assertEquals(
            listOf(
                failure("c1", "you can only add your own campsites"),
                failure("c3", "already in this lottery")
            ),
            failures
        )
    }

    /** A lottery-wide failure stops the join; it and the untried campsites share its reason. */
    @Test
    fun lotteryFailureStopsEarly() {
        val (tried, added, failures) = runJoin(
            listOf("c1", "c2", "c3", "c4"),
            mapOf("c2" to closed)
        )

        assertEquals(listOf("c1", "c2"), tried)
        assertEquals(1, added)
        assertEquals(
            listOf(
                failure("c2", "registration has closed"),
                failure("c3", "registration has closed"),
                failure("c4", "registration has closed")
            ),
            failures
        )
    }

    /** Campsite failures before a lottery-wide failure are all kept. */
    @Test
    fun campsiteFailuresThenLotteryFailure() {
        val (tried, added, failures) = runJoin(
            listOf("c1", "c2", "c3", "c4"),
            mapOf("c1" to notYours, "c3" to closed)
        )

        assertEquals(listOf("c1", "c2", "c3"), tried)
        assertEquals(1, added)
        assertEquals(listOf("c1", "c3", "c4"), failures.map { it.campsiteId })
    }

    /** A campsite whose name could not be read is shown by its ID. */
    @Test
    fun missingNameUsesId() {
        val (_, _, failures) = runJoin(listOf("zz"), mapOf("zz" to notYours), campsiteNames = emptyMap())
        assertEquals("zz", failures.single().campsiteName)
    }

    /** One chosen campsite that fails gives a short sentence naming it. */
    @Test
    fun messageForSingleCampsite() {
        assertEquals(
            "Pine Creek A12 was not added: you can only add your own campsites.",
            joinFailureMessage(0, 1, listOf(failure("c1", "you can only add your own campsites")))
        )
    }

    /** Some added: the count, then failures grouped by reason in the order chosen. */
    @Test
    fun messageForPartialJoinGroupsReasons() {
        val failures = listOf(
            failure("c3", "already in this lottery"),
            failure("c2", "registration has closed"),
            failure("c4", "registration has closed")
        )

        assertEquals(
            "Added 1 of 4 campsites. Not added: Elk Ridge C07 (already in this lottery); " +
                    "Willow Bend B04, Cedar Flats (registration has closed).",
            joinFailureMessage(1, 4, failures)
        )
    }

    /** None added out of several: says so, then lists every failure. */
    @Test
    fun messageForNothingAdded() {
        val failures = listOf(
            failure("c1", "you can only add your own campsites"),
            failure("c2", "you can only add your own campsites")
        )

        assertEquals(
            "No campsites were added. Not added: Pine Creek A12, Willow Bend B04 " +
                    "(you can only add your own campsites).",
            joinFailureMessage(0, 2, failures)
        )
    }

    /** The exception keeps the counts and failures, and its message matches joinFailureMessage. */
    @Test
    fun exceptionKeepsDetails() {
        val failures = listOf(failure("c2", "already in this lottery"))
        val error = JoinCampsitesException(1, 2, failures)

        assertEquals(1, error.addedCount)
        assertEquals(2, error.requestedCount)
        assertEquals(failures, error.failures)
        assertEquals(joinFailureMessage(1, 2, failures), error.message)
    }
}
