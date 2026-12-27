package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.PlayerEntity
import com.example.model.LiveMatchState
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeamsScreen(
    state: LiveMatchState,
    allPlayers: List<PlayerEntity>,
    snackbarHostState: SnackbarHostState? = null,
    onBack: () -> Unit,
    onToggleTrackPlayers: () -> Unit,
    onUpdateTeamConfig: (teamId: String, name: String, maxPlayers: Int) -> Unit,
    onSetBattingTeam: (String) -> Unit,
    onAddPlayer: (name: String, team: String) -> Unit,
    onRenamePlayer: (id: Long, newName: String) -> Unit,
    onMovePlayerTeam: (PlayerEntity) -> Unit,
    onDeletePlayer: (PlayerEntity) -> Unit
) {
    BackHandler { onBack() }

    val c = PitchTheme.colors
    var selectedTeam by remember { mutableStateOf("A") }
    var newPlayerName by remember { mutableStateOf("") }
    var editingTeam by remember { mutableStateOf<String?>(null) }
    var renamingPlayer by remember { mutableStateOf<PlayerEntity?>(null) }

    val teamAPlayers = remember(allPlayers) { allPlayers.filter { it.team == "A" } }
    val teamBPlayers = remember(allPlayers) { allPlayers.filter { it.team == "B" } }
    val activePlayers = if (selectedTeam == "A") teamAPlayers else teamBPlayers
    val activeTeamName = if (selectedTeam == "A") state.teamAName else state.teamBName
    val otherTeamName = if (selectedTeam == "A") state.teamBName else state.teamAName
    val activeTeamSize = if (selectedTeam == "A") state.teamAMaxPlayers else state.teamBMaxPlayers

    Scaffold(
        containerColor = c.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { snackbarHostState?.let { SnackbarHost(hostState = it) } },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Teams & Players",
                        style = MaterialTheme.typography.titleLarge,
                        color = c.inkPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("teams_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 600.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Player Tracking Mode Toggle Card
                item(key = "track_players_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (state.trackPlayers) c.fourSoft else c.surface,
                        border = BorderStroke(
                            1.5.dp,
                            if (state.trackPlayers) c.fourStart else c.divider
                        ),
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
                                    text = "Player Tracking Mode",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = if (state.trackPlayers) c.fourInk else c.inkPrimary
                                )
                                Text(
                                    text = if (state.trackPlayers) {
                                        "Active: Pick striker/bowler & track wickets/overs"
                                    } else {
                                        "Off: Simple score counting only"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (state.trackPlayers) c.fourInk.copy(alpha = 0.85f) else c.inkMuted
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = state.trackPlayers,
                                onCheckedChange = { onToggleTrackPlayers() },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = PureWhite,
                                    checkedTrackColor = c.fourStart,
                                    uncheckedThumbColor = c.inkMuted,
                                    uncheckedTrackColor = c.surfaceTonal
                                ),
                                modifier = Modifier.testTag("teams_track_mode_switch")
                            )
                        }
                    }
                }

                // Team A / Team B Selector Cards
                item(key = "team_selector_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeamTabCard(
                            teamId = "A",
                            name = state.teamAName,
                            rosterCount = teamAPlayers.size,
                            maxSize = state.teamAMaxPlayers,
                            isSelected = selectedTeam == "A",
                            isBatting = state.battingTeam == "A",
                            onClick = { selectedTeam = "A" },
                            modifier = Modifier.weight(1f)
                        )
                        TeamTabCard(
                            teamId = "B",
                            name = state.teamBName,
                            rosterCount = teamBPlayers.size,
                            maxSize = state.teamBMaxPlayers,
                            isSelected = selectedTeam == "B",
                            isBatting = state.battingTeam == "B",
                            onClick = { selectedTeam = "B" },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Selected Team Config Card (Name, Max Players Stepper, Batting First Toggle)
                item(key = "team_config_card") {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = c.surface,
                        border = BorderStroke(1.dp, c.divider),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = activeTeamName,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = c.inkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    IconButton(
                                        onClick = { editingTeam = selectedTeam },
                                        modifier = Modifier.testTag("edit_team_name_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Edit,
                                            contentDescription = "Rename team",
                                            tint = c.inkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                val isBatting = state.battingTeam == selectedTeam
                                val canSwitchBatting = !state.isSecondInnings
                                Surface(
                                    onClick = { onSetBattingTeam(selectedTeam) },
                                    enabled = isBatting || canSwitchBatting,
                                    shape = RoundedCornerShape(99.dp),
                                    color = when {
                                        isBatting -> c.fourStart
                                        !canSwitchBatting -> c.surfaceTonal.copy(alpha = 0.55f)
                                        else -> c.surfaceTonal
                                    },
                                    modifier = Modifier.testTag("set_batting_team_button")
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.SportsCricket,
                                            contentDescription = null,
                                            tint = when {
                                                isBatting -> PureWhite
                                                !canSwitchBatting -> c.inkMuted
                                                else -> c.inkSecondary
                                            },
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = when {
                                                isBatting -> "Batting"
                                                state.isSecondInnings -> "1st Inn"
                                                else -> "Set Batting"
                                            },
                                            style = MaterialTheme.typography.labelMedium,
                                            color = when {
                                                isBatting -> PureWhite
                                                !canSwitchBatting -> c.inkMuted
                                                else -> c.inkPrimary
                                            }
                                        )
                                    }
                                }
                            }

                            // Team Size Stepper (flexible turf size: 2 to 15)
                            val minAllowedSize = if (state.trackPlayers && state.battingTeam == selectedTeam) {
                                (state.wickets + 1).coerceAtLeast(2)
                            } else {
                                2
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(c.surfaceTonal, RoundedCornerShape(14.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Players in team",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = c.inkPrimary
                                    )
                                    Text(
                                        text = when {
                                            !state.trackPlayers -> "Applied when Player Tracking is ON (10w default)"
                                            state.battingTeam == selectedTeam && state.wickets > 0 ->
                                                "All out at ${(activeTeamSize - 1).coerceAtLeast(1)}w · min $minAllowedSize"
                                            else -> "All out at ${(activeTeamSize - 1).coerceAtLeast(1)} wickets"
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = c.inkMuted
                                    )
                                }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    IconButton(
                                        onClick = {
                                            if (activeTeamSize > minAllowedSize) {
                                                onUpdateTeamConfig(selectedTeam, activeTeamName, activeTeamSize - 1)
                                            }
                                        },
                                        enabled = activeTeamSize > minAllowedSize,
                                        modifier = Modifier.testTag("decrement_team_size")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Remove,
                                            contentDescription = "Decrease team size",
                                            tint = if (activeTeamSize > minAllowedSize) c.inkPrimary else c.inkMuted.copy(alpha = 0.45f)
                                        )
                                    }
                                    Text(
                                        text = "$activeTeamSize",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = BarlowCondensedFamily,
                                            fontSize = 30.sp
                                        ),
                                        color = c.inkPrimary
                                    )
                                    IconButton(
                                        onClick = {
                                            if (activeTeamSize < 15) {
                                                onUpdateTeamConfig(selectedTeam, activeTeamName, activeTeamSize + 1)
                                            }
                                        },
                                        enabled = activeTeamSize < 15,
                                        modifier = Modifier.testTag("increment_team_size")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "Increase team size",
                                            tint = if (activeTeamSize < 15) c.inkPrimary else c.inkMuted.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Add Player Input Row
                item(key = "add_player_row") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = newPlayerName,
                            onValueChange = { if (it.length <= 24) newPlayerName = it },
                            placeholder = { Text("Add player to $activeTeamName") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    if (newPlayerName.isNotBlank()) {
                                        onAddPlayer(newPlayerName, selectedTeam)
                                        newPlayerName = ""
                                    }
                                }
                            ),
                            shape = RoundedCornerShape(14.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = c.fourStart,
                                unfocusedBorderColor = c.divider,
                                focusedTextColor = c.inkPrimary,
                                unfocusedTextColor = c.inkPrimary,
                                focusedContainerColor = c.surface,
                                unfocusedContainerColor = c.surface
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_player_name_input")
                        )
                        Button(
                            onClick = {
                                if (newPlayerName.isNotBlank()) {
                                    onAddPlayer(newPlayerName, selectedTeam)
                                    newPlayerName = ""
                                }
                            },
                            enabled = newPlayerName.isNotBlank(),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = c.fourStart,
                                contentColor = PureWhite
                            ),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("add_player_submit_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Add", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Player Roster List with 1-tap Move to Other Team!
                if (activePlayers.isEmpty()) {
                    item(key = "empty_roster") {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "No players in $activeTeamName yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.inkPrimary
                                )
                                Text(
                                    text = "Add names above. You can move players between Team A and Team B anytime for the next game.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = c.inkMuted
                                )
                            }
                        }
                    }
                } else {
                    items(items = activePlayers, key = { it.id }) { player ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = c.surface,
                            border = BorderStroke(1.dp, c.divider),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(if (selectedTeam == "A") c.fourSoft else c.sixSoft)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Person,
                                        contentDescription = null,
                                        tint = if (selectedTeam == "A") c.fourInk else c.sixStart,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = c.inkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                // 1-tap Move to opposite team for next game
                                IconButton(
                                    onClick = { onMovePlayerTeam(player) },
                                    modifier = Modifier.testTag("move_player_${player.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.SwapHoriz,
                                        contentDescription = "Move ${player.name} to $otherTeamName",
                                        tint = c.extraStart,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { renamingPlayer = player },
                                    modifier = Modifier.testTag("rename_player_${player.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Edit,
                                        contentDescription = "Rename ${player.name}",
                                        tint = c.inkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onDeletePlayer(player) },
                                    modifier = Modifier.testTag("delete_player_${player.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = "Delete ${player.name}",
                                        tint = c.wicketStart.copy(alpha = 0.85f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingTeam?.let { teamId ->
        val curName = if (teamId == "A") state.teamAName else state.teamBName
        val curSize = if (teamId == "A") state.teamAMaxPlayers else state.teamBMaxPlayers
        var text by remember(teamId) { mutableStateOf(curName) }
        AlertDialog(
            onDismissRequest = { editingTeam = null },
            containerColor = c.surface,
            title = { Text("Rename Team $teamId", color = c.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 20) text = it },
                    singleLine = true,
                    label = { Text("Team name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateTeamConfig(teamId, text, curSize)
                        editingTeam = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.fourStart, contentColor = PureWhite)
                ) { Text("Save") }
            },
            dismissButton = {
                OutlinedButton(onClick = { editingTeam = null }) {
                    Text("Cancel", color = c.inkSecondary)
                }
            }
        )
    }

    renamingPlayer?.let { player ->
        var text by remember(player.id) { mutableStateOf(player.name) }
        AlertDialog(
            onDismissRequest = { renamingPlayer = null },
            containerColor = c.surface,
            title = { Text("Rename Player", color = c.inkPrimary) },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 24) text = it },
                    singleLine = true,
                    label = { Text("Player name") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (text.isNotBlank()) onRenamePlayer(player.id, text)
                        renamingPlayer = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.fourStart, contentColor = PureWhite)
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { renamingPlayer = null }) {
                    Text("Cancel", color = c.inkSecondary)
                }
            }
        )
    }
}

@Composable
private fun TeamTabCard(
    teamId: String,
    name: String,
    rosterCount: Int,
    maxSize: Int,
    isSelected: Boolean,
    isBatting: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) c.heroGradientStart else c.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) c.fourStart else c.divider
        ),
        modifier = modifier.testTag("team_tab_$teamId")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "TEAM $teamId",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) c.heroAccent else c.inkMuted
                )
                if (isBatting) {
                    Surface(shape = RoundedCornerShape(6.dp), color = c.fourStart) {
                        Text(
                            text = "BAT",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                            color = PureWhite,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                color = if (isSelected) PureWhite else c.inkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "$rosterCount saved · $maxSize a side",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 12.sp),
                color = if (isSelected) c.heroInkMuted else c.inkMuted
            )
        }
    }
}
