package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BrightnessHigh
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.PersonOutline
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LiveMatchState
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchSettingsSheet(
    state: LiveMatchState,
    playersCount: Int,
    onDismiss: () -> Unit,
    onToggleWideExtra: () -> Unit,
    onToggleNoBallExtra: () -> Unit,
    onToggleTrackPlayers: () -> Unit,
    onToggleDarkMode: () -> Unit,
    onToggleScreenOn: () -> Unit,
    onOpenTeams: () -> Unit,
    onOpenRooms: () -> Unit = {},
    onShareScore: () -> Unit = {},
    onOpenTargetSetup: () -> Unit,
    onOpenLiveOvers: () -> Unit,
    onStartSecondInnings: () -> Unit = {},
    onReturnToFirstInnings: () -> Unit = {},
    onOpenSaveReset: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = "Match & Turf Rules",
                style = MaterialTheme.typography.titleLarge,
                color = c.inkPrimary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            SectionHeader("LIVE ROOMS & SHARING")
            SettingNavRow(
                icon = Icons.Filled.Groups,
                title = "Live Rooms (Cloud & Wi-Fi)",
                subtitle = "Let others watch or co-score together for free",
                iconTint = c.fourStart,
                onClick = {
                    onDismiss()
                    onOpenRooms()
                },
                testTag = "setting_live_rooms_button"
            )
            SettingNavRow(
                icon = Icons.Filled.Save,
                title = "Share Score Summary",
                subtitle = "Send live score & overs to WhatsApp or SMS",
                onClick = {
                    onDismiss()
                    onShareScore()
                },
                testTag = "setting_share_score_button"
            )

            HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("EXTRAS RULES")
            SettingSwitchRow(
                icon = Icons.Filled.SportsCricket,
                title = "Wide ball adds +1 extra",
                subtitle = if (state.wideAddsExtra) "Adds 1 run + re-bowl" else "Re-bowl only (0 runs added)",
                checked = state.wideAddsExtra,
                onCheckedChange = { onToggleWideExtra() },
                testTag = "setting_wide_extra_switch"
            )
            SettingSwitchRow(
                icon = Icons.Filled.SportsCricket,
                title = "No ball adds +1 extra",
                subtitle = if (state.noBallAddsExtra) "Adds 1 run + re-bowl" else "Re-bowl only (0 runs added)",
                checked = state.noBallAddsExtra,
                onCheckedChange = { onToggleNoBallExtra() },
                testTag = "setting_noball_extra_switch"
            )

            HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("PLAYERS & TEAMS")

            SettingSwitchRow(
                icon = Icons.Filled.PersonOutline,
                title = "Track players & bowlers",
                subtitle = if (state.trackPlayers) {
                    "Shows batter/bowler card & wicket/over prompts"
                } else {
                    "Simple score counting only"
                },
                checked = state.trackPlayers,
                onCheckedChange = { onToggleTrackPlayers() },
                testTag = "setting_track_players_switch"
            )

            SettingNavRow(
                icon = Icons.Filled.Groups,
                title = "Manage Teams & Players",
                subtitle = "${state.teamAName} (${state.teamAMaxPlayers}) vs ${state.teamBName} (${state.teamBMaxPlayers}) · $playersCount saved",
                onClick = {
                    onDismiss()
                    onOpenTeams()
                },
                testTag = "setting_manage_teams_button"
            )

            HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = 6.dp))
            SectionHeader("DISPLAY & MATCH")

            SettingNavRow(
                icon = Icons.Filled.Flag,
                title = "Target & Overs",
                subtitle = state.targetRuns?.let {
                    "Chasing $it" + (state.totalOversLimit?.let { ov -> " in $ov ov" } ?: "")
                } ?: "Set match title, target score, or over limit",
                onClick = {
                    onDismiss()
                    onOpenTargetSetup()
                },
                testTag = "setting_target_button"
            )

            if (state.deliveries.isNotEmpty()) {
                SettingNavRow(
                    icon = Icons.Filled.Timeline,
                    title = "Over-by-Over Breakdown",
                    subtitle = "${state.oversList.size} over${if (state.oversList.size == 1) "" else "s"} logged",
                    onClick = {
                        onDismiss()
                        onOpenLiveOvers()
                    },
                    testTag = "setting_overs_button"
                )
            }

            SettingSwitchRow(
                icon = if (state.isDarkMode) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                title = "Floodlight Dark Mode",
                subtitle = if (state.isDarkMode) "High-contrast night theme" else "Bright daylight sun theme",
                checked = state.isDarkMode,
                onCheckedChange = { onToggleDarkMode() },
                testTag = "setting_dark_mode_switch"
            )

            SettingSwitchRow(
                icon = Icons.Filled.BrightnessHigh,
                title = "Keep Screen On",
                subtitle = "Stay awake during the innings",
                checked = state.keepScreenOn,
                onCheckedChange = { onToggleScreenOn() },
                testTag = "setting_screen_on_switch"
            )

            HorizontalDivider(color = c.divider, modifier = Modifier.padding(vertical = 6.dp))

            if (state.inningsNumber == 1 && state.deliveries.isNotEmpty() && state.targetRuns == null) {
                SettingNavRow(
                    icon = Icons.Filled.SportsCricket,
                    title = "Start 2nd Innings (Same Match)",
                    subtitle = "Keep ${state.battingTeamName} ${state.totalRuns}/${state.wickets} · ${state.bowlingTeamName} chases ${state.totalRuns + 1}",
                    iconTint = c.sixStart,
                    titleColor = c.inkPrimary,
                    onClick = {
                        onDismiss()
                        onStartSecondInnings()
                    },
                    testTag = "setting_start_second_innings_button"
                )
            } else if (state.inningsNumber == 2 && state.deliveries.isEmpty() && state.firstInnings != null) {
                SettingNavRow(
                    icon = Icons.Filled.RestartAlt,
                    title = "Back to 1st Innings",
                    subtitle = "Undo switching to 2nd innings (no balls bowled yet)",
                    iconTint = c.sixStart,
                    titleColor = c.inkPrimary,
                    onClick = {
                        onDismiss()
                        onReturnToFirstInnings()
                    },
                    testTag = "setting_back_first_innings_button"
                )
            }

            val hasMatchData = state.deliveries.isNotEmpty() || state.firstInnings != null
            SettingNavRow(
                icon = if (hasMatchData) Icons.Filled.Save else Icons.Filled.RestartAlt,
                title = if (hasMatchData) "Save Match & Start New" else "Reset Board",
                subtitle = state.firstInnings?.let { first ->
                    "${first.teamName} ${first.totalRuns}/${first.wickets} vs ${state.battingTeamName} ${state.totalRuns}/${state.wickets}"
                } ?: if (state.deliveries.isNotEmpty()) {
                    "Current score: ${state.totalRuns}/${state.wickets} (${state.oversFormatted})"
                } else {
                    "Clear match settings"
                },
                iconTint = if (hasMatchData) c.fourStart else c.wicketStart,
                titleColor = if (hasMatchData) c.fourInk else c.wicketStart,
                onClick = {
                    onDismiss()
                    onOpenSaveReset()
                },
                testTag = "setting_save_reset_button"
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    val c = PitchTheme.colors
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.sp),
        color = c.inkMuted,
        modifier = Modifier.padding(start = 6.dp, top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun SettingSwitchRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    val c = PitchTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 6.dp, vertical = 8.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) c.fourStart else c.inkSecondary,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = c.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = PureWhite,
                checkedTrackColor = c.fourStart,
                uncheckedThumbColor = c.inkMuted,
                uncheckedTrackColor = c.surfaceTonal,
                uncheckedBorderColor = c.divider
            )
        )
    }
}

@Composable
private fun SettingNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
    iconTint: Color? = null,
    titleColor: Color? = null
) {
    val c = PitchTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 11.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint ?: c.inkSecondary,
            modifier = Modifier.size(21.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = titleColor ?: c.inkPrimary
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = c.inkMuted
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = c.inkMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LiveOversSheet(
    state: LiveMatchState,
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val firstInnings = state.firstInnings
    var selectedInnings by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableIntStateOf(if (firstInnings != null) 2 else 1)
    }
    val showingFirst = selectedInnings == 1 && firstInnings != null

    val activeBatters = androidx.compose.runtime.remember(state, selectedInnings) {
        if (showingFirst) {
            firstInnings.scorecard?.batters
                ?: LiveMatchState(
                    deliveries = firstInnings.deliveries,
                    battingTeam = firstInnings.teamId,
                    teamAName = if (firstInnings.teamId == "A") firstInnings.teamName else firstInnings.bowlingTeamName,
                    teamBName = if (firstInnings.teamId == "B") firstInnings.teamName else firstInnings.bowlingTeamName,
                    trackPlayers = true
                ).battingStatsMap.values.toList()
        } else {
            state.buildScorecardSnapshot()?.batters.orEmpty()
        }
    }
    val activeBowlers = androidx.compose.runtime.remember(state, selectedInnings) {
        if (showingFirst) {
            firstInnings.scorecard?.bowlers
                ?: LiveMatchState(
                    deliveries = firstInnings.deliveries,
                    battingTeam = firstInnings.teamId,
                    teamAName = if (firstInnings.teamId == "A") firstInnings.teamName else firstInnings.bowlingTeamName,
                    teamBName = if (firstInnings.teamId == "B") firstInnings.teamName else firstInnings.bowlingTeamName,
                    trackPlayers = true
                ).bowlingStatsMap.values.toList()
        } else {
            state.buildScorecardSnapshot()?.bowlers.orEmpty()
        }
    }
    val hasScorecard = activeBatters.isNotEmpty() || activeBowlers.isNotEmpty()
    var selectedTab by androidx.compose.runtime.remember(selectedInnings, hasScorecard, initialTab) {
        androidx.compose.runtime.mutableIntStateOf(if (hasScorecard) initialTab.coerceIn(0, 1) else 1)
    }

    val activeOvers = if (showingFirst) firstInnings.oversList.reversed() else state.oversList.reversed()
    val activeRuns = if (showingFirst) firstInnings.totalRuns else state.totalRuns
    val activeWickets = if (showingFirst) firstInnings.wickets else state.wickets
    val activeOversFmt = if (showingFirst) firstInnings.oversFormatted else state.oversFormatted
    val activeExtras = if (showingFirst) firstInnings.extraRunsTotal else state.extraRunsTotal
    val activeWides = if (showingFirst) firstInnings.wides else state.wides
    val activeNoBalls = if (showingFirst) firstInnings.noBalls else state.noBalls
    val activeBatTeam = if (showingFirst) firstInnings.teamName else state.battingTeamName
    val activeBowlTeam = if (showingFirst) firstInnings.bowlingTeamName else state.bowlingTeamName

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
                verticalAlignment = Alignment.Bottom
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasScorecard) "Live Scorecard & Overs" else "Over-by-Over",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary
                    )
                    Text(
                        text = "Extras: $activeExtras (Wd $activeWides, Nb $activeNoBalls)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted
                    )
                }
                Text(
                    text = "$activeRuns/$activeWickets ($activeOversFmt)",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                    color = c.inkPrimary
                )
            }

            if (firstInnings != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetTabPill(
                        label = "${firstInnings.teamName} ${firstInnings.totalRuns}/${firstInnings.wickets}",
                        selected = selectedInnings == 1,
                        onClick = { selectedInnings = 1 },
                        modifier = Modifier.weight(1f)
                    )
                    SheetTabPill(
                        label = "${state.battingTeamName} ${state.totalRuns}/${state.wickets}",
                        selected = selectedInnings == 2,
                        onClick = { selectedInnings = 2 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (hasScorecard) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SheetTabPill(
                        label = "Scorecard",
                        selected = selectedTab == 0,
                        onClick = { selectedTab = 0 },
                        modifier = Modifier.weight(1f)
                    )
                    SheetTabPill(
                        label = "Overs (${activeOvers.size})",
                        selected = selectedTab == 1,
                        onClick = { selectedTab = 1 },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            if (selectedTab == 0 && hasScorecard) {
                if (activeBatters.isNotEmpty()) {
                    Text(
                        text = "$activeBatTeam Batting",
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
                        activeBatters.forEach { b ->
                            val isStriker = !showingFirst && b.name == state.strikerName
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = buildString {
                                        append(b.name)
                                        if (isStriker) append("*")
                                        if (b.isOut) append(" (out)")
                                    },
                                    style = MaterialTheme.typography.labelLarge,
                                    color = when {
                                        isStriker -> c.fourInk
                                        b.isOut -> c.inkSecondary
                                        else -> c.inkPrimary
                                    },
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
                if (activeBowlers.isNotEmpty()) {
                    Text(
                        text = "$activeBowlTeam Bowling",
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
                        activeBowlers.forEach { bw ->
                            val isCur = !showingFirst && bw.name == state.bowlerName
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isCur) "${bw.name}*" else bw.name,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isCur) c.extraInk else c.inkPrimary,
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
            } else if (activeOvers.isEmpty()) {
                Text(
                    text = "No balls bowled in this innings yet.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            } else {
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
                            over.deliveries.forEach { record ->
                                DeliveryPill(record = record, compact = true)
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun SheetTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) c.fourStart else c.surfaceTonal,
        modifier = modifier.height(48.dp)
    ) {
        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) PureWhite else c.inkSecondary,
                maxLines = 1
            )
        }
    }
}
