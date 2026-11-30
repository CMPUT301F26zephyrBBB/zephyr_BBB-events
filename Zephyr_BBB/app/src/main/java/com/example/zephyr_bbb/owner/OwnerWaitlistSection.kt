package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.WaitlistEntrant

/**
 * A composable section on the Lottery Details screen that lists the entrants who joined the
 * lottery's waitlist, in the order they joined.
 * Each entrant shows their name, entry status and the date they joined.
 * A summary line counts the entrants by status.
 * It is placed inside the details screen's scrolling column, so it does not scroll by itself.
 *
 * @param entrants The entrants on the waitlist, ordered by join time
 * @param isLoading True while the waitlist is being loaded
 * @param errorMessage An error from loading the waitlist, or null
 */
@Composable
fun WaitlistEntrantsSection(
    entrants: List<WaitlistEntrant>,
    isLoading: Boolean,
    errorMessage: String?
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Waitlist entrants")

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (isLoading) {
            Text("Loading entrants...")
            return@Column
        }

        if (entrants.isEmpty()) {
            Text("No one has joined the waitlist yet.")
            return@Column
        }

        Text(waitlistStatusSummary(entrants))

        entrants.forEach { entrant ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Text(entrantDisplayName(entrant.user))
                Text(
                    "${entryStatusLabel(entrant.entry.status)} · Joined ${
                        formatJoinedDate(entrant.entry.joinedAt?.toDate())
                    }"
                )
                HorizontalDivider(
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}
