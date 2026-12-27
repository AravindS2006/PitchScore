package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.MatchRepository
import com.example.data.PlayerEntity
import com.example.data.SavedMatchEntity
import com.example.model.DeliveryEvent
import com.example.model.DeliveryRecord
import com.example.model.InningsSnapshot
import com.example.model.LiveMatchState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class HapticCue {
    LIGHT_TAP,
    BOUNDARY,
    OVER_COMPLETE,
    WICKET,
    UNDO
}

sealed interface ScoreboardEvent {
    data class Haptic(val cue: HapticCue) : ScoreboardEvent
    data class SnackbarMessage(val message: String) : ScoreboardEvent
    data object PromptNextBowler : ScoreboardEvent
    data class PromptNextBatter(
        val isNonStrikerSlot: Boolean = false,
        val promptBowlerAfter: Boolean = false
    ) : ScoreboardEvent
}

class ScoreboardViewModel(
    private val repository: MatchRepository
) : ViewModel() {

    private val _liveState = MutableStateFlow(LiveMatchState())
    val liveState: StateFlow<LiveMatchState> = _liveState.asStateFlow()

    val savedMatches: StateFlow<List<SavedMatchEntity>> = repository.savedMatches
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    val allPlayers: StateFlow<List<PlayerEntity>> = repository.allPlayers
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    private val _roomPlayersOverlay = MutableStateFlow<List<PlayerEntity>?>(null)
    val roomPlayersOverlay: StateFlow<List<PlayerEntity>?> = _roomPlayersOverlay.asStateFlow()

    @Volatile
    var onLocalChange: ((com.example.model.RoomSnapshot) -> Unit)? = null

    @Volatile
    var isViewerMode: Boolean = false

    private val _events = MutableSharedFlow<ScoreboardEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ScoreboardEvent> = _events.asSharedFlow()

    private val _bannerDismissed = MutableStateFlow(false)
    val bannerDismissed: StateFlow<Boolean> = _bannerDismissed.asStateFlow()

    private val _needsMatchSetup = MutableStateFlow(false)
    val needsMatchSetup: StateFlow<Boolean> = _needsMatchSetup.asStateFlow()

    init {
        viewModelScope.launch {
            val restored = repository.loadActiveInnings()
            if (restored != null) {
                _liveState.value = restored
                val isFreshMatch = restored.inningsNumber == 1 &&
                    restored.deliveries.isEmpty() &&
                    restored.firstInnings == null &&
                    restored.totalOversLimit == null
                if (isFreshMatch && !isViewerMode) {
                    _needsMatchSetup.value = true
                }
            } else if (!isViewerMode) {
                _needsMatchSetup.value = true
            }
        }
    }

    fun buildCurrentSnapshot(overridePlayers: List<PlayerEntity>? = null): com.example.model.RoomSnapshot {
        val roster = overridePlayers ?: _roomPlayersOverlay.value ?: allPlayers.value
        return com.example.model.RoomSnapshot.fromLiveState(_liveState.value, roster)
    }

    fun applyRemoteSnapshot(snapshot: com.example.model.RoomSnapshot, keepLocalOverlay: Boolean) {
        val merged = snapshot.toLiveMatchState(_liveState.value)
        _liveState.value = merged
        _bannerDismissed.value = false
        _needsMatchSetup.value = false
        if (keepLocalOverlay) {
            _roomPlayersOverlay.value = snapshot.players.mapIndexed { idx, p ->
                PlayerEntity(id = -(idx + 1L), name = p.name, team = p.team)
            }
        } else {
            _roomPlayersOverlay.value = null
        }
        viewModelScope.launch {
            repository.persistActiveInnings(merged)
        }
    }

    fun clearRoomOverlay() {
        _roomPlayersOverlay.value = null
    }

    fun recordDelivery(event: DeliveryEvent) {
        if (isViewerMode) return
        val prev = _liveState.value
        if (prev.isInningsComplete) {
            val msg = if (prev.isSecondInnings) {
                "Match finished! Tap Undo to edit or Save & New."
            } else {
                "Innings complete! Tap Undo or Start 2nd Innings."
            }
            _events.tryEmit(ScoreboardEvent.SnackbarMessage(msg))
            _events.tryEmit(ScoreboardEvent.Haptic(HapticCue.LIGHT_TAP))
            return
        }
        if (prev.trackPlayers && emitMissingLineupPromptIfNeeded(prev, showHint = true)) {
            return
        }
        val runsAdded = event.runsForRule(
            wideAddsExtra = prev.wideAddsExtra,
            noBallAddsExtra = prev.noBallAddsExtra
        )
        val dismissed = if (event.isWicket) prev.strikerName else ""

        val record = DeliveryRecord(
            event = event,
            runsAdded = runsAdded,
            strikerName = prev.strikerName,
            nonStrikerName = prev.nonStrikerName,
            bowlerName = prev.bowlerName,
            dismissedBatterName = dismissed
        )

        val newDeliveries = prev.deliveries + record
        val newLegalBalls = newDeliveries.count { it.isLegalBall }
        val completedAnOver = event.isLegalBall &&
            newLegalBalls > 0 &&
            newLegalBalls % 6 == 0 &&
            newLegalBalls != prev.legalBalls

        // Auto strike rotation for odd runs and end-of-over
        var nextStriker = prev.strikerName
        var nextNonStriker = prev.nonStrikerName
        if (prev.trackPlayers && !event.isWicket) {
            val oddRuns = runsAdded % 2 == 1
            if (oddRuns && event.isLegalBall) {
                val tmp = nextStriker
                nextStriker = nextNonStriker
                nextNonStriker = tmp
            }
            if (completedAnOver) {
                val tmp = nextStriker
                nextStriker = nextNonStriker
                nextNonStriker = tmp
            }
        } else if (prev.trackPlayers && event.isWicket) {
            // Clear striker slot so user chooses the incoming batter
            nextStriker = ""
            if (completedAnOver) {
                val tmp = nextStriker
                nextStriker = nextNonStriker
                nextNonStriker = tmp
            }
        }

        val updated = prev.copy(
            deliveries = newDeliveries,
            strikerName = nextStriker,
            nonStrikerName = nextNonStriker
        )
        _liveState.value = updated
        _bannerDismissed.value = false

        val cue = when {
            event.isWicket -> HapticCue.WICKET
            completedAnOver -> HapticCue.OVER_COMPLETE
            event == DeliveryEvent.FOUR || event == DeliveryEvent.SIX -> HapticCue.BOUNDARY
            else -> HapticCue.LIGHT_TAP
        }
        _events.tryEmit(ScoreboardEvent.Haptic(cue))

        if (prev.trackPlayers && !updated.isInningsComplete) {
            if (event.isWicket) {
                _events.tryEmit(
                    ScoreboardEvent.PromptNextBatter(
                        isNonStrikerSlot = completedAnOver,
                        promptBowlerAfter = completedAnOver
                    )
                )
            } else if (completedAnOver) {
                _events.tryEmit(ScoreboardEvent.PromptNextBowler)
            }
        }

        persistCurrent()
    }

    fun undoLastDelivery() {
        if (isViewerMode) return
        val current = _liveState.value
        val last = current.deliveries.lastOrNull() ?: return
        val updated = current.copy(
            deliveries = current.deliveries.dropLast(1),
            strikerName = if (current.trackPlayers && last.strikerName.isNotBlank()) last.strikerName else current.strikerName,
            nonStrikerName = if (current.trackPlayers && last.nonStrikerName.isNotBlank()) last.nonStrikerName else current.nonStrikerName,
            bowlerName = if (current.trackPlayers && last.bowlerName.isNotBlank()) last.bowlerName else current.bowlerName
        )
        _liveState.value = updated
        _bannerDismissed.value = false
        _events.tryEmit(ScoreboardEvent.Haptic(HapticCue.UNDO))
        persistCurrent()
    }

    fun swapStrike() {
        if (isViewerMode) return
        _liveState.update { state ->
            state.copy(
                strikerName = state.nonStrikerName,
                nonStrikerName = state.strikerName
            )
        }
        _events.tryEmit(ScoreboardEvent.Haptic(HapticCue.LIGHT_TAP))
        persistCurrent()
    }

    fun selectStriker(name: String) {
        if (isViewerMode) return
        _liveState.update { state ->
            val trimmed = name.trim()
            if (state.nonStrikerName == trimmed) {
                state.copy(strikerName = trimmed, nonStrikerName = state.strikerName)
            } else {
                state.copy(strikerName = trimmed)
            }
        }
        persistCurrent()
    }

    fun selectNonStriker(name: String) {
        if (isViewerMode) return
        _liveState.update { state ->
            val trimmed = name.trim()
            if (state.strikerName == trimmed) {
                state.copy(nonStrikerName = trimmed, strikerName = state.nonStrikerName)
            } else {
                state.copy(nonStrikerName = trimmed)
            }
        }
        persistCurrent()
    }

    fun selectBowler(name: String) {
        if (isViewerMode) return
        _liveState.update { it.copy(bowlerName = name.trim()) }
        persistCurrent()
    }

    fun selectOpeningLineup(striker: String, nonStriker: String, bowler: String) {
        if (isViewerMode) return
        _liveState.update {
            it.copy(
                strikerName = striker.trim(),
                nonStrikerName = nonStriker.trim(),
                bowlerName = bowler.trim()
            )
        }
        persistCurrent()
    }

    // --- Turf Rule Toggles ---
    fun toggleWideAddsExtra() {
        if (isViewerMode) return
        _liveState.update { it.copy(wideAddsExtra = !it.wideAddsExtra) }
        persistCurrent()
    }

    fun toggleNoBallAddsExtra() {
        if (isViewerMode) return
        _liveState.update { it.copy(noBallAddsExtra = !it.noBallAddsExtra) }
        persistCurrent()
    }

    fun toggleTrackPlayers() {
        if (isViewerMode) return
        val current = _liveState.value
        val enabling = !current.trackPlayers
        if (enabling && current.wickets >= (current.battingTeamSize - 1).coerceAtLeast(1)) {
            _events.tryEmit(
                ScoreboardEvent.SnackbarMessage(
                    "Player tracking enabled · ${current.wickets} wickets already fell (max ${(current.battingTeamSize - 1).coerceAtLeast(1)} for ${current.battingTeamSize} players)"
                )
            )
        }
        val updated = current.copy(trackPlayers = enabling)
        _liveState.value = updated
        persistCurrent()
        if (enabling) {
            emitMissingLineupPromptIfNeeded(updated, showHint = false)
        }
    }

    private fun emitMissingLineupPromptIfNeeded(state: LiveMatchState, showHint: Boolean): Boolean {
        if (!state.trackPlayers || state.isInningsComplete) return false
        return when {
            state.strikerName.isBlank() -> {
                if (showHint) {
                    _events.tryEmit(ScoreboardEvent.SnackbarMessage("Select Striker, Non-Striker & Bowler first"))
                }
                _events.tryEmit(
                    ScoreboardEvent.PromptNextBatter(
                        isNonStrikerSlot = false,
                        promptBowlerAfter = state.bowlerName.isBlank()
                    )
                )
                true
            }
            state.nonStrikerName.isBlank() -> {
                if (showHint) {
                    _events.tryEmit(ScoreboardEvent.SnackbarMessage("Select Non-Striker before scoring"))
                }
                _events.tryEmit(
                    ScoreboardEvent.PromptNextBatter(
                        isNonStrikerSlot = true,
                        promptBowlerAfter = state.bowlerName.isBlank()
                    )
                )
                true
            }
            state.bowlerName.isBlank() -> {
                if (showHint) {
                    _events.tryEmit(ScoreboardEvent.SnackbarMessage("Select Bowler before scoring"))
                }
                _events.tryEmit(ScoreboardEvent.PromptNextBowler)
                true
            }
            else -> false
        }
    }

    fun toggleKeepScreenOn() {
        _liveState.update { it.copy(keepScreenOn = !it.keepScreenOn) }
        persistCurrent()
    }

    fun toggleDarkMode() {
        _liveState.update { it.copy(isDarkMode = !it.isDarkMode) }
        persistCurrent()
    }

    // --- Team & Player Management ---
    fun updateTeamConfig(teamId: String, name: String, maxPlayers: Int) {
        if (isViewerMode) return
        val safeName = name.trim().ifBlank { if (teamId == "A") "Team A" else "Team B" }
        val current = _liveState.value
        val minAllowed = if (current.trackPlayers && current.battingTeam == teamId) {
            (current.wickets + 1).coerceIn(2, 15)
        } else {
            2
        }
        if (maxPlayers < minAllowed) {
            _events.tryEmit(
                ScoreboardEvent.SnackbarMessage("Can't set fewer than $minAllowed players (${current.wickets} already out)")
            )
            return
        }
        val safeSize = maxPlayers.coerceIn(minAllowed, 15)
        _liveState.update { state ->
            val updatedFirst = state.firstInnings?.let { first ->
                when {
                    teamId == "A" && first.teamId == "A" -> first.copy(teamName = safeName)
                    teamId == "A" && first.teamId == "B" -> first.copy(bowlingTeamName = safeName)
                    teamId == "B" && first.teamId == "B" -> first.copy(teamName = safeName)
                    teamId == "B" && first.teamId == "A" -> first.copy(bowlingTeamName = safeName)
                    else -> first
                }
            }
            if (teamId == "A") {
                state.copy(
                    teamAName = safeName,
                    teamAMaxPlayers = safeSize,
                    firstInnings = updatedFirst
                )
            } else {
                state.copy(
                    teamBName = safeName,
                    teamBMaxPlayers = safeSize,
                    firstInnings = updatedFirst
                )
            }
        }
        persistCurrent()
    }

    fun setBattingTeam(teamId: String) {
        if (isViewerMode) return
        val clean = if (teamId == "B") "B" else "A"
        val current = _liveState.value
        if (current.inningsNumber == 2 && current.firstInnings != null) {
            _events.tryEmit(ScoreboardEvent.SnackbarMessage("Cannot switch batting team during 2nd innings"))
            return
        }
        _liveState.update { state ->
            if (state.battingTeam == clean) state
            else state.copy(
                battingTeam = clean,
                strikerName = "",
                nonStrikerName = "",
                bowlerName = ""
            )
        }
        persistCurrent()
    }

    fun addPlayer(name: String, team: String, onAdded: ((String) -> Unit)? = null) {
        if (isViewerMode) return
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        val overlay = _roomPlayersOverlay.value
        val baseList = overlay ?: allPlayers.value
        val existing = baseList.any {
            it.team == team && it.name.equals(trimmed, ignoreCase = true)
        }
        if (existing) {
            onAdded?.invoke(trimmed)
            return
        }
        // Immediately update overlay (for co-scorers) and select player without waiting for disk IO
        if (overlay != null) {
            val nextId = (overlay.minOfOrNull { it.id } ?: 0L) - 1L
            val nextOverlay = overlay + PlayerEntity(id = nextId, name = trimmed, team = team)
            _roomPlayersOverlay.value = nextOverlay
            onAdded?.invoke(trimmed)
            onLocalChange?.invoke(buildCurrentSnapshot(overridePlayers = nextOverlay))
            return
        }
        // Host / standalone local mode: select immediately, then persist to Room DB & sync full roster
        onAdded?.invoke(trimmed)
        viewModelScope.launch {
            val insertedId = repository.addPlayer(trimmed, team)
            val nextRoster = baseList + PlayerEntity(id = insertedId, name = trimmed, team = team)
            onLocalChange?.invoke(buildCurrentSnapshot(overridePlayers = nextRoster))
        }
    }

    fun renamePlayer(id: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val baseList = allPlayers.value
        val existingPlayer = baseList.firstOrNull { it.id == id } ?: return
        val oldName = existingPlayer.name
        val playerTeam = existingPlayer.team
        if (oldName == trimmed) return

        viewModelScope.launch {
            repository.renamePlayer(id, trimmed)
            fun renameInRecord(r: DeliveryRecord, isBattingForThisTeam: Boolean): DeliveryRecord =
                if (isBattingForThisTeam) {
                    r.copy(
                        strikerName = if (r.strikerName == oldName) trimmed else r.strikerName,
                        nonStrikerName = if (r.nonStrikerName == oldName) trimmed else r.nonStrikerName,
                        dismissedBatterName = if (r.dismissedBatterName == oldName) trimmed else r.dismissedBatterName
                    )
                } else {
                    r.copy(
                        bowlerName = if (r.bowlerName == oldName) trimmed else r.bowlerName
                    )
                }
            _liveState.update { state ->
                val batsNow = state.battingTeam == playerTeam
                val bowlsNow = state.bowlingTeam == playerTeam
                state.copy(
                    strikerName = if (batsNow && state.strikerName == oldName) trimmed else state.strikerName,
                    nonStrikerName = if (batsNow && state.nonStrikerName == oldName) trimmed else state.nonStrikerName,
                    bowlerName = if (bowlsNow && state.bowlerName == oldName) trimmed else state.bowlerName,
                    deliveries = state.deliveries.map { renameInRecord(it, batsNow) },
                    firstInnings = state.firstInnings?.let { first ->
                        first.copy(
                            deliveries = first.deliveries.map { renameInRecord(it, first.teamId == playerTeam) }
                        )
                    }
                )
            }
            val nextRoster = baseList.map { if (it.id == id) it.copy(name = trimmed) else it }
            persistCurrent(pushToRoom = false)
            onLocalChange?.invoke(buildCurrentSnapshot(overridePlayers = nextRoster))
        }
    }

    fun movePlayerTeam(player: PlayerEntity) {
        val targetTeam = if (player.team == "A") "B" else "A"
        val baseList = allPlayers.value
        viewModelScope.launch {
            repository.movePlayerToTeam(player.id, targetTeam)
            _liveState.update { state ->
                val wasBatting = state.battingTeam == player.team
                val wasBowling = state.bowlingTeam == player.team
                state.copy(
                    strikerName = if (wasBatting && state.strikerName == player.name) "" else state.strikerName,
                    nonStrikerName = if (wasBatting && state.nonStrikerName == player.name) "" else state.nonStrikerName,
                    bowlerName = if (wasBowling && state.bowlerName == player.name) "" else state.bowlerName
                )
            }
            val nextRoster = baseList.map { if (it.id == player.id) it.copy(team = targetTeam) else it }
            persistCurrent(pushToRoom = false)
            onLocalChange?.invoke(buildCurrentSnapshot(overridePlayers = nextRoster))
        }
    }

    fun deletePlayer(player: PlayerEntity) {
        val baseList = allPlayers.value
        viewModelScope.launch {
            repository.deletePlayer(player.id)
            _liveState.update { state ->
                val wasBatting = state.battingTeam == player.team
                val wasBowling = state.bowlingTeam == player.team
                state.copy(
                    strikerName = if (wasBatting && state.strikerName == player.name) "" else state.strikerName,
                    nonStrikerName = if (wasBatting && state.nonStrikerName == player.name) "" else state.nonStrikerName,
                    bowlerName = if (wasBowling && state.bowlerName == player.name) "" else state.bowlerName
                )
            }
            val nextRoster = baseList.filterNot { it.id == player.id }
            persistCurrent(pushToRoom = false)
            onLocalChange?.invoke(buildCurrentSnapshot(overridePlayers = nextRoster))
        }
    }

    // --- Match Settings & Persistence ---
    fun dismissCompletionBanner() {
        _bannerDismissed.value = true
    }

    fun updateMatchSettings(
        title: String,
        targetRuns: Int?,
        totalOversLimit: Int?
    ) {
        if (isViewerMode) return
        _liveState.update { state ->
            val enforcedTarget = if (state.inningsNumber == 2 && state.firstInnings != null) {
                state.firstInnings.totalRuns + 1
            } else {
                targetRuns?.takeIf { it > 0 }
            }
            state.copy(
                matchTitle = title.trim().ifBlank { "Turf Match 1" },
                targetRuns = enforcedTarget,
                totalOversLimit = totalOversLimit?.takeIf { it in 1..99 }
            )
        }
        _bannerDismissed.value = false
        persistCurrent()
    }

    fun clearTarget() {
        if (isViewerMode) return
        _liveState.update { state ->
            if (state.inningsNumber == 2 && state.firstInnings != null) {
                state.copy(totalOversLimit = null, targetRuns = state.firstInnings.totalRuns + 1)
            } else {
                state.copy(targetRuns = null, totalOversLimit = null)
            }
        }
        _bannerDismissed.value = false
        persistCurrent()
    }

    /**
     * Transitions from 1st innings to 2nd innings WITHIN THE SAME MATCH (no separate history entry).
     * Stores the complete 1st innings inside LiveMatchState.firstInnings so the live VS strip,
     * Live Rooms, Share summary, and final Match History show both teams side by side.
     */
    fun startSecondInnings() {
        if (isViewerMode) return
        val current = _liveState.value
        if (current.inningsNumber == 2 || current.deliveries.isEmpty()) return

        val firstSnapshot = InningsSnapshot(
            teamId = current.battingTeam,
            teamName = current.battingTeamName,
            bowlingTeamName = current.bowlingTeamName,
            deliveries = current.deliveries,
            scorecard = current.buildScorecardSnapshot()
        )
        val chaseTarget = current.totalRuns + 1
        val nextMatch = current.copy(
            deliveries = emptyList(),
            targetRuns = chaseTarget,
            battingTeam = current.bowlingTeam,
            strikerName = "",
            nonStrikerName = "",
            bowlerName = "",
            inningsNumber = 2,
            firstInnings = firstSnapshot
        )
        _liveState.value = nextMatch
        _bannerDismissed.value = false
        _events.tryEmit(
            ScoreboardEvent.SnackbarMessage("2nd Innings started · Target $chaseTarget (same match)")
        )
        persistCurrent()
        emitMissingLineupPromptIfNeeded(nextMatch, showHint = false)
    }

    /**
     * Reverts back to 1st innings safely if the user started 2nd innings accidentally before bowling a ball.
     */
    fun returnToFirstInnings() {
        if (isViewerMode) return
        val current = _liveState.value
        val first = current.firstInnings ?: return
        if (current.inningsNumber != 2 || current.deliveries.isNotEmpty()) return

        val lastBall = first.deliveries.lastOrNull()
        val lastBallWasWicket = lastBall?.event?.isWicket == true
        val restored = current.copy(
            deliveries = first.deliveries,
            targetRuns = null,
            battingTeam = first.teamId,
            strikerName = if (current.trackPlayers && lastBall != null && !lastBallWasWicket) lastBall.strikerName else "",
            nonStrikerName = if (current.trackPlayers && lastBall != null) lastBall.nonStrikerName else "",
            bowlerName = if (current.trackPlayers && lastBall != null) lastBall.bowlerName else "",
            inningsNumber = 1,
            firstInnings = null
        )
        _liveState.value = restored
        _bannerDismissed.value = false
        _events.tryEmit(ScoreboardEvent.SnackbarMessage("Returned to 1st innings"))
        persistCurrent()
    }

    fun openMatchSetup() {
        if (isViewerMode) return
        val current = _liveState.value
        if (current.inningsNumber == 1 && current.deliveries.isEmpty() && current.firstInnings == null) {
            _needsMatchSetup.value = true
        }
    }

    fun dismissMatchSetup() {
        _needsMatchSetup.value = false
    }

    fun startMatchSetup(
        title: String,
        totalOversLimit: Int?,
        battingTeam: String,
        trackPlayers: Boolean
    ) {
        if (isViewerMode) return
        val cleanTeam = if (battingTeam == "B") "B" else "A"
        val cleanOvers = totalOversLimit?.takeIf { it in 1..99 }
        val updated = _liveState.value.let { state ->
            val teamChanged = state.battingTeam != cleanTeam
            state.copy(
                matchTitle = title.trim().ifBlank { state.matchTitle.ifBlank { "Turf Match 1" } },
                totalOversLimit = cleanOvers,
                battingTeam = cleanTeam,
                trackPlayers = trackPlayers,
                strikerName = if (teamChanged) "" else state.strikerName,
                nonStrikerName = if (teamChanged) "" else state.nonStrikerName,
                bowlerName = if (teamChanged) "" else state.bowlerName
            )
        }
        _liveState.value = updated
        _needsMatchSetup.value = false
        _bannerDismissed.value = false
        val oversText = cleanOvers?.let { "$it ${if (it == 1) "over" else "overs"}" } ?: "Unlimited overs"
        _events.tryEmit(
            ScoreboardEvent.SnackbarMessage("${updated.battingTeamName} batting first · $oversText")
        )
        persistCurrent()
        emitMissingLineupPromptIfNeeded(updated, showHint = false)
    }

    fun saveAndStartNewMatch() {
        if (isViewerMode) return
        val current = _liveState.value
        viewModelScope.launch {
            val hasAnythingToSave = current.deliveries.isNotEmpty() || current.firstInnings != null
            if (hasAnythingToSave) {
                repository.saveCompletedMatch(current)
                _events.tryEmit(ScoreboardEvent.SnackbarMessage("Match saved to history"))
            }
            val nextNumber = savedMatches.value.size + if (hasAnythingToSave) 2 else 1
            val fresh = current.copy(
                matchTitle = "Turf Match $nextNumber",
                deliveries = emptyList(),
                targetRuns = null,
                totalOversLimit = null,
                strikerName = "",
                nonStrikerName = "",
                bowlerName = "",
                inningsNumber = 1,
                firstInnings = null
            )
            _liveState.value = fresh
            _bannerDismissed.value = false
            _needsMatchSetup.value = true
            repository.persistActiveInnings(fresh)
            onLocalChange?.invoke(buildCurrentSnapshot())
        }
    }

    fun resetWithoutSaving() {
        if (isViewerMode) return
        val current = _liveState.value
        val fresh = current.copy(
            deliveries = emptyList(),
            targetRuns = null,
            totalOversLimit = null,
            strikerName = "",
            nonStrikerName = "",
            bowlerName = "",
            inningsNumber = 1,
            firstInnings = null
        )
        _liveState.value = fresh
        _bannerDismissed.value = false
        _needsMatchSetup.value = true
        persistCurrent()
    }

    fun deleteSavedMatch(id: Long) {
        viewModelScope.launch {
            repository.deleteMatch(id)
        }
    }

    private fun persistCurrent(pushToRoom: Boolean = true) {
        val snapshot = _liveState.value
        viewModelScope.launch {
            repository.persistActiveInnings(snapshot)
        }
        if (pushToRoom) {
            onLocalChange?.invoke(buildCurrentSnapshot())
        }
    }
}

class ScoreboardViewModelFactory(
    private val repository: MatchRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(ScoreboardViewModel::class.java)) {
            return ScoreboardViewModel(repository) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
    }
}
