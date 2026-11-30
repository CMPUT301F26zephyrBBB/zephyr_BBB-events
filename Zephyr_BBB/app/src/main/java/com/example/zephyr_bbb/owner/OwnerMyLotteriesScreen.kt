package com.example.zephyr_bbb.owner

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.zephyr_bbb.database.model.Campsite
import com.example.zephyr_bbb.database.model.Lottery
import com.example.zephyr_bbb.database.repository.CampsiteRepository
import com.example.zephyr_bbb.database.repository.LotteryRepository
import com.example.zephyr_bbb.database.repository.JoinCampsitesException
import com.example.zephyr_bbb.database.repository.UserRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**Composable function that creates the screen seen by the owner when they click My Lotteries
* on the owner dashboard.
* Loads the owner's lotteries and campsites and shows them in a list, with a button to
* create a new lottery.
* Includes shared lotteries the owner added campsites to, and loads other owners'
* shared lotteries so the owner can add their own campsites for the same period.
* If some of the chosen campsites could not be added, the message lists each one and why.
* When at least one was added, the dialog closes, the message shows on the screen, and the
* lists reload to show what was added. When none were added, the dialog stays open with it.
 * @param onBackClick is invoked when the user clicks the back button
 * @param onCreateLotteryClick is invoked when the user clicks the Create Lottery button
 * @param onLotteryClick is invoked when the user clicks View Lottery on one of their lotteries
*/
@Composable
fun OwnerMyLotteriesScreen(
    onBackClick: () -> Unit,
    onCreateLotteryClick: () -> Unit = {},
    onLotteryClick: (Lottery) -> Unit = {}
) {
    val userRepository = remember {
        UserRepository()
    }
    val campsiteRepository = remember {
        CampsiteRepository()
    }
    val lotteryRepository = remember {
        LotteryRepository()
    }
    var lotteries by remember {
        mutableStateOf<List<Lottery>>(emptyList())
    }
    var campsiteNames by remember {
        mutableStateOf<Map<String, String>>(emptyMap())
    }
    // Shared lottery state
    var currentUserId by remember {
        mutableStateOf("")
    }
    var myCampsites by remember {
        mutableStateOf<List<Campsite>>(emptyList())
    }
    var sharedLotteries by remember {
        mutableStateOf<List<Lottery>>(emptyList())
    }
    var joiningLottery by remember {
        mutableStateOf<Lottery?>(null)
    }
    var joinError by remember {
        mutableStateOf<String?>(null)
    }
    var isJoining by remember {
        mutableStateOf(false)
    }
    var now by remember {
        mutableStateOf(Date())
    }
    var isLoading by remember {
        mutableStateOf(true)
    }
    var errorMessage by remember {
        mutableStateOf<String?>(null)
    }
    var reloadKey by remember {
        mutableIntStateOf(0)
    }
    LaunchedEffect(reloadKey) {
        // Looks up campsites that belong to other owners
        val loadOtherCampsiteNames: (List<Lottery>) -> Unit = { list ->
            campsiteRepository.getCampsitesByIds(
                campsiteIds = missingCampsiteIds(list, campsiteNames),
                onSuccess = { found ->
                    campsiteNames = campsiteNames + found.associate { it.id to it.name }
                },
                onFailure = { error ->
                    errorMessage = error.message
                }
            )
        }

        val loadLotteries = {
            lotteryRepository.getMyLotteries(
                onSuccess = { list ->
                    lotteries = list.sortedBy { it.registrationOpensAt }
                    now = Date()
                    isLoading = false
                    loadOtherCampsiteNames(list)
                },
                onFailure = { error ->
                    errorMessage = error.message
                    isLoading = false
                }
            )
        }

        try {
            userRepository.getOrCreateCurrentUser(
                onSuccess = { user ->
                    currentUserId = user.id

                    campsiteRepository.getMyCampsites(
                        onSuccess = { list ->
                            myCampsites = list
                            campsiteNames = campsiteNames + list.associate { it.id to it.name }
                        },
                        onFailure = { error ->
                            errorMessage = error.message
                        }
                    )

                    // Show the list straight away. The automatic draw below runs alongside it and
                    // must never hold the list up.
                    loadLotteries()

                    // Other owners' lotteries this owner can join
                    lotteryRepository.getSharedLotteries(
                        onSuccess = { list ->
                            sharedLotteries = list
                            loadOtherCampsiteNames(list)
                        },
                        onFailure = { error ->
                            errorMessage = error.message
                        }
                    )

                    lotteryRepository.drawDueLotteries(
                        onSuccess = { drawnIds ->
                            if (drawnIds.isNotEmpty()) {
                                loadLotteries()
                            }
                        },
                        onFailure = { error ->
                            errorMessage = "Automatic draw failed: ${error.message}"
                        }
                    )
                    // [/C08]
                },
                onFailure = { error ->
                    errorMessage = error.message
                    isLoading = false
                }
            )
        } catch (e: Exception) {
            errorMessage = e.message
            isLoading = false
        }
    }

    OwnerMyLotteriesContent(
        lotteries = lotteries,
        campsiteNames = campsiteNames,
        now = now,
        isLoading = isLoading,
        errorMessage = errorMessage,
        onBackClick = onBackClick,
        onCreateLotteryClick = onCreateLotteryClick,
        onLotteryClick = onLotteryClick,
        currentUserId = currentUserId,
        sharedLotteries = sharedLotteries,
        onJoinSharedLotteryClick = { lottery ->
            joinError = null
            joiningLottery = lottery
        }
    )

    // Picks which campsites to add to the shared lottery
    joiningLottery?.let { lottery ->
        JoinSharedLotteryDialog(
            lottery = lottery,
            campsites = joinableCampsites(myCampsites, lottery),
            isSubmitting = isJoining,
            errorMessage = joinError,
            onConfirm = { campsiteIds ->
                isJoining = true
                joinError = null

                try {
                    lotteryRepository.joinSharedLottery(
                        lotteryId = lottery.id,
                        campsiteIds = campsiteIds.toList(),
                        onSuccess = {
                            isJoining = false
                            joiningLottery = null
                            errorMessage = null
                            reloadKey += 1
                        },
                        onFailure = { error ->
                            isJoining = false

                            if (error is JoinCampsitesException && error.addedCount > 0) {
                                // Some campsites were added: close the dialog, explain on the
                                // screen, and reload so the lottery shows what was added
                                joiningLottery = null
                                errorMessage = error.message
                                reloadKey += 1
                            } else {
                                // Nothing was added: keep the dialog open with every reason
                                joinError = error.message ?: "Failed to add campsites"
                            }
                        }
                    )
                } catch (e: Exception) {
                    isJoining = false
                    joinError = e.message ?: "Failed to add campsites"
                }
            },
            onDismiss = {
                if (!isJoining) {
                    joiningLottery = null
                }
            }
        )
    }
}

/**Composable function that shows the list of an owner's lotteries.
* Each lottery shows its name, campsites and status, with a View Lottery button.
* A Create Lottery button sits at the bottom of the screen.
* Each lottery also shows its registration period.
* Shared lotteries show how they are shared. Below the owner's lotteries,
* other owners' shared lotteries are listed with an Add My Campsites button.
* @param lotteries The lotteries to list
* @param campsiteNames Campsite names keyed by campsite ID
* @param now The current time, used to work out each lottery's status
* @param isLoading True while the lotteries are being loaded
* @param errorMessage An error to show, or null
* @param onBackClick is invoked when the user clicks the back button
* @param onCreateLotteryClick is invoked when the user clicks the Create Lottery button
* @param onLotteryClick is invoked when the user clicks View
* @param currentUserId The signed-in user's ID, used to label shared lotteries
* @param sharedLotteries Other owners' shared lotteries that the owner can join
* @param onJoinSharedLotteryClick is invoked when the user clicks Add My Campsites on a shared lottery
*/
@Composable
fun OwnerMyLotteriesContent(
    lotteries: List<Lottery>,
    campsiteNames: Map<String, String>,
    now: Date,
    isLoading: Boolean,
    errorMessage: String?,
    onBackClick: () -> Unit,
    onCreateLotteryClick: () -> Unit,
    onLotteryClick: (Lottery) -> Unit,
    currentUserId: String = "",
    sharedLotteries: List<Lottery> = emptyList(),
    onJoinSharedLotteryClick: (Lottery) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(16.dp)
    ) {
        // Back Button
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Button(
                onClick = onBackClick
            ) {
                Text("<")
            }

            Text("My Lotteries")
        }

        val today = SimpleDateFormat("MMM d, yyyy", Locale.US).format(now)
        val countText = if (lotteries.size == 1) "1 lottery" else "${lotteries.size} lotteries"

        Text("As of $today · $countText")

        if (!errorMessage.isNullOrBlank()) {
            Text(
                text = errorMessage,
                color = MaterialTheme.colorScheme.error
            )
        }

        if (isLoading) {
            Text("Loading lotteries...")
        } else if (lotteries.isEmpty()) {
            Text("You have no lotteries yet.")
        }

        // Makes and shows all the lottery objects on the screen in a scrollable list
        LazyColumn(
            modifier = Modifier.weight(1f)
        ) {
            items(lotteries) { lottery ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val names = lottery.campsiteIds.mapNotNull { campsiteNames[it] }

                    Text(lottery.title)

                    if (names.isNotEmpty()) {
                        Text(names.joinToString(", "))
                    }

                    sharedLotteryLabel(lottery, currentUserId)?.let {
                        Text(it)
                    }

                    Text(
                        "Registration: ${
                            formatClosingRange(
                                lottery.registrationOpensAt?.toDate(),
                                lottery.registrationClosesAt?.toDate()
                            )
                        }"
                    )
                    Text(
                        "Status: ${
                            lotteryStatusLabel(
                                lottery.status,
                                lottery.registrationOpensAt?.toDate(),
                                lottery.registrationClosesAt?.toDate(),
                                now
                            )
                        }"
                    )
                    Button(
                        onClick = {
                            onLotteryClick(lottery)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("View Lottery")
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }

            // Other owners' lotteries that this owner can add campsites to
            if (sharedLotteries.isNotEmpty()) {
                item {
                    Column(
                        modifier = Modifier.padding(top = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Shared lotteries from other owners")
                        Text("Add your campsites to offer them in the same lottery period.")
                    }
                }

                items(sharedLotteries) { lottery ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val names = lottery.campsiteIds.mapNotNull { campsiteNames[it] }

                        Text(lottery.title)

                        if (names.isNotEmpty()) {
                            Text(names.joinToString(", "))
                        }
                        Text(
                            "Registration: ${
                                formatClosingRange(
                                    lottery.registrationOpensAt?.toDate(),
                                    lottery.registrationClosesAt?.toDate()
                                )
                            }"
                        )
                        Text("Stay: ${formatStayRange(lottery.stayStartDate, lottery.stayEndDate)}")
                        Button(
                            onClick = {
                                onJoinSharedLotteryClick(lottery)
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Add My Campsites")
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                }
            }
        }
        Button(
            onClick = onCreateLotteryClick,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Create Lottery")
        }
    }
}
