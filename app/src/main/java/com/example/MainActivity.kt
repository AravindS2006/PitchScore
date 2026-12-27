package com.example

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.MatchRepository
import com.example.data.PitchScoreDatabase
import com.example.model.RoomRole
import com.example.room.CloudRoomRepository
import com.example.room.LocalWifiNsdHelper
import com.example.room.ShareUtils
import com.example.ui.HapticCue
import com.example.ui.RoomViewModel
import com.example.ui.RoomViewModelFactory
import com.example.ui.ScoreboardEvent
import com.example.ui.ScoreboardViewModel
import com.example.ui.ScoreboardViewModelFactory
import com.example.ui.screens.MatchHistoryScreen
import com.example.ui.screens.RoomScreen
import com.example.ui.screens.ScoreboardScreen
import com.example.ui.screens.TeamsScreen
import com.example.ui.theme.PitchScoreTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private enum class AppScreen {
    SCOREBOARD,
    TEAMS,
    HISTORY,
    ROOMS
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )

        val database = PitchScoreDatabase.getInstance(applicationContext)
        val repository = MatchRepository(
            activeInningsDao = database.activeInningsDao(),
            playerDao = database.playerDao(),
            savedMatchDao = database.savedMatchDao()
        )
        val factory = ScoreboardViewModelFactory(repository)

        val cloudRoomRepo = CloudRoomRepository(applicationContext)
        val nsdHelper = LocalWifiNsdHelper(applicationContext)
        val roomFactory = RoomViewModelFactory(
            cloudRepository = cloudRoomRepo,
            nsdHelper = nsdHelper,
            fontBytesProvider = { key ->
                when (key) {
                    "bebas" -> runCatching {
                        applicationContext.resources.openRawResource(R.font.bebas_neue).use { it.readBytes() }
                    }.getOrNull()
                    else -> null
                }
            }
        )

        setContent {
            val viewModel: ScoreboardViewModel = viewModel(factory = factory)
            val roomViewModel: RoomViewModel = viewModel(factory = roomFactory)

            val liveState by viewModel.liveState.collectAsStateWithLifecycle()
            val allPlayers by viewModel.allPlayers.collectAsStateWithLifecycle()
            val roomPlayersOverlay by viewModel.roomPlayersOverlay.collectAsStateWithLifecycle()
            val savedMatches by viewModel.savedMatches.collectAsStateWithLifecycle()
            val bannerDismissed by viewModel.bannerDismissed.collectAsStateWithLifecycle()
            val needsMatchSetup by viewModel.needsMatchSetup.collectAsStateWithLifecycle()

            val roomSession by roomViewModel.roomSession.collectAsStateWithLifecycle()
            val currentUser by roomViewModel.currentUser.collectAsStateWithLifecycle()
            val myCloudRooms by roomViewModel.myCloudRooms.collectAsStateWithLifecycle()
            val discoveredWifiRooms by roomViewModel.discoveredWifiRooms.collectAsStateWithLifecycle()
            val localIpAddress by roomViewModel.localIpAddress.collectAsStateWithLifecycle()
            val roomIsBusy by roomViewModel.isBusy.collectAsStateWithLifecycle()

            val effectivePlayers = roomPlayersOverlay ?: allPlayers

            var currentScreen by rememberSaveable { mutableStateOf(AppScreen.SCOREBOARD) }
            var promptBatterNonce by remember { mutableIntStateOf(0) }
            var promptBatterIsNonStriker by remember { mutableStateOf(false) }
            var promptBowlerAfterBatter by remember { mutableStateOf(false) }
            var promptBowlerNonce by remember { mutableIntStateOf(0) }
            val snackbarHostState = remember { SnackbarHostState() }
            val haptics = LocalHapticFeedback.current

            // Wire bidirectional sync between ScoreboardViewModel and RoomViewModel
            LaunchedEffect(viewModel, roomViewModel) {
                viewModel.onLocalChange = { snapshot ->
                    roomViewModel.pushLocalChange(snapshot)
                }
            }

            LaunchedEffect(roomSession.isConnected, roomSession.canControl) {
                viewModel.isViewerMode = roomSession.isConnected && !roomSession.canControl
                if (!roomSession.isConnected) {
                    viewModel.clearRoomOverlay()
                }
            }

            LaunchedEffect(roomViewModel) {
                roomViewModel.incomingSnapshots.collect { snapshot ->
                    val session = roomViewModel.roomSession.value
                    val useOverlay = session.isConnected && session.role != RoomRole.HOST
                    viewModel.applyRemoteSnapshot(snapshot, keepLocalOverlay = useOverlay)
                }
            }

            LaunchedEffect(roomViewModel) {
                roomViewModel.statusMessage.collect { msg ->
                    launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(msg)
                    }
                }
            }

            LaunchedEffect(liveState.isDarkMode) {
                val style = if (liveState.isDarkMode) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }

            LaunchedEffect(liveState.keepScreenOn) {
                if (liveState.keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            LaunchedEffect(viewModel) {
                viewModel.events.collect { event ->
                    when (event) {
                        is ScoreboardEvent.Haptic -> {
                            launch {
                                when (event.cue) {
                                    HapticCue.LIGHT_TAP, HapticCue.UNDO -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    HapticCue.BOUNDARY, HapticCue.OVER_COMPLETE -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                    HapticCue.WICKET -> {
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                        delay(90)
                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            }
                        }
                        is ScoreboardEvent.SnackbarMessage -> {
                            launch {
                                snackbarHostState.currentSnackbarData?.dismiss()
                                snackbarHostState.showSnackbar(event.message)
                            }
                        }
                        is ScoreboardEvent.PromptNextBatter -> {
                            promptBatterIsNonStriker = event.isNonStrikerSlot
                            promptBowlerAfterBatter = event.promptBowlerAfter
                            promptBatterNonce++
                        }
                        ScoreboardEvent.PromptNextBowler -> promptBowlerNonce++
                    }
                }
            }

            PitchScoreTheme(darkTheme = liveState.isDarkMode) {
                Crossfade(
                    targetState = currentScreen,
                    label = "screen_crossfade"
                ) { screen ->
                    when (screen) {
                        AppScreen.SCOREBOARD -> {
                            ScoreboardScreen(
                                state = liveState,
                                allPlayers = effectivePlayers,
                                savedMatchCount = savedMatches.size,
                                bannerDismissed = bannerDismissed,
                                promptBatterNonce = promptBatterNonce,
                                promptBatterIsNonStriker = promptBatterIsNonStriker,
                                promptBowlerAfterBatter = promptBowlerAfterBatter,
                                promptBowlerNonce = promptBowlerNonce,
                                onConsumeBatterPrompt = {
                                    promptBatterNonce = 0
                                    promptBowlerAfterBatter = false
                                },
                                onConsumeBowlerPrompt = { promptBowlerNonce = 0 },
                                showMatchSetup = needsMatchSetup,
                                onOpenMatchSetup = viewModel::openMatchSetup,
                                onDismissMatchSetup = viewModel::dismissMatchSetup,
                                onStartMatchSetup = viewModel::startMatchSetup,
                                snackbarHostState = snackbarHostState,
                                onDelivery = viewModel::recordDelivery,
                                onUndo = viewModel::undoLastDelivery,
                                onSwapStrike = viewModel::swapStrike,
                                onSelectStriker = viewModel::selectStriker,
                                onSelectNonStriker = viewModel::selectNonStriker,
                                onSelectBowler = viewModel::selectBowler,
                                onAddPlayer = viewModel::addPlayer,
                                onToggleWideExtra = viewModel::toggleWideAddsExtra,
                                onToggleNoBallExtra = viewModel::toggleNoBallAddsExtra,
                                onToggleTrackPlayers = viewModel::toggleTrackPlayers,
                                onToggleKeepScreenOn = viewModel::toggleKeepScreenOn,
                                onToggleDarkMode = viewModel::toggleDarkMode,
                                onUpdateMatchSettings = viewModel::updateMatchSettings,
                                onClearTarget = viewModel::clearTarget,
                                onSaveAndNew = viewModel::saveAndStartNewMatch,
                                onStartSecondInnings = viewModel::startSecondInnings,
                                onReturnToFirstInnings = viewModel::returnToFirstInnings,
                                onResetOnly = viewModel::resetWithoutSaving,
                                onDismissBanner = viewModel::dismissCompletionBanner,
                                onOpenTeams = { currentScreen = AppScreen.TEAMS },
                                onOpenHistory = { currentScreen = AppScreen.HISTORY },
                                roomSession = roomSession,
                                onOpenRooms = { currentScreen = AppScreen.ROOMS },
                                onShareScore = {
                                    val summary = ShareUtils.buildLiveScoreSummary(
                                        viewModel.liveState.value,
                                        roomViewModel.roomSession.value
                                    )
                                    ShareUtils.shareText(this@MainActivity, summary, "Share Live Score")
                                }
                            )
                        }
                        AppScreen.TEAMS -> {
                            TeamsScreen(
                                state = liveState,
                                allPlayers = allPlayers,
                                snackbarHostState = snackbarHostState,
                                onBack = { currentScreen = AppScreen.SCOREBOARD },
                                onToggleTrackPlayers = viewModel::toggleTrackPlayers,
                                onUpdateTeamConfig = viewModel::updateTeamConfig,
                                onSetBattingTeam = viewModel::setBattingTeam,
                                onAddPlayer = { name, team -> viewModel.addPlayer(name, team) },
                                onRenamePlayer = viewModel::renamePlayer,
                                onMovePlayerTeam = viewModel::movePlayerTeam,
                                onDeletePlayer = viewModel::deletePlayer
                            )
                        }
                        AppScreen.HISTORY -> {
                            MatchHistoryScreen(
                                matches = savedMatches,
                                onBack = { currentScreen = AppScreen.SCOREBOARD },
                                onDeleteMatch = viewModel::deleteSavedMatch
                            )
                        }
                        AppScreen.ROOMS -> {
                            RoomScreen(
                                liveState = liveState,
                                roomSession = roomSession,
                                currentUser = currentUser,
                                myCloudRooms = myCloudRooms,
                                discoveredWifiRooms = discoveredWifiRooms,
                                localIpAddress = localIpAddress,
                                isBusy = roomIsBusy,
                                snackbarHostState = snackbarHostState,
                                onBack = { currentScreen = AppScreen.SCOREBOARD },
                                onStartWifiDiscovery = roomViewModel::startWifiDiscovery,
                                onStopWifiDiscovery = roomViewModel::stopWifiDiscovery,
                                onCreateCloudRoom = {
                                    roomViewModel.createCloudRoom(viewModel.buildCurrentSnapshot())
                                },
                                onJoinCloudRoom = roomViewModel::joinCloudRoom,
                                onHostWifiRoom = { hostName ->
                                    roomViewModel.hostLocalWifiRoom(hostName, viewModel.buildCurrentSnapshot())
                                },
                                onJoinWifiAddress = roomViewModel::joinLocalWifiRoom,
                                onJoinDiscoveredWifiRoom = roomViewModel::joinDiscoveredWifiRoom,
                                onToggleOpenScoring = roomViewModel::toggleOpenScoring,
                                onSetMemberCanScore = roomViewModel::setMemberCanScore,
                                onLeaveOrEndRoom = roomViewModel::leaveOrEndRoom,
                                onPrepareSignOut = roomViewModel::prepareForSignOut,
                                onRefreshIp = roomViewModel::refreshLocalIp
                            )
                        }
                    }
                }
            }
        }
    }
}
