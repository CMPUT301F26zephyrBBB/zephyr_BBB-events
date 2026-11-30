package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * A composable section on the Lottery Details screen where an owner writes a notification
 * and sends it to the entrants on the lottery's waitlist.
 * The title and message are checked with validateWaitlistNotification() before onSend is called.
 * When there are no entrants it explains that there is no one to notify.
 *
 * @param entrantCount The number of entrants on the waitlist
 * @param isSending True while sending, which disables the Send button
 * @param resultMessage A message about the last send, such as how many were notified, or null
 * @param errorMessage An error from sending, or null
 * @param resetKey Changing this clears the title and message, e.g. after a successful send
 * @param onSend is invoked with the trimmed title and message when the owner clicks Send
 */
@Composable
fun WaitlistNotificationSection(
    entrantCount: Int,
    isSending: Boolean,
    resultMessage: String?,
    errorMessage: String?,
    resetKey: Int,
    onSend: (String, String) -> Unit
) {
    var title by rememberSaveable(resetKey) {
        mutableStateOf("")
    }
    var body by rememberSaveable(resetKey) {
        mutableStateOf("")
    }
    var validationError by rememberSaveable(resetKey) {
        mutableStateOf<String?>(null)
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Notify waitlist")

        if (entrantCount == 0) {
            Text("No entrants to notify yet.")
            return@Column
        }

        Text("Sends an in-app notification to ${entrantCountText(entrantCount)}.")

        OutlinedTextField(
            value = title,
            onValueChange = { title = it.take(NOTIFICATION_TITLE_MAX_LENGTH) },
            label = { Text("Notification title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        OutlinedTextField(
            value = body,
            onValueChange = { body = it.take(NOTIFICATION_BODY_MAX_LENGTH) },
            label = { Text("Message") },
            supportingText = { Text("${body.length}/$NOTIFICATION_BODY_MAX_LENGTH") },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )

        val shownError = validationError ?: errorMessage

        if (!shownError.isNullOrBlank()) {
            Text(
                text = shownError,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (!resultMessage.isNullOrBlank()) {
            Text(resultMessage)
        }

        // Checks the notification, then hands it to the screen to send
        Button(
            onClick = {
                validationError = validateWaitlistNotification(title, body)

                if (validationError == null) {
                    onSend(title.trim(), body.trim())
                }
            },
            enabled = !isSending,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(if (isSending) "Sending..." else "Send Notification")
        }
    }
}
