package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.PlayerEntity
import com.example.model.LiveMatchState
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectBatterSheet(
    title: String,
    state: LiveMatchState,
    battingRoster: List<PlayerEntity>,
    excludeName: String,
    onSelect: (String) -> Unit,
    onAddAndSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newName by remember { mutableStateOf("") }

    val dismissed = remember(state.deliveries) { state.dismissedBatterNames }
    val available = remember(battingRoster, excludeName, dismissed) {
        battingRoster.filter { it.name != excludeName && !dismissed.contains(it.name) }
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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsCricket,
                    contentDescription = null,
                    tint = c.fourStart,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary
                    )
                    Text(
                        text = "${state.battingTeamName} batting roster",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted
                    )
                }
            }

            // Quick add new batter directly from the pitch
            QuickAddPlayerField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = "Type new batter name",
                onAdd = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotBlank()) {
                        onAddAndSelect(trimmed)
                        onDismiss()
                    }
                }
            )

            if (available.isNotEmpty()) {
                HorizontalDivider(color = c.divider)
                available.forEach { player ->
                    val stats = state.battingStatsMap[player.name]
                    Surface(
                        onClick = {
                            onSelect(player.name)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = c.surfaceTonal,
                        border = BorderStroke(1.dp, c.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_batter_${player.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Person,
                                    contentDescription = null,
                                    tint = c.fourStart,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.inkPrimary
                                )
                            }
                            if (stats != null) {
                                Text(
                                    text = "${stats.runs} (${stats.balls})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = c.inkSecondary
                                )
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No saved players left in ${state.battingTeamName}. Add a name above to continue.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SelectBowlerSheet(
    state: LiveMatchState,
    bowlingRoster: List<PlayerEntity>,
    onSelect: (String) -> Unit,
    onAddAndSelect: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var newName by remember { mutableStateOf("") }
    val lastOverBowler = state.previousOver?.bowlerName.orEmpty()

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
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.SportsBaseball,
                    contentDescription = null,
                    tint = c.extraStart,
                    modifier = Modifier.size(22.dp)
                )
                Column {
                    Text(
                        text = "Choose Bowler",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary
                    )
                    Text(
                        text = "Over ${state.currentOver.overNumber} · ${state.bowlingTeamName}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted
                    )
                }
            }

            QuickAddPlayerField(
                value = newName,
                onValueChange = { newName = it },
                placeholder = "Type new bowler name",
                onAdd = {
                    val trimmed = newName.trim()
                    if (trimmed.isNotBlank()) {
                        onAddAndSelect(trimmed)
                        onDismiss()
                    }
                }
            )

            if (bowlingRoster.isNotEmpty()) {
                HorizontalDivider(color = c.divider)
                bowlingRoster.forEach { player ->
                    val stats = state.bowlingStatsMap[player.name]
                    val bowledPrev = player.name == lastOverBowler && state.deliveries.isNotEmpty()
                    val isSelected = player.name == state.bowlerName

                    Surface(
                        onClick = {
                            onSelect(player.name)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) c.extraSoft else c.surfaceTonal,
                        border = BorderStroke(1.dp, if (isSelected) c.extraStart else c.divider),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pick_bowler_${player.name}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (isSelected) c.extraInk else c.inkPrimary
                                )
                                if (bowledPrev) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = c.surface
                                    ) {
                                        Text(
                                            text = "Last over",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.inkMuted,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (stats != null) {
                                    Text(
                                        text = "${stats.oversFormatted}-${stats.runsConceded}-${stats.wickets}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = c.inkSecondary
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = null,
                                        tint = c.extraInk,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Text(
                    text = "No players in ${state.bowlingTeamName} yet. Type a bowler name above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = c.inkMuted,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun QuickAddPlayerField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onAdd: () -> Unit
) {
    val c = PitchTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = value,
            onValueChange = { if (it.length <= 24) onValueChange(it) },
            placeholder = { Text(placeholder) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onAdd() }),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.fourStart,
                unfocusedBorderColor = c.divider,
                focusedTextColor = c.inkPrimary,
                unfocusedTextColor = c.inkPrimary,
                focusedContainerColor = c.surface,
                unfocusedContainerColor = c.surfaceTonal
            ),
            modifier = Modifier
                .weight(1f)
                .testTag("quick_add_player_input")
        )
        Button(
            onClick = onAdd,
            enabled = value.isNotBlank(),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = c.fourStart,
                contentColor = PureWhite
            ),
            modifier = Modifier
                .height(54.dp)
                .testTag("quick_add_player_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = "Add and select",
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text("Add", fontWeight = FontWeight.Bold)
        }
    }
}
