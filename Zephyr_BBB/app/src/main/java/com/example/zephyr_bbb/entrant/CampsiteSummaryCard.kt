package com.example.zephyr_bbb.entrant

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.Campsite

// One card in the search results list (US 01.01.04), with the campsite's match score when the
// entrant has filtered (WOW factor: match score)
// Outstanding issues: none known.

/**
 * Shows the summary information of a campsite: name, location, maximum occupancy, rating and
 * whether it has an open lottery. When the entrant has filtered, it also shows how well the
 * campsite matches. US 01.01.04, WOW factor (match score).
 *
 * @param campsite the campsite to summarize
 * @param lotteryText line describing the campsite's lottery, for example "Lottery open · closes Oct 22"
 * @param onViewDetailsClick is invoked when the user clicks the view details button
 * @param matchText match score badge, for example "92% match", or null to hide it
 * @param amenityText line about the requested amenities, for example "Has 2 of 3 amenities",
 *   or null to hide it
 */
@Composable
fun CampsiteSummaryCard(
    campsite: Campsite,
    lotteryText: String,
    onViewDetailsClick: () -> Unit,
    matchText: String? = null,
    amenityText: String? = null
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = campsite.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (matchText != null) {
                    MatchBadge(matchText)
                }
            }
            Text(
                text = campsite.locationName,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Max ${campsite.maxOccupancy} guests · ${campsite.ratingSummary()}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (amenityText != null) {
                Text(
                    text = amenityText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = lotteryText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
            OutlinedButton(
                onClick = onViewDetailsClick,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
            ) {
                Text("View Details")
            }
        }
    }
}

/**
 * Small light green pill showing a campsite's match score.
 *
 * @param text the badge text, for example "92% match"
 */
@Composable
private fun MatchBadge(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .background(
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                shape = RoundedCornerShape(50)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}
