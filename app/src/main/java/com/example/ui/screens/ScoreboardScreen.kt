package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.PlayerEntity
import com.example.model.ActiveRoomSession
import com.example.model.DeliveryEvent
import com.example.model.LiveMatchState
import com.example.model.MatchStatus
import com.example.model.RoomRole
import com.example.ui.components.ActivePlayersCard
import com.example.ui.components.CompletionBanner
import com.example.ui.components.HeroScoreboardCard
import com.example.ui.components.LiveOversSheet
import com.example.ui.components.MatchSettingsSheet
import com.example.ui.components.MatchSetupSheet
import com.example.ui.components.OverTimelineStrip
import com.example.ui.components.SaveResetDialog
import com.example.ui.components.ScoringKeypad
import com.example.ui.components.SelectBatterSheet
import com.example.ui.components.SelectBowlerSheet
import com.example.ui.components.TargetChaseStrip
import com.example.ui.components.TargetSetupSheet
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@Composable
fun ScoreboardScreen(
    state: LiveMatchState,
    allPlayers: List<PlayerEntity>,
    savedMatchCount: Int,
    bannerDismissed: Boolean,
    promptBatterNonce: Int,
    promptBatterIsNonStriker: Boolean = false,
    promptBowlerAfterBatter: Boolean = false,
    promptBowlerNonce: Int,
    onConsumeBatterPrompt: () -> Unit = {},
    onConsumeBowlerPrompt: () -> Unit = {},
    showMatchSetup: Boolean = false,
    onOpenMatchSetup: () -> Unit = {},
    onDismissMatchSetup: () -> Unit = {},
    onStartMatchSetup: (title: String, totalOversLimit: Int?, battingTeam: String, trackPlayers: Boolean) -> Unit = { _, _, _, _ -> },
    snackbarHostState: SnackbarHostState,
    onDelivery: (DeliveryEvent) -> Unit,
    onUndo: () -> Unit,
    onSwapStrike: () -> Unit,
    onSelectStriker: (String) -> Unit,
    onSelectNonStriker: (String) -> Unit,
    onSelectBowler: (String) -> Unit,
    onAddPlayer: (name: String, team: String, onAdded: ((String) -> Unit)?) -> Unit,
    onToggleWideExtra: () -> Unit,
    onToggleNoBallExtra: () -> Unit,
    onToggleTrackPlayers: () -> Unit,
    onToggleKeepScreenOn: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onUpdateMatchSettings: (title: String, targetRuns: Int?, totalOversLimit: Int?) -> Unit,
    onClearTarget: () -> Unit,
    onSaveAndNew: () -> Unit,
    onStartSecondInnings: () -> Unit,
    onReturnToFirstInnings: () -> Unit = {},
    onResetOnly: () -> Unit,
    onDismissBanner: () -> Unit,
    onOpenTeams: () -> Unit,
    onOpenHistory: () -> Unit,
    roomSession: ActiveRoomSession = ActiveRoomSession(),
    onOpenRooms: () -> Unit = {},
    onShareScore: () -> Unit = {}
) {
    val c = PitchTheme.colors
    val isViewerOnly = roomSession.isConnected && !roomSession.canControl
    var showTargetSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showLiveOversSheet by remember { mutableStateOf(false) }
    var liveOversInitialTab by remember { mutableIntStateOf(0) }
    var showSaveResetDialog by remember { mutableStateOf(false) }
    var showStrikerPicker by remember { mutableStateOf(false) }
    var showNonStrikerPicker by remember { mutableStateOf(false) }
    var showBowlerPicker by remember { mutableStateOf(false) }
    var pendingBowlerAfterBatter by remember { mutableStateOf(false) }
    var eventPulseKey by remember { mutableIntStateOf(0) }

    val battingRoster = remember(allPlayers, state.battingTeam) {
        allPlayers.filter { it.team == state.battingTeam }
    }
    val bowlingRoster = remember(allPlayers, state.bowlingTeam) {
        allPlayers.filter { it.team == state.bowlingTeam }
    }

    // Automatically open Batter / Bowler picker on wicket or over completion in Player Mode (consume once!)
    LaunchedEffect(promptBatterNonce) {
        if (promptBatterNonce > 0) {
            if (state.trackPlayers && !state.isInningsComplete) {
                pendingBowlerAfterBatter = promptBowlerAfterBatter
                if (promptBatterIsNonStriker) {
                    showNonStrikerPicker = true
                } else {
                    showStrikerPicker = true
                }
            }
            onConsumeBatterPrompt()
        }
    }
    LaunchedEffect(promptBowlerNonce) {
        if (promptBowlerNonce > 0) {
            if (state.trackPlayers && !state.isInningsComplete) {
                showBowlerPicker = true
            }
            onConsumeBowlerPrompt()
        }
    }

    Scaffold(
        containerColor = c.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = c.heroGradientStart,
                    contentColor = PureWhite,
                    shape = RoundedCornerShape(14.dp)
                )
            }
        }
    ) { innerPadding ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            val compactLayout = state.trackPlayers || roomSession.isConnected || state.firstInnings != null || maxHeight < 780.dp
            val keypadHeight = when {
                maxHeight >= 880.dp -> 292.dp
                maxHeight >= 800.dp -> 268.dp
                maxHeight >= 740.dp -> 248.dp
                maxHeight >= 680.dp -> 232.dp
                else -> 218.dp
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                // Version 2 Broadcast Top Bar (fixed)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val isPreMatch = state.inningsNumber == 1 && state.deliveries.isEmpty() && state.firstInnings == null
                    Surface(
                        onClick = {
                            if (isPreMatch && !isViewerOnly) onOpenMatchSetup()
                            else showTargetSheet = true
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (state.targetRuns != null) c.fourSoft else c.surface,
                        border = BorderStroke(
                            1.dp,
                            if (state.targetRuns != null) c.fourStart.copy(alpha = 0.5f) else c.divider
                        ),
                        shadowElevation = if (c.isDark) 0.dp else 1.dp,
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .height(48.dp)
                            .testTag("match_title_target_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Flag,
                                contentDescription = stringResource(R.string.cd_set_target),
                                tint = if (state.targetRuns != null) c.fourInk else c.inkPrimary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = state.matchTitle,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (state.targetRuns != null) c.fourInk else c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(
                            onClick = onOpenRooms,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = if (roomSession.isConnected) c.fourSoft else c.surface,
                                contentColor = if (roomSession.isConnected) c.fourInk else c.inkPrimary
                            ),
                            modifier = Modifier.testTag("open_rooms_button")
                        ) {
                            if (roomSession.isConnected) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = c.fourStart)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Wifi,
                                        contentDescription = "Local Wi-Fi Rooms",
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = "Live Rooms",
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onToggleDarkMode,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = c.surface,
                                contentColor = c.inkPrimary
                            ),
                            modifier = Modifier.testTag("toggle_theme_button")
                        ) {
                            Icon(
                                imageVector = if (state.isDarkMode) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                                contentDescription = stringResource(R.string.cd_toggle_theme),
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        IconButton(
                            onClick = onOpenHistory,
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = c.surface,
                                contentColor = c.inkPrimary
                            ),
                            modifier = Modifier.testTag("open_history_button")
                        ) {
                            if (savedMatchCount > 0) {
                                BadgedBox(
                                    badge = {
                                        Badge(containerColor = c.fourStart, contentColor = PureWhite) {
                                            Text(
                                                text = if (savedMatchCount > 99) "99+" else "$savedMatchCount",
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.History,
                                        contentDescription = stringResource(R.string.cd_match_history),
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            } else {
                                Icon(
                                    imageVector = Icons.Filled.History,
                                    contentDescription = stringResource(R.string.cd_match_history),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = { showSettingsSheet = true },
                            colors = IconButtonDefaults.iconButtonColors(
                                containerColor = c.surface,
                                contentColor = c.inkPrimary
                            ),
                            modifier = Modifier.testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Settings,
                                contentDescription = "Match settings and turf rules",
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                // Scrollable Upper Scoreboard Zone (never squishes the keypad!)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(if (compactLayout) 4.dp else 6.dp)
                ) {
                    // Live Room Connected Banner
                    if (roomSession.isConnected) {
                        Surface(
                            onClick = onOpenRooms,
                            shape = RoundedCornerShape(12.dp),
                            color = if (isViewerOnly) c.extraSoft else c.fourSoft,
                            border = BorderStroke(
                                1.dp,
                                if (isViewerOnly) c.extraStart.copy(alpha = 0.5f) else c.fourStart.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("live_room_status_banner")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(if (isViewerOnly) c.extraStart else c.fourStart)
                                    )
                                    Text(
                                        text = buildString {
                                            append("WI-FI · ${roomSession.roomCode} · ")
                                            append(
                                                when {
                                                    roomSession.role == RoomRole.HOST -> "HOST"
                                                    roomSession.canControl -> "SCORER"
                                                    else -> "VIEWING LIVE"
                                                }
                                            )
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold),
                                        color = if (isViewerOnly) c.extraInk else c.fourInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = "Manage",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = if (isViewerOnly) c.extraInk else c.fourInk
                                )
                            }
                        }
                    }

                    // Broadcast Hero Scoreboard Card (tap anywhere for full scorecard)
                    HeroScoreboardCard(
                        state = state,
                        eventPulseKey = eventPulseKey,
                        compactMode = compactLayout,
                        onTapScorecard = {
                            liveOversInitialTab = 0
                            showLiveOversSheet = true
                        }
                    )

                    // Direct Home Screen Quick-Access Pills (Scorecard / Overs / Teams)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuickAccessChip(
                            label = "Scorecard",
                            icon = Icons.Filled.Assessment,
                            testTag = "home_scorecard_chip",
                            onClick = {
                                liveOversInitialTab = 0
                                showLiveOversSheet = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessChip(
                            label = if (state.oversList.isNotEmpty()) "Overs (${state.oversList.size})" else "Overs",
                            icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                            testTag = "home_overs_chip",
                            onClick = {
                                liveOversInitialTab = 1
                                showLiveOversSheet = true
                            },
                            modifier = Modifier.weight(1f)
                        )
                        QuickAccessChip(
                            label = "Teams",
                            icon = Icons.Filled.Groups,
                            testTag = "home_teams_chip",
                            onClick = onOpenTeams,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Active Batters & Bowler Card (only when Player Tracking Mode is ON!)
                    if (state.trackPlayers) {
                        ActivePlayersCard(
                            state = state,
                            onPickStriker = { showStrikerPicker = true },
                            onPickNonStriker = { showNonStrikerPicker = true },
                            onSwapStrike = onSwapStrike,
                            onPickBowler = { showBowlerPicker = true }
                        )
                    }

                    // Live Target Chase Strip (ONLY while match is LIVE so it never contradicts final result!)
                    if (state.targetRuns != null && state.matchStatus == MatchStatus.LIVE) {
                        TargetChaseStrip(state = state)
                    }

                    // Innings Complete Banner
                    CompletionBanner(
                        state = state,
                        visible = !bannerDismissed,
                        onSaveAndNew = onSaveAndNew,
                        onStartSecondInnings = onStartSecondInnings,
                        onKeepScoring = onDismissBanner
                    )

                    // Slim result pill if user dismissed the completion banner
                    if (state.isInningsComplete && bannerDismissed) {
                        Surface(
                            onClick = { showSaveResetDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            color = c.surfaceTonal,
                            border = BorderStroke(1.dp, c.divider),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.buildResultSummary(),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "Finish",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.fourInk
                                )
                            }
                        }
                    }

                    // Over Timeline Strip
                    OverTimelineStrip(
                        currentOver = state.currentOver,
                        previousOver = state.previousOver,
                        hasAnyBalls = state.deliveries.isNotEmpty(),
                        onTapOvers = {
                            liveOversInitialTab = 1
                            showLiveOversSheet = true
                        }
                    )
                }

                // Tactile 3D Scoring Keypad anchored cleanly at bottom (never squished!)
                if (isViewerOnly) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(keypadHeight)
                            .testTag("viewer_mode_card")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(18.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(c.extraSoft)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Visibility,
                                    contentDescription = null,
                                    tint = c.extraInk,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "Live Viewer Mode",
                                style = MaterialTheme.typography.titleLarge,
                                color = c.inkPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Watching ${roomSession.hostName}'s room (${roomSession.roomCode}). Ask the host to enable scoring control for you.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkMuted
                            )
                            if (roomSession.lastUpdatedByName.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Last updated by ${roomSession.lastUpdatedByName}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.fourInk
                                )
                            }
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = onShareScore,
                                    colors = ButtonDefaults.buttonColors(containerColor = c.fourStart, contentColor = PureWhite),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share", style = MaterialTheme.typography.labelLarge)
                                }
                                OutlinedButton(
                                    onClick = onOpenRooms,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                ) {
                                    Text("Room Info", style = MaterialTheme.typography.labelLarge, color = c.inkPrimary)
                                }
                            }
                        }
                    }
                } else {
                    ScoringKeypad(
                        lastRecord = state.lastRecord,
                        wideAddsExtra = state.wideAddsExtra,
                        noBallAddsExtra = state.noBallAddsExtra,
                        isInningsComplete = state.isInningsComplete,
                        onDelivery = { delivery ->
                            eventPulseKey++
                            onDelivery(delivery)
                        },
                        onUndo = onUndo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(keypadHeight)
                            .padding(bottom = 2.dp)
                    )
                }
            }
        }
    }

    if (showMatchSetup && !isViewerOnly && state.inningsNumber == 1 && state.deliveries.isEmpty() && state.firstInnings == null) {
        MatchSetupSheet(
            state = state,
            onStartMatch = onStartMatchSetup,
            onOpenTeams = onOpenTeams,
            onDismiss = onDismissMatchSetup
        )
    }

    if (showSettingsSheet) {
        MatchSettingsSheet(
            state = state,
            playersCount = allPlayers.size,
            onDismiss = { showSettingsSheet = false },
            onToggleWideExtra = onToggleWideExtra,
            onToggleNoBallExtra = onToggleNoBallExtra,
            onToggleTrackPlayers = onToggleTrackPlayers,
            onToggleDarkMode = onToggleDarkMode,
            onToggleScreenOn = onToggleKeepScreenOn,
            onOpenTeams = onOpenTeams,
            onOpenRooms = onOpenRooms,
            onShareScore = onShareScore,
            onOpenTargetSetup = { showTargetSheet = true },
            onOpenLiveOvers = {
                liveOversInitialTab = 0
                showLiveOversSheet = true
            },
            onStartSecondInnings = onStartSecondInnings,
            onReturnToFirstInnings = onReturnToFirstInnings,
            onOpenSaveReset = { showSaveResetDialog = true }
        )
    }

    if (showTargetSheet) {
        TargetSetupSheet(
            currentTitle = state.matchTitle,
            currentTarget = state.targetRuns,
            currentOversLimit = state.totalOversLimit,
            isTargetLocked = state.isSecondInnings,
            onDismiss = { showTargetSheet = false },
            onApply = onUpdateMatchSettings,
            onClearTarget = onClearTarget
        )
    }

    if (showLiveOversSheet) {
        LiveOversSheet(
            state = state,
            initialTab = liveOversInitialTab,
            onDismiss = { showLiveOversSheet = false }
        )
    }

    if (showSaveResetDialog) {
        SaveResetDialog(
            state = state,
            onDismiss = { showSaveResetDialog = false },
            onSaveAndNew = onSaveAndNew,
            onStartSecondInnings = onStartSecondInnings,
            onReturnToFirstInnings = onReturnToFirstInnings,
            onResetWithoutSaving = onResetOnly
        )
    }

    if (showStrikerPicker) {
        SelectBatterSheet(
            title = if (state.lastEvent == DeliveryEvent.WICKET && state.strikerName.isBlank()) "Next Batter (Striker)" else "Select Striker",
            state = state,
            battingRoster = battingRoster,
            excludeName = state.nonStrikerName,
            onSelect = { name ->
                onSelectStriker(name)
                showStrikerPicker = false
                when {
                    state.nonStrikerName.isBlank() -> showNonStrikerPicker = true
                    pendingBowlerAfterBatter || state.bowlerName.isBlank() -> {
                        pendingBowlerAfterBatter = false
                        showBowlerPicker = true
                    }
                }
            },
            onAddAndSelect = { name ->
                onAddPlayer(name, state.battingTeam) { added ->
                    onSelectStriker(added)
                    showStrikerPicker = false
                    when {
                        state.nonStrikerName.isBlank() -> showNonStrikerPicker = true
                        pendingBowlerAfterBatter || state.bowlerName.isBlank() -> {
                            pendingBowlerAfterBatter = false
                            showBowlerPicker = true
                        }
                    }
                }
            },
            onDismiss = {
                showStrikerPicker = false
                if (!showNonStrikerPicker && !showBowlerPicker) {
                    pendingBowlerAfterBatter = false
                }
            }
        )
    }

    if (showNonStrikerPicker) {
        SelectBatterSheet(
            title = if (state.lastEvent == DeliveryEvent.WICKET && state.nonStrikerName.isBlank()) "Next Batter (End of Over)" else "Select Non-Striker",
            state = state,
            battingRoster = battingRoster,
            excludeName = state.strikerName,
            onSelect = { name ->
                onSelectNonStriker(name)
                showNonStrikerPicker = false
                when {
                    state.strikerName.isBlank() -> showStrikerPicker = true
                    pendingBowlerAfterBatter || state.bowlerName.isBlank() -> {
                        pendingBowlerAfterBatter = false
                        showBowlerPicker = true
                    }
                }
            },
            onAddAndSelect = { name ->
                onAddPlayer(name, state.battingTeam) { added ->
                    onSelectNonStriker(added)
                    showNonStrikerPicker = false
                    when {
                        state.strikerName.isBlank() -> showStrikerPicker = true
                        pendingBowlerAfterBatter || state.bowlerName.isBlank() -> {
                            pendingBowlerAfterBatter = false
                            showBowlerPicker = true
                        }
                    }
                }
            },
            onDismiss = {
                showNonStrikerPicker = false
                if (!showStrikerPicker && !showBowlerPicker) {
                    pendingBowlerAfterBatter = false
                }
            }
        )
    }

    if (showBowlerPicker) {
        SelectBowlerSheet(
            state = state,
            bowlingRoster = bowlingRoster,
            onSelect = { name ->
                onSelectBowler(name)
                showBowlerPicker = false
                pendingBowlerAfterBatter = false
            },
            onAddAndSelect = { name ->
                onAddPlayer(name, state.bowlingTeam) { added ->
                    onSelectBowler(added)
                    showBowlerPicker = false
                    pendingBowlerAfterBatter = false
                }
            },
            onDismiss = { showBowlerPicker = false }
        )
    }
}

@Composable
private fun QuickAccessChip(
    label: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.fourInk,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
