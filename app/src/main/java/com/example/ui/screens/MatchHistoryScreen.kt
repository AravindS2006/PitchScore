package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.ui.platform.LocalContext
import com.example.room.ShareUtils
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.SavedMatchEntity
import com.example.model.DeliveryRecord
import com.example.model.InningsSnapshot
import com.example.model.LiveMatchState
import com.example.model.MatchScorecardSnapshot
import com.example.ui.components.DeliveryPill
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchHistoryScreen(
    matches: List<SavedMatchEntity>,
    onBack: () -> Unit,
    onDeleteMatch: (Long) -> Unit
) {
    BackHandler { onBack() }

    val c = PitchTheme.colors
    var selectedMatch by remember { mutableStateOf<SavedMatchEntity?>(null) }
    var matchToDelete by remember { mutableStateOf<SavedMatchEntity?>(null) }

    Scaffold(
        containerColor = c.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.title_match_history),
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("history_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = c.inkPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = c.surface,
                    titleContentColor = c.inkPrimary
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            if (matches.isEmpty()) {
                EmptyHistoryState(
                    modifier = Modifier
                        .widthIn(max = 460.dp)
                        .padding(32.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 600.dp)
                        .testTag("history_match_list"),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(items = matches, key = { it.id }) { match ->
                        SavedMatchCard(
                            match = match,
                            onClick = { selectedMatch = match },
                            onDeleteClick = { matchToDelete = match }
                        )
                    }
                }
            }
        }
    }

    selectedMatch?.let { match ->
        MatchDetailSheet(
            match = match,
            onDismiss = { selectedMatch = null },
            onDelete = {
                selectedMatch = null
                matchToDelete = match
            }
        )
    }

    matchToDelete?.let { match ->
        AlertDialog(
            onDismissRequest = { matchToDelete = null },
            containerColor = c.surface,
            shape = RoundedCornerShape(22.dp),
            title = {
                Text(
                    text = stringResource(R.string.title_delete_match),
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary
                )
            },
            text = {
                val first = remember(match.firstInningsJson) {
                    if (match.hasTwoInnings) InningsSnapshot.fromJson(match.firstInningsJson) else null
                }
                val message = if (first != null) {
                    "\"${match.title}\" (${first.teamName} ${first.totalRuns}/${first.wickets} vs ${match.battingTeamName} ${match.totalRuns}/${match.wickets}) will be permanently removed from this device."
                } else {
                    stringResource(R.string.msg_delete_match, match.title, match.totalRuns, match.wickets)
                }
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.inkSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteMatch(match.id)
                        matchToDelete = null
                    },
                    modifier = Modifier.testTag("confirm_delete_match_button")
                ) {
                    Text(
                        text = stringResource(R.string.action_delete),
                        color = c.wicketStart,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { matchToDelete = null }) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = c.inkSecondary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        )
    }
}

@Composable
private fun SavedMatchCard(
    match: SavedMatchEntity,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val c = PitchTheme.colors
    val dateText = remember(match.savedAt) {
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
            .format(Date(match.savedAt))
    }
    val lastOverBalls = remember(match.eventsSerialized) {
        val overs = LiveMatchState.groupIntoOvers(DeliveryRecord.deserializeList(match.eventsSerialized))
        overs.lastOrNull()?.deliveries?.takeLast(6).orEmpty()
    }
    val firstInnings = remember(match.firstInningsJson) {
        if (match.hasTwoInnings) InningsSnapshot.fromJson(match.firstInningsJson) else null
    }
    val isWin = match.resultSummary.startsWith("Target chased") || match.resultSummary.contains(" won by ")
    val isAllOut = match.resultSummary.startsWith("All out")
    val stripeColor = when {
        isWin -> c.fourStart
        isAllOut -> c.wicketStart
        else -> c.sixStart
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        shadowElevation = if (c.isDark) 0.dp else 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("saved_match_card_${match.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            Box(
                modifier = Modifier
                    .width(5.dp)
                    .fillMaxHeight()
                    .background(stripeColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = match.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = dateText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkMuted
                        )
                    }

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.testTag("delete_match_icon_${match.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = stringResource(R.string.cd_delete_match),
                            tint = c.inkMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }

                if (firstInnings != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = firstInnings.teamName,
                                style = MaterialTheme.typography.titleMedium,
                                color = c.inkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${firstInnings.totalRuns}/${firstInnings.wickets} (${firstInnings.oversFormatted})",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = BarlowCondensedFamily,
                                    fontSize = 23.sp,
                                    fontWeight = FontWeight.Bold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = c.inkSecondary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = "VS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 1.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = c.inkMuted
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = match.battingTeamName,
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                                color = c.inkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "${match.totalRuns}/${match.wickets} (${match.oversFormatted})",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = BarlowCondensedFamily,
                                    fontSize = 25.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = c.inkPrimary
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = "${match.totalRuns}/${match.wickets}",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontFamily = BarlowCondensedFamily,
                                    fontSize = 44.sp,
                                    lineHeight = 42.sp
                                ),
                                color = c.inkPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "${match.oversFormatted} ov",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = BarlowCondensedFamily,
                                    fontSize = 23.sp
                                ),
                                color = c.inkSecondary,
                                modifier = Modifier.padding(bottom = 5.dp)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isWin) c.fourSoft else c.surfaceTonal
                        ) {
                            Text(
                                text = "CRR ${match.runRate}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = if (isWin) c.fourInk else c.inkPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (lastOverBalls.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        lastOverBalls.forEach { rec ->
                            DeliveryPill(record = rec, compact = true)
                        }
                    }
                }

                Text(
                    text = if (firstInnings != null) {
                        match.resultSummary
                    } else {
                        "${match.resultSummary}  ·  4s: ${match.fours}  6s: ${match.sixes}"
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = if (isWin) c.fourInk else c.inkSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun EmptyHistoryState(modifier: Modifier = Modifier) {
    val c = PitchTheme.colors
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = c.surface,
            border = BorderStroke(1.dp, c.divider),
            modifier = Modifier.size(84.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Filled.SportsCricket,
                    contentDescription = null,
                    tint = c.fourStart,
                    modifier = Modifier.size(42.dp)
                )
            }
        }
        Text(
            text = stringResource(R.string.empty_history_title),
            style = MaterialTheme.typography.titleLarge,
            color = c.inkPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Open Settings on the scoreboard and tap Save & Start New after a game to store records on this phone.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.inkMuted,
            textAlign = TextAlign.Center
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun MatchDetailSheet(
    match: SavedMatchEntity,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firstInnings = remember(match.firstInningsJson) {
        if (match.hasTwoInnings) InningsSnapshot.fromJson(match.firstInningsJson) else null
    }
    var selectedInnings by remember { mutableIntStateOf(if (firstInnings != null) 2 else 1) }

    val secondOvers = remember(match.eventsSerialized) {
        LiveMatchState.groupIntoOvers(DeliveryRecord.deserializeList(match.eventsSerialized))
    }
    val secondScorecard = remember(match.scorecardJson) {
        MatchScorecardSnapshot.fromJson(match.scorecardJson)
    }

    val activeOvers = if (selectedInnings == 1 && firstInnings != null) firstInnings.oversList else secondOvers
    val activeScorecard = if (selectedInnings == 1 && firstInnings != null) firstInnings.scorecard else secondScorecard
    val activeRuns = if (selectedInnings == 1 && firstInnings != null) firstInnings.totalRuns else match.totalRuns
    val activeWickets = if (selectedInnings == 1 && firstInnings != null) firstInnings.wickets else match.wickets
    val activeOversFmt = if (selectedInnings == 1 && firstInnings != null) firstInnings.oversFormatted else match.oversFormatted
    val activeCrr = if (selectedInnings == 1 && firstInnings != null) firstInnings.runRate else match.runRate
    val activeFours = if (selectedInnings == 1 && firstInnings != null) firstInnings.fours else match.fours
    val activeSixes = if (selectedInnings == 1 && firstInnings != null) firstInnings.sixes else match.sixes
    val activeWides = if (selectedInnings == 1 && firstInnings != null) firstInnings.wides else match.wides
    val activeNoBalls = if (selectedInnings == 1 && firstInnings != null) firstInnings.noBalls else match.noBalls

    var selectedTab by remember(selectedInnings, activeScorecard != null) {
        mutableIntStateOf(if (activeScorecard != null) 0 else 1)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(match.title, style = MaterialTheme.typography.titleLarge, color = c.inkPrimary)
                    Text(match.resultSummary, style = MaterialTheme.typography.bodyMedium, color = c.fourInk)
                }
                Text(
                    text = "$activeRuns/$activeWickets",
                    style = MaterialTheme.typography.displayMedium.copy(fontFamily = BarlowCondensedFamily),
                    color = c.inkPrimary
                )
            }

            if (firstInnings != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TabPill(
                        label = "${firstInnings.teamName} ${firstInnings.totalRuns}/${firstInnings.wickets}",
                        selected = selectedInnings == 1,
                        onClick = { selectedInnings = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    TabPill(
                        label = "${match.battingTeamName} ${match.totalRuns}/${match.wickets}",
                        selected = selectedInnings == 2,
                        onClick = { selectedInnings = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                DetailStat("OVERS", activeOversFmt)
                DetailStat("CRR", activeCrr)
                DetailStat("4s / 6s", "$activeFours / $activeSixes")
                DetailStat("WD / NB", "$activeWides / $activeNoBalls")
            }

            // Tab switcher if player scorecard exists
            if (activeScorecard != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TabPill(
                        label = "Scorecard",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    TabPill(
                        label = "Overs (${activeOvers.size})",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (selectedTab == 0 && activeScorecard != null) {
                if (activeScorecard.batters.isNotEmpty()) {
                    Text(
                        text = "${activeScorecard.battingTeamName} Batting",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.inkPrimary
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeScorecard.batters.forEach { b ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (b.isOut) b.name else "${b.name}*",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (b.isOut) c.inkSecondary else c.fourInk,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${b.runs} (${b.balls})  4s:${b.fours} 6s:${b.sixes}  SR ${b.strikeRate}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.inkPrimary
                                )
                            }
                        }
                    }
                }
                if (activeScorecard.bowlers.isNotEmpty()) {
                    Text(
                        text = "${activeScorecard.bowlingTeamName} Bowling",
                        style = MaterialTheme.typography.titleMedium,
                        color = c.inkPrimary
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        activeScorecard.bowlers.forEach { bw ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = bw.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.inkPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${bw.oversFormatted}-${bw.runsConceded}-${bw.wickets}  ECO ${bw.economy}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.inkPrimary
                                )
                            }
                        }
                    }
                }
            } else if (activeOvers.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    activeOvers.forEach { over ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Over ${over.overNumber}" +
                                        if (over.bowlerName.isNotBlank()) " · ${over.bowlerName}" else "",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = "${over.runsInOver}r" +
                                        if (over.wicketsInOver > 0) " · ${over.wicketsInOver}w" else "",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.inkSecondary
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                over.deliveries.forEach { rec ->
                                    DeliveryPill(record = rec, compact = true)
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = c.surfaceTonal,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No deliveries bowled in this innings.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp, horizontal = 12.dp)
                    )
                }
            }

            HorizontalDivider(color = c.divider)

            val ctx = LocalContext.current
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val text = buildString {
                            if (firstInnings != null) {
                                appendLine("${match.title} — ${firstInnings.teamName} vs ${match.battingTeamName}")
                                appendLine("${firstInnings.teamName}: ${firstInnings.totalRuns}/${firstInnings.wickets} (${firstInnings.oversFormatted} ov)  CRR ${firstInnings.runRate}")
                                appendLine("vs ${match.battingTeamName}: ${match.totalRuns}/${match.wickets} (${match.oversFormatted} ov)  CRR ${match.runRate}")
                                appendLine(match.resultSummary)
                            } else {
                                appendLine("${match.title} — ${match.battingTeamName} vs ${match.bowlingTeamName}")
                                appendLine("Score: ${match.totalRuns}/${match.wickets} (${match.oversFormatted} ov)  CRR ${match.runRate}")
                                appendLine(match.resultSummary)
                            }
                            appendLine("4s: $activeFours  6s: $activeSixes  Wd: $activeWides  Nb: $activeNoBalls")
                            activeScorecard?.batters?.take(6)?.forEach { b ->
                                appendLine("${b.name}${if (b.isOut) "" else "*"}: ${b.runs}(${b.balls})")
                            }
                            activeScorecard?.bowlers?.take(6)?.forEach { bw ->
                                appendLine("Bowl ${bw.name}: ${bw.oversFormatted}-${bw.runsConceded}-${bw.wickets}")
                            }
                        }.trim()
                        ShareUtils.shareText(ctx, text, "Share Match Scorecard")
                    },
                    modifier = Modifier.weight(1f).height(48.dp).testTag("share_saved_match_button"),
                    border = BorderStroke(1.5.dp, c.fourStart),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Filled.Share, contentDescription = null, tint = c.fourInk, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Share", color = c.fourInk, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f).height(48.dp),
                    border = BorderStroke(1.5.dp, c.wicketStart),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.action_delete), color = c.wicketStart, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).height(48.dp),
                    border = BorderStroke(1.5.dp, c.divider),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(stringResource(R.string.cd_close), color = c.inkPrimary, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun TabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) c.fourStart else c.surfaceTonal,
        modifier = modifier.height(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) PureWhite else c.inkSecondary
            )
        }
    }
}

@Composable
private fun DetailStat(label: String, value: String) {
    val c = PitchTheme.colors
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = c.inkMuted)
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = BarlowCondensedFamily,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold
            ),
            color = c.inkPrimary
        )
    }
}
