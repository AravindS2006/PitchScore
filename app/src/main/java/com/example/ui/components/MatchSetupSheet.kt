package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.LiveMatchState
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

private val SetupOverPresets = listOf(4, 5, 6, 8, 10, 12, 15, 20)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MatchSetupSheet(
    state: LiveMatchState,
    onStartMatch: (title: String, totalOversLimit: Int?, battingTeam: String, trackPlayers: Boolean) -> Unit,
    onOpenTeams: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var titleText by remember(state.matchTitle) { mutableStateOf(state.matchTitle) }
    var oversText by remember(state.totalOversLimit) {
        mutableStateOf(state.totalOversLimit?.toString() ?: "6")
    }
    var isUnlimited by remember(state.totalOversLimit) { mutableStateOf(false) }
    var oversError by remember { mutableStateOf<String?>(null) }
    var battingTeam by remember(state.battingTeam) { mutableStateOf(state.battingTeam) }
    var trackPlayers by remember(state.trackPlayers) { mutableStateOf(state.trackPlayers) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header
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
                        imageVector = Icons.Filled.SportsCricket,
                        contentDescription = null,
                        tint = c.fourStart,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = "Start New Match",
                            style = MaterialTheme.typography.titleLarge,
                            color = c.inkPrimary
                        )
                        Text(
                            text = "Choose overs & batting team",
                            style = MaterialTheme.typography.bodyMedium,
                            color = c.inkMuted
                        )
                    }
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("skip_match_setup_button")
                ) {
                    Text(
                        text = "Skip",
                        color = c.inkMuted,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Match Title
            OutlinedTextField(
                value = titleText,
                onValueChange = { if (it.length <= 32) titleText = it },
                label = { Text("Match name") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.fourStart,
                    unfocusedBorderColor = c.divider,
                    focusedLabelColor = c.fourInk,
                    unfocusedLabelColor = c.inkMuted,
                    focusedTextColor = c.inkPrimary,
                    unfocusedTextColor = c.inkPrimary,
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surfaceTonal
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("setup_match_title_input")
            )

            // Which Team Bats First?
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "WHICH TEAM BATS FIRST?",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.9.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = c.inkMuted
                    )
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenTeams()
                        },
                        modifier = Modifier.testTag("setup_edit_teams_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = null,
                            tint = c.fourInk,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Edit Teams",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = c.fourInk
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TossTeamCard(
                        teamId = "A",
                        teamName = state.teamAName,
                        teamSize = state.teamAMaxPlayers,
                        selected = battingTeam == "A",
                        onClick = { battingTeam = "A" },
                        modifier = Modifier.weight(1f)
                    )
                    TossTeamCard(
                        teamId = "B",
                        teamName = state.teamBName,
                        teamSize = state.teamBMaxPlayers,
                        selected = battingTeam == "B",
                        onClick = { battingTeam = "B" },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Number of Overs
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "NUMBER OF OVERS",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 0.9.sp,
                        fontWeight = FontWeight.ExtraBold
                    ),
                    color = c.inkMuted
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    SetupOverPresets.forEach { preset ->
                        val selected = !isUnlimited && oversText == preset.toString()
                        FilterChip(
                            selected = selected,
                            onClick = {
                                isUnlimited = false
                                oversText = preset.toString()
                                oversError = null
                            },
                            label = {
                                Text(
                                    text = "$preset ov",
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.fourStart,
                                selectedLabelColor = PureWhite,
                                containerColor = c.surfaceTonal,
                                labelColor = c.inkPrimary
                            ),
                            border = BorderStroke(1.dp, if (selected) c.fourStart else c.divider),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("setup_overs_chip_$preset")
                        )
                    }
                    FilterChip(
                        selected = isUnlimited,
                        onClick = {
                            isUnlimited = true
                            oversError = null
                        },
                        label = {
                            Text(
                                text = "Unlimited",
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = c.sixStart,
                            selectedLabelColor = PureWhite,
                            containerColor = c.surfaceTonal,
                            labelColor = c.inkPrimary
                        ),
                        border = BorderStroke(1.dp, if (isUnlimited) c.sixStart else c.divider),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("setup_overs_unlimited_chip")
                    )
                }

                if (!isUnlimited) {
                    OutlinedTextField(
                        value = oversText,
                        onValueChange = { input ->
                            if (input.length <= 2 && input.all { it.isDigit() }) {
                                oversText = input
                                oversError = null
                            }
                        },
                        label = { Text("Custom overs (1–99)") },
                        singleLine = true,
                        isError = oversError != null,
                        supportingText = oversError?.let { { Text(it) } },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = c.fourStart,
                            unfocusedBorderColor = c.divider,
                            focusedLabelColor = c.fourInk,
                            unfocusedLabelColor = c.inkMuted,
                            focusedTextColor = c.inkPrimary,
                            unfocusedTextColor = c.inkPrimary,
                            focusedContainerColor = c.surface,
                            unfocusedContainerColor = c.surfaceTonal
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("setup_custom_overs_input")
                    )
                }
            }

            // Track Players Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = c.surfaceTonal,
                border = BorderStroke(1.dp, c.divider),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Track players & bowlers",
                            style = MaterialTheme.typography.titleMedium,
                            color = c.inkPrimary
                        )
                        Text(
                            text = if (trackPlayers) {
                                "Pick striker/bowler & auto-prompt after wicket/over"
                            } else {
                                "Simple score counting only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = c.inkMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(
                        checked = trackPlayers,
                        onCheckedChange = { trackPlayers = it },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = PureWhite,
                            checkedTrackColor = c.fourStart,
                            uncheckedThumbColor = c.inkMuted,
                            uncheckedTrackColor = c.surface
                        ),
                        modifier = Modifier.testTag("setup_track_players_switch")
                    )
                }
            }

            // Start Match Button
            Button(
                onClick = {
                    val parsedOvers = if (isUnlimited) {
                        null
                    } else {
                        oversText.toIntOrNull()
                    }
                    if (!isUnlimited && (parsedOvers == null || parsedOvers !in 1..99)) {
                        oversError = "Enter overs between 1 and 99 (or pick Unlimited)"
                        return@Button
                    }
                    onStartMatch(titleText, parsedOvers, battingTeam, trackPlayers)
                },
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = c.fourStart,
                    contentColor = PureWhite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_match_button")
            ) {
                val batName = if (battingTeam == "B") state.teamBName else state.teamAName
                val ovSummary = if (isUnlimited) "Unlimited" else "${oversText.ifBlank { "?" }} ov"
                Text(
                    text = "Start Match · $batName Bat ($ovSummary)",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 15.sp
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun TossTeamCard(
    teamId: String,
    teamName: String,
    teamSize: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) c.heroGradientStart else c.surfaceTonal,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) c.fourStart else c.divider
        ),
        modifier = modifier.testTag("setup_batting_team_$teamId")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TEAM $teamId",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (selected) c.heroAccent else c.inkMuted
                )
                if (selected) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = c.fourStart
                    ) {
                        Text(
                            text = "BAT 1ST",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = 9.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Text(
                text = teamName,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFamily = BarlowCondensedFamily,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = if (selected) PureWhite else c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$teamSize players",
                style = MaterialTheme.typography.bodySmall,
                color = if (selected) c.heroInkMuted else c.inkMuted
            )
        }
    }
}
