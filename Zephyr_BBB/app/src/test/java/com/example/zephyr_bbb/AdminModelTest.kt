package com.example.zephyr_bbb

import com.example.zephyr_bbb.database.model.AppNotification
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.ImageRecord
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.model.User
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.example.zephyr_bbb.admin.stars
import com.example.zephyr_bbb.database.model.Rating
import com.example.zephyr_bbb.database.model.Review
import com.example.zephyr_bbb.admin.formatMessageTime
import com.example.zephyr_bbb.admin.groupConversations
import com.example.zephyr_bbb.admin.matchesSearch
import com.example.zephyr_bbb.database.model.OwnerMessage
import com.google.firebase.Timestamp

// unit tests for the models shown on the admin screens
class AdminModelTest {

    // new users should be active entrants
    @Test
    fun newUserIsActiveEntrantByDefault() {
        val user = User(id = "uid-faizaan")

        assertEquals(listOf("entrant"), user.roles)
        assertEquals("active", user.status)
        assertTrue(user.notificationsEnabled)
        assertNull(user.profileImageId)
    }

    // an admin can also be an owner and entrant
    @Test
    fun userCanHoldOwnerAndAdminRolesTogether() {
        val user = User(
            id = "uid-faizaan",
            name = "Faizaan Ruda",
            roles = listOf("entrant", "owner", "admin")
        )

        assertTrue("entrant" in user.roles)
        assertTrue("owner" in user.roles)
        assertTrue("admin" in user.roles)
    }

    // a plain entrant has no owner or admin role
    @Test
    fun entrantIsNotOwnerOrAdmin() {
        val user = User(id = "uid-faizaan", name = "Faizaan Ruda")

        assertFalse("owner" in user.roles)
        assertFalse("admin" in user.roles)
    }

    // removed profiles clear personal info but keep id and roles
    @Test
    fun removedProfileHasPersonalDetailsCleared() {
        val original = User(
            id = "uid-manroj",
            name = "Manroj Gill",
            email = "manroj.gill@ualberta.ca",
            phone = "780-555-0142",
            roles = listOf("entrant", "owner"),
            profileImageId = "img-profile-manroj"
        )

        val removed = original.copy(
            name = "",
            email = "",
            phone = "",
            profileImageId = null,
            notificationsEnabled = false,
            status = "removed"
        )

        assertEquals("uid-manroj", removed.id)
        assertEquals(listOf("entrant", "owner"), removed.roles)
        assertEquals("", removed.name)
        assertEquals("", removed.email)
        assertEquals("removed", removed.status)

        // original profile should not change
        assertEquals("Manroj Gill", original.name)
    }

    // new campsites start as drafts priced in CAD
    @Test
    fun newCampsiteStartsAsDraftInCad() {
        val campsite = Campsite(id = "site-two-jack")

        assertEquals("draft", campsite.status)
        assertEquals("CAD", campsite.currency)
        assertEquals(1L, campsite.maxOccupancy)
        assertNull(campsite.promoImageId)
    }

    // campsite keeps the details shown on the admin details screen
    @Test
    fun campsiteKeepsDetailsShownToAdmin() {
        val campsite = Campsite(
            id = "site-two-jack",
            ownerId = "uid-manroj",
            name = "Two Jack Lakeside Site 14",
            locationName = "Banff National Park, AB",
            maxOccupancy = 6,
            pricePerNightCents = 3850,
            status = "active"
        )

        assertEquals("Two Jack Lakeside Site 14", campsite.name)
        assertEquals("Banff National Park, AB", campsite.locationName)
        assertEquals(6L, campsite.maxOccupancy)
        assertEquals("active", campsite.status)
    }

    // prices are stored in cents
    @Test
    fun priceIsStoredInCents() {
        val campsite = Campsite(pricePerNightCents = 3850)

        assertEquals(3850L, campsite.pricePerNightCents)
    }

    // new images default to active profile jpegs
    @Test
    fun newImageIsActiveProfileJpeg() {
        val image = ImageRecord(id = "img-1")

        assertEquals("profile", image.targetType)
        assertEquals("image/jpeg", image.contentType)
        assertEquals("active", image.status)
    }

    // campsite images point at their campsite
    @Test
    fun campsiteImagePointsAtItsCampsite() {
        val image = ImageRecord(
            id = "img-campsite-two-jack",
            uploaderId = "uid-manroj",
            targetType = "campsite",
            targetId = "site-two-jack"
        )

        assertEquals("campsite", image.targetType)
        assertEquals("site-two-jack", image.targetId)
        assertEquals("uid-manroj", image.uploaderId)
    }

    // new notifications are pending and unread
    @Test
    fun newNotificationIsPendingAndUnread() {
        val notification = AppNotification(id = "notif-1")

        assertEquals("general", notification.type)
        assertEquals("pending", notification.deliveryStatus)
        assertNull(notification.readAt)
    }

    // notification keeps sender and recipient for the admin log
    @Test
    fun notificationKeepsSenderAndRecipient() {
        val notification = AppNotification(
            id = "notif-won",
            senderId = "uid-manroj",
            recipientId = "uid-faizaan",
            type = "lottery_won",
            title = "You won the Banff Long Weekend Draw!",
            body = "Book Two Jack Lakeside Site 14 before Aug 1.",
            deliveryStatus = "sent"
        )

        assertEquals("uid-manroj", notification.senderId)
        assertEquals("uid-faizaan", notification.recipientId)
        assertEquals("sent", notification.deliveryStatus)
    }

    // a lottery can offer more than one campsite
    @Test
    fun lotteryCanOfferSeveralCampsites() {
        val lottery = Lottery(
            id = "lottery-banff-august",
            title = "Banff Long Weekend Draw",
            campsiteIds = listOf("site-tunnel-mtn", "site-two-jack")
        )

        assertEquals(2, lottery.campsiteIds.size)
        assertTrue("site-two-jack" in lottery.campsiteIds)
    }

    // new lotteries start as drafts with one winner
    @Test
    fun newLotteryIsDraftWithOneWinner() {
        val lottery = Lottery(id = "lottery-1")

        assertEquals("draft", lottery.status)
        assertEquals(1L, lottery.winnerCount)
        assertEquals(0L, lottery.entryCount)
        assertNull(lottery.waitlistCapacity)
    }

    // new ratings default to one star
    @Test
    fun newRatingDefaultsToOneStar() {
        val rating = Rating(id = "uid-faizaan")

        assertEquals(1L, rating.score)
        assertEquals("", rating.reservationId)
        assertNull(rating.createdAt)
    }

    // rating keeps who rated and the score shown to the admin
    @Test
    fun ratingKeepsEntrantAndScore() {
        val rating = Rating(
            id = "uid-manroj",
            entrantId = "uid-manroj",
            score = 4
        )

        assertEquals("uid-manroj", rating.entrantId)
        assertEquals(4L, rating.score)
    }

    // new reviews start empty
    @Test
    fun newReviewStartsEmpty() {
        val review = Review(id = "uid-faizaan")

        assertEquals("", review.text)
        assertEquals("", review.entrantId)
        assertNull(review.createdAt)
    }

    // review keeps who wrote it and its text
    @Test
    fun reviewKeepsAuthorAndText() {
        val review = Review(
            id = "uid-manroj",
            entrantId = "uid-manroj",
            text = "Great lake view, very quiet at night."
        )

        assertEquals("uid-manroj", review.entrantId)
        assertEquals("Great lake view, very quiet at night.", review.text)
    }

    // stars shows filled stars for the score and empty for the rest
    // \u2605 is a filled star, \u2606 is an empty star
    @Test
    fun starsShowsScoreOutOfFive() {
        assertEquals("\u2605\u2605\u2605\u2606\u2606", stars(3))
        assertEquals("\u2605\u2605\u2605\u2605\u2605", stars(5))
    }

    // stars clamps scores outside 0 to 5
    @Test
    fun starsClampsOutOfRangeScores() {
        assertEquals("\u2605\u2605\u2605\u2605\u2605", stars(9))
        assertEquals("\u2606\u2606\u2606\u2606\u2606", stars(-2))
    }

    // new messages start empty and unread
    @Test
    fun newMessageStartsEmptyAndUnread() {
        val message = OwnerMessage(id = "msg-1")

        assertEquals("", message.body)
        assertEquals("", message.reservationId)
        assertNull(message.readAt)
    }

    // message keeps who sent it, who got it and its reservation
    @Test
    fun messageKeepsSenderRecipientAndReservation() {
        val message = OwnerMessage(
            id = "msg-1",
            senderId = "uid-manroj",
            recipientId = "uid-faizaan",
            reservationId = "R-1042",
            body = "Your arrival time of 3 pm is confirmed."
        )

        assertEquals("uid-manroj", message.senderId)
        assertEquals("uid-faizaan", message.recipientId)
        assertEquals("R-1042", message.reservationId)
        assertEquals("Your arrival time of 3 pm is confirmed.", message.body)
    }

    // messages are grouped into one conversation per reservation
    @Test
    fun messagesAreGroupedByReservation() {
        val messages = listOf(
            OwnerMessage(
                id = "a",
                reservationId = "R-1",
                createdAt = Timestamp(1_790_000_100L, 0)
            ),
            OwnerMessage(
                id = "b",
                reservationId = "R-2",
                createdAt = Timestamp(1_790_000_200L, 0)
            ),
            OwnerMessage(
                id = "c",
                reservationId = "R-1",
                createdAt = Timestamp(1_790_000_300L, 0)
            )
        )

        val conversations = groupConversations(messages)

        assertEquals(2, conversations.size)
        assertEquals(2, conversations.first { it.reservationId == "R-1" }.messages.size)
    }

    // newest conversation first, messages inside it oldest first
    @Test
    fun conversationsAreNewestFirstAndMessagesOldestFirst() {
        val messages = listOf(
            OwnerMessage(
                id = "a",
                reservationId = "R-1",
                createdAt = Timestamp(1_790_000_100L, 0)
            ),
            OwnerMessage(
                id = "b",
                reservationId = "R-2",
                createdAt = Timestamp(1_790_000_200L, 0)
            ),
            OwnerMessage(
                id = "c",
                reservationId = "R-1",
                createdAt = Timestamp(1_790_000_300L, 0)
            )
        )

        val conversations = groupConversations(messages)

        assertEquals(listOf("R-1", "R-2"), conversations.map { it.reservationId })
        assertEquals(listOf("a", "c"), conversations[0].messages.map { it.id })
    }

    // no messages means no conversations
    @Test
    fun noMessagesMeansNoConversations() {
        assertTrue(groupConversations(emptyList()).isEmpty())
    }

    // a message with no time shows "No date"
    @Test
    fun messageWithoutTimeShowsNoDate() {
        assertEquals("No date", formatMessageTime(null))
    }

    // an empty search shows everything
    @Test
    fun blankSearchMatchesEverything() {
        assertTrue(matchesSearch("", "Faizaan Ruda"))
        assertTrue(matchesSearch("   ", "Manroj Gill"))
    }

    // search ignores capitals and extra spaces
    @Test
    fun searchIgnoresCaseAndSpaces() {
        assertTrue(matchesSearch("  faizaan ", "Faizaan Ruda"))
        assertTrue(matchesSearch("LOTTERY", "lottery_won"))
    }

    // search matches if any field has the text
    @Test
    fun searchMatchesAnyField() {
        assertTrue(
            matchesSearch(
                "manroj",
                "You won the Banff Long Weekend Draw!",
                "Faizaan Ruda",
                "Manroj Gill"
            )
        )
    }

    // search hides items where no field has the text
    @Test
    fun searchHidesNonMatchingItems() {
        assertFalse(
            matchesSearch(
                "tunnel",
                "Two Jack Lakeside Site 14",
                "Faizaan Ruda"
            )
        )
    }


}