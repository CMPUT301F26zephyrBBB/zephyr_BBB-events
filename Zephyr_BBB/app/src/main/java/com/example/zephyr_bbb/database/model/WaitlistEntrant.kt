package com.example.zephyr_bbb.database.model

/**
 * Pairs one lottery entry with the profile of the entrant who made it,
 * so owner screens can show who joined the waitlist.
 * This is not stored in Firestore; LotteryRepository.getWaitlistEntrants builds it.
 *
 * @property entry The entrant's lottery entry and its status
 * @property user The entrant's profile, or null if the profile no longer exists
 */
data class WaitlistEntrant(
    val entry: LotteryEntry = LotteryEntry(),
    val user: User? = null
)
