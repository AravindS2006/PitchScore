package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.model.ActiveRoomSession
import com.example.model.DiscoveredLocalRoom
import com.example.model.LiveMatchState
import com.example.model.RoomMemberInfo
import com.example.model.RoomRole
import com.example.model.RoomTransport
import com.example.room.CloudRoomSummary
import com.example.room.ShareUtils
import com.example.room.attemptSilentGoogleSignIn
import com.example.room.launchInteractiveGoogleSignIn
import com.example.room.signOutFromGoogle
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@Composable
fun RoomScreen(
    liveState: LiveMatchState,
    roomSession: ActiveRoomSession,
    currentUser: FirebaseUser?,
    myCloudRooms: List<CloudRoomSummary>,
    discoveredWifiRooms: List<DiscoveredLocalRoom>,
    localIpAddress: String?,
    isBusy: Boolean,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onStartWifiDiscovery: () -> Unit,
    onStopWifiDiscovery: () -> Unit,
    onCreateCloudRoom: () -> Unit,
    onJoinCloudRoom: (String) -> Unit,
    onHostWifiRoom: (hostName: String) -> Unit,
    onJoinWifiAddress: (address: String, playerName: String) -> Unit,
    onJoinDiscoveredWifiRoom: (DiscoveredLocalRoom, String) -> Unit,
    onToggleOpenScoring: () -> Unit,
    onSetMemberCanScore: (RoomMemberInfo, Boolean) -> Unit,
    onLeaveOrEndRoom: () -> Unit,
    onPrepareSignOut: suspend () -> Unit,
    onRefreshIp: () -> Unit
) {
    val c = PitchTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    // 0 = Online Cloud, 1 = Local Wi-Fi
    var selectedTab by rememberSaveable {
        mutableIntStateOf(if (roomSession.transport == RoomTransport.LOCAL_WIFI) 1 else 0)
    }
    var joinCodeInput by rememberSaveable { mutableStateOf("") }
    var wifiAddressInput by rememberSaveable { mutableStateOf("") }
    var playerDisplayName by rememberSaveable {
        mutableStateOf(currentUser?.displayName?.takeIf { it.isNotBlank() } ?: "Player")
    }
    var isSigningIn by remember { mutableStateOf(false) }

    LaunchedEffect(currentUser?.displayName) {
        val gName = currentUser?.displayName?.trim()
        if (!gName.isNullOrBlank() && playerDisplayName == "Player") {
            playerDisplayName = gName.take(32)
        }
    }

    BackHandler(onBack = onBack)

    // Attempt silent Google sign-in once when switching to Online Cloud tab
    LaunchedEffect(selectedTab) {
        if (selectedTab == 0 && currentUser == null) {
            attemptSilentGoogleSignIn(context, credentialManager, scope)
        }
        if (selectedTab == 1 && !roomSession.isConnected) {
            onStartWifiDiscovery()
        } else {
            onStopWifiDiscovery()
        }
    }

    DisposableEffect(Unit) {
        onDispose { onStopWifiDiscovery() }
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
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(c.background)
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("room_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to scoreboard",
                                tint = c.inkPrimary
                            )
                        }
                        Column {
                            Text(
                                text = "Live Rooms",
                                style = MaterialTheme.typography.titleLarge,
                                color = c.inkPrimary
                            )
                            Text(
                                text = "View & score together in real time",
                                style = MaterialTheme.typography.bodyMedium,
                                color = c.inkMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val summary = ShareUtils.buildLiveScoreSummary(liveState, roomSession)
                            ShareUtils.shareText(context, summary, "Share Live Score")
                        },
                        modifier = Modifier.testTag("room_share_score_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Share,
                            contentDescription = "Share live score summary",
                            tint = c.fourInk
                        )
                    }
                }

                // Active Connected Room Panel
                if (roomSession.isConnected) {
                    ActiveRoomCard(
                        session = roomSession,
                        liveState = liveState,
                        onCopyCode = {
                            val copyText = if (roomSession.transport == RoomTransport.LOCAL_WIFI) {
                                roomSession.localServerUrl.ifBlank { roomSession.roomCode }
                            } else roomSession.roomCode
                            ShareUtils.copyToClipboard(context, "PitchScore Room", copyText)
                            scope.launch { snackbarHostState.showSnackbar("Copied: $copyText") }
                        },
                        onShareInvite = {
                            val summary = ShareUtils.buildLiveScoreSummary(liveState, roomSession)
                            ShareUtils.shareText(context, summary, "Invite to Live Room")
                        },
                        onToggleOpenScoring = onToggleOpenScoring,
                        onSetMemberCanScore = onSetMemberCanScore,
                        onLeaveOrEnd = onLeaveOrEndRoom
                    )
                }

                // Mode Switcher Tabs: Online Cloud vs Local Wi-Fi
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = c.surfaceTonal,
                    border = BorderStroke(1.dp, c.divider),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ModeTabButton(
                            label = "Online Cloud",
                            icon = Icons.Filled.Cloud,
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            testTag = "room_tab_cloud",
                            modifier = Modifier.weight(1f)
                        )
                        ModeTabButton(
                            label = "Local Wi-Fi",
                            icon = Icons.Filled.Wifi,
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            testTag = "room_tab_wifi",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                if (selectedTab == 0) {
                    // ONLINE CLOUD ROOMS (Firebase Firestore — Free Spark Tier)
                    CloudRoomsSection(
                        currentUser = currentUser,
                        isSigningIn = isSigningIn,
                        isBusy = isBusy,
                        joinCodeInput = joinCodeInput,
                        onJoinCodeChange = { joinCodeInput = it.uppercase().take(10) },
                        myCloudRooms = myCloudRooms,
                        onGoogleSignIn = {
                            isSigningIn = true
                            launchInteractiveGoogleSignIn(
                                context = context,
                                credentialManager = credentialManager,
                                scope = scope,
                                onSuccess = {
                                    isSigningIn = false
                                    scope.launch { snackbarHostState.showSnackbar("Signed in!") }
                                },
                                onCancelled = { isSigningIn = false },
                                onError = { msg ->
                                    isSigningIn = false
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                }
                            )
                        },
                        onSignOut = {
                            signOutFromGoogle(
                                credentialManager = credentialManager,
                                scope = scope,
                                beforeSignOut = onPrepareSignOut,
                                onComplete = {
                                    scope.launch { snackbarHostState.showSnackbar("Signed out") }
                                }
                            )
                        },
                        onCreateRoom = onCreateCloudRoom,
                        onJoinRoom = { onJoinCloudRoom(joinCodeInput) },
                        onRejoinRoom = onJoinCloudRoom
                    )
                } else {
                    // LOCAL WI-FI / HOTSPOT ROOMS (Zero Login, Zero Internet)
                    LocalWifiRoomsSection(
                        playerName = playerDisplayName,
                        onPlayerNameChange = { playerDisplayName = it.take(24) },
                        wifiAddressInput = wifiAddressInput,
                        onWifiAddressChange = { wifiAddressInput = it },
                        localIpAddress = localIpAddress,
                        discoveredRooms = discoveredWifiRooms,
                        isBusy = isBusy,
                        onRefresh = {
                            onRefreshIp()
                            onStartWifiDiscovery()
                        },
                        onHostRoom = { onHostWifiRoom(playerDisplayName) },
                        onJoinByAddress = { onJoinWifiAddress(wifiAddressInput, playerDisplayName) },
                        onJoinDiscovered = { room -> onJoinDiscoveredWifiRoom(room, playerDisplayName) }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun ModeTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) c.surface else androidx.compose.ui.graphics.Color.Transparent,
        shadowElevation = if (selected && !c.isDark) 2.dp else 0.dp,
        modifier = modifier
            .height(48.dp)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) c.fourStart else c.inkMuted,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = if (selected) c.inkPrimary else c.inkMuted,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun ActiveRoomCard(
    session: ActiveRoomSession,
    liveState: LiveMatchState,
    onCopyCode: () -> Unit,
    onShareInvite: () -> Unit,
    onToggleOpenScoring: () -> Unit,
    onSetMemberCanScore: (RoomMemberInfo, Boolean) -> Unit,
    onLeaveOrEnd: () -> Unit
) {
    val c = PitchTheme.colors
    val isHost = session.role == RoomRole.HOST
    val roleLabel = when {
        session.role == RoomRole.HOST -> "HOST · CONTROLLER"
        session.canControl -> "CO-SCORER"
        else -> "VIEWER ONLY"
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = c.heroGradientStart,
        border = if (c.isDark) BorderStroke(1.dp, c.divider) else null,
        shadowElevation = if (c.isDark) 2.dp else 6.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("active_room_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(c.heroGradientStart, c.heroGradientMid, c.heroGradientEnd)
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(shape = RoundedCornerShape(99.dp), color = c.heroChipBg) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(c.heroAccent)
                        )
                        Text(
                            text = if (session.transport == RoomTransport.LOCAL_WIFI) "WI-FI LIVE" else "CLOUD LIVE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 0.8.sp
                            ),
                            color = c.heroInk
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(99.dp),
                    color = if (session.canControl) c.fourStart.copy(alpha = 0.25f) else c.extraStart.copy(alpha = 0.25f)
                ) {
                    Text(
                        text = roleLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = if (session.canControl) c.heroAccent else androidx.compose.ui.graphics.Color(0xFFFCD34D),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ROOM CODE",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
                        color = c.heroInkMuted
                    )
                    Text(
                        text = session.roomCode,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = BarlowCondensedFamily,
                            fontSize = 36.sp,
                            letterSpacing = 3.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = c.heroInk
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    IconButton(
                        onClick = onCopyCode,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(c.heroChipBg)
                            .testTag("copy_room_code_button")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy room code", tint = c.heroInk)
                    }
                    IconButton(
                        onClick = onShareInvite,
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(c.heroChipBg)
                            .testTag("share_room_invite_button")
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "Share room invite", tint = c.heroInk)
                    }
                }
            }

            if (session.transport == RoomTransport.LOCAL_WIFI && session.localServerUrl.isNotBlank()) {
                val ctx = LocalContext.current
                Surface(
                    onClick = onCopyCode,
                    shape = RoundedCornerShape(12.dp),
                    color = PureWhite.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = null,
                                tint = c.heroAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Browser live scorecard (tap to copy)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.heroInkMuted
                                )
                                Text(
                                    text = session.localServerUrl,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = c.heroInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(session.localServerUrl))
                                    )
                                }
                            },
                            modifier = Modifier.testTag("open_wifi_browser_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Language,
                                contentDescription = "Open live scoreboard in browser",
                                tint = c.heroAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Live VS & Player/Bowler Score Preview
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PureWhite.copy(alpha = 0.08f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    val first = liveState.firstInnings
                    if (first != null) {
                        Text(
                            text = "${first.teamName} ${first.totalRuns}/${first.wickets} (${first.oversFormatted})  vs  ${liveState.battingTeamName} ${liveState.totalRuns}/${liveState.wickets} (${liveState.oversFormatted})",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = c.heroInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else {
                        Text(
                            text = "${liveState.battingTeamName} ${liveState.totalRuns}/${liveState.wickets} (${liveState.oversFormatted}) · Host: ${session.hostName}",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = c.heroInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (liveState.trackPlayers) {
                        val stText = liveState.strikerStat?.let { "${it.name}* ${it.runs}(${it.balls})" } ?: "No striker"
                        val nsText = liveState.nonStrikerStat?.let { "${it.name} ${it.runs}(${it.balls})" } ?: "No non-striker"
                        Text(
                            text = "Bat: $stText  ·  $nsText",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.heroAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val bwText = liveState.bowlerStat?.let {
                            "${it.name} ${it.oversFormatted}-${it.runsConceded}-${it.wickets} (ECO ${it.economy})"
                        } ?: "No bowler selected"
                        Text(
                            text = "Bowl: $bwText",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.heroInkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Host Permissions Panel
            if (isHost) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = PureWhite.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Allow everyone to score",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.heroInk
                                )
                                Text(
                                    text = if (session.openScoring) "All joined players can control score" else "Only host & selected scorers",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.heroInkMuted
                                )
                            }
                            Switch(
                                checked = session.openScoring,
                                onCheckedChange = { onToggleOpenScoring() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PureWhite,
                                    checkedTrackColor = c.fourStart
                                ),
                                modifier = Modifier.testTag("room_open_scoring_switch")
                            )
                        }

                        if (session.members.size > 1) {
                            HorizontalDivider(color = PureWhite.copy(alpha = 0.14f))
                            Text(
                                text = "JOINED PLAYERS (${session.members.size})",
                                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                                color = c.heroInkMuted
                            )
                            session.members.filterNot { it.isHost }.forEach { member ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(
                                            imageVector = if (member.canScore) Icons.Filled.Groups else Icons.Filled.Visibility,
                                            contentDescription = null,
                                            tint = if (member.canScore) c.heroAccent else c.heroInkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = member.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = c.heroInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = if (member.canScore || session.openScoring) "Scorer" else "Viewer",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (member.canScore || session.openScoring) c.heroAccent else c.heroInkMuted
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Switch(
                                            checked = member.canScore || session.openScoring,
                                            enabled = !session.openScoring,
                                            onCheckedChange = { checked -> onSetMemberCanScore(member, checked) },
                                            colors = SwitchDefaults.colors(
                                                checkedThumbColor = PureWhite,
                                                checkedTrackColor = c.fourStart
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            OutlinedButton(
                onClick = onLeaveOrEnd,
                border = BorderStroke(1.dp, c.heroWicketInk.copy(alpha = 0.7f)),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("leave_end_room_button")
            ) {
                Text(
                    text = if (isHost) "End Room" else "Leave Room",
                    style = MaterialTheme.typography.labelLarge,
                    color = c.heroWicketInk
                )
            }
        }
    }
}

@Composable
private fun CloudRoomsSection(
    currentUser: FirebaseUser?,
    isSigningIn: Boolean,
    isBusy: Boolean,
    joinCodeInput: String,
    onJoinCodeChange: (String) -> Unit,
    myCloudRooms: List<CloudRoomSummary>,
    onGoogleSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onCreateRoom: () -> Unit,
    onJoinRoom: () -> Unit,
    onRejoinRoom: (String) -> Unit
) {
    val c = PitchTheme.colors

    if (currentUser == null) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.divider),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Filled.Cloud,
                    contentDescription = null,
                    tint = c.fourStart,
                    modifier = Modifier.size(36.dp)
                )
                Text(
                    text = "Online Cloud Rooms",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = c.inkPrimary
                )
                Text(
                    text = "Sign in with Google to create or join live cricket rooms over mobile data or Wi-Fi anywhere. Free tier included.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkMuted
                )
                Button(
                    onClick = onGoogleSignIn,
                    enabled = !isSigningIn,
                    colors = ButtonDefaults.buttonColors(containerColor = c.heroGradientStart, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("google_sign_in_button")
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = PureWhite, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Filled.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign in with Google", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        return
    }

    // Signed-in Header Card
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = currentUser.displayName ?: "Signed in",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = currentUser.email ?: "Google account",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(
                onClick = onSignOut,
                modifier = Modifier.testTag("google_sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign out",
                    tint = c.inkSecondary
                )
            }
        }
    }

    // Create / Join Card
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = onCreateRoom,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = c.fourStart, contentColor = PureWhite),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_cloud_room_button")
            ) {
                Text(
                    text = if (isBusy) "Creating…" else "Create Online Room from Current Match",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            HorizontalDivider(color = c.divider)

            Text(
                text = "Join by Room Code",
                style = MaterialTheme.typography.titleMedium,
                color = c.inkPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = joinCodeInput,
                    onValueChange = onJoinCodeChange,
                    label = { Text("Room Code") },
                    placeholder = { Text("e.g. AB12CD") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("join_cloud_code_input")
                )
                Button(
                    onClick = onJoinRoom,
                    enabled = !isBusy && joinCodeInput.length >= 4,
                    colors = ButtonDefaults.buttonColors(containerColor = c.sixStart, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("join_cloud_room_button")
                ) {
                    Text("Join", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    if (myCloudRooms.isNotEmpty()) {
        Text(
            text = "RECENT ONLINE ROOMS",
            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
            color = c.inkMuted,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp)
        )
        myCloudRooms.forEach { room ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surface,
                border = BorderStroke(1.dp, c.divider),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = room.active) { onRejoinRoom(room.roomCode) }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${room.matchTitle} · ${room.roomCode}",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${if (room.isHost) "Host" else "Member"} · ${if (room.active) "Active" else "Ended"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (room.active) c.fourInk else c.inkMuted
                        )
                    }
                    Text(
                        text = "${room.totalRuns}/${room.wickets} (${room.oversFormatted})",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = BarlowCondensedFamily,
                            fontSize = 20.sp
                        ),
                        color = c.inkPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalWifiRoomsSection(
    playerName: String,
    onPlayerNameChange: (String) -> Unit,
    wifiAddressInput: String,
    onWifiAddressChange: (String) -> Unit,
    localIpAddress: String?,
    discoveredRooms: List<DiscoveredLocalRoom>,
    isBusy: Boolean,
    onRefresh: () -> Unit,
    onHostRoom: () -> Unit,
    onJoinByAddress: () -> Unit,
    onJoinDiscovered: (DiscoveredLocalRoom) -> Unit
) {
    val c = PitchTheme.colors

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Filled.Wifi, contentDescription = null, tint = c.fourStart)
                Column {
                    Text(
                        text = "Same Wi-Fi or Hotspot",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = c.inkPrimary
                    )
                    Text(
                        text = "Zero internet or sign-in needed. Also works in any phone browser!",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.inkMuted
                    )
                }
            }

            OutlinedTextField(
                value = playerName,
                onValueChange = onPlayerNameChange,
                label = { Text("Your Name") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wifi_player_name_input")
            )

            Button(
                onClick = onHostRoom,
                enabled = !isBusy,
                colors = ButtonDefaults.buttonColors(containerColor = c.fourStart, contentColor = PureWhite),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("host_wifi_room_button")
            ) {
                Text(
                    text = if (isBusy) "Starting server…" else "Host Local Wi-Fi Room",
                    style = MaterialTheme.typography.labelLarge
                )
            }

            if (localIpAddress != null) {
                Text(
                    text = "This phone's Wi-Fi IP: $localIpAddress",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkSecondary
                )
            }

            HorizontalDivider(color = c.divider)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Nearby Rooms",
                    style = MaterialTheme.typography.titleMedium,
                    color = c.inkPrimary
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("refresh_wifi_rooms_button")
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Scan for Wi-Fi rooms", tint = c.inkSecondary)
                }
            }

            if (discoveredRooms.isEmpty()) {
                Text(
                    text = "No nearby PitchScore Wi-Fi rooms found yet. Make sure both phones are on the same Wi-Fi or hotspot, or enter host IP below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = c.inkMuted
                )
            } else {
                discoveredRooms.forEach { room ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = c.fourSoft,
                        border = BorderStroke(1.dp, c.fourStart.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onJoinDiscovered(room) }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "${room.matchTitle} (${room.roomCode})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.fourInk
                                )
                                Text(
                                    text = "Host: ${room.hostName} · ${room.hostAddress}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.fourInk.copy(alpha = 0.8f)
                                )
                            }
                            Text(
                                text = "JOIN",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold),
                                color = c.fourInk
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = c.divider)

            Text(
                text = "Connect by Host IP (Hotspot fallback)",
                style = MaterialTheme.typography.titleMedium,
                color = c.inkPrimary
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = wifiAddressInput,
                    onValueChange = onWifiAddressChange,
                    label = { Text("Host IP") },
                    placeholder = { Text("192.168.43.1") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wifi_ip_input")
                )
                Button(
                    onClick = onJoinByAddress,
                    enabled = !isBusy && wifiAddressInput.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = c.sixStart, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(54.dp)
                        .testTag("join_wifi_ip_button")
                ) {
                    Text("Connect", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
