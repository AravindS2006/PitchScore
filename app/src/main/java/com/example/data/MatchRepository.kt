package com.example.data

import com.example.model.DeliveryRecord
import com.example.model.InningsSnapshot
import com.example.model.LiveMatchState
import kotlinx.coroutines.flow.Flow

class MatchRepository(
    private val activeInningsDao: ActiveInningsDao,
    private val playerDao: PlayerDao,
    private val savedMatchDao: SavedMatchDao
) {
    val savedMatches: Flow<List<SavedMatchEntity>> = savedMatchDao.observeAllMatches()
    val allPlayers: Flow<List<PlayerEntity>> = playerDao.observeAllPlayers()

    suspend fun loadActiveInnings(): LiveMatchState? {
        val row = activeInningsDao.getActiveInnings() ?: return null
        return LiveMatchState(
            matchTitle = row.matchTitle,
            deliveries = DeliveryRecord.deserializeList(row.eventsSerialized),
            targetRuns = row.targetRuns,
            totalOversLimit = row.totalOversLimit,
            keepScreenOn = row.keepScreenOn,
            isDarkMode = row.isDarkMode,
            wideAddsExtra = row.wideAddsExtra,
            noBallAddsExtra = row.noBallAddsExtra,
            trackPlayers = row.trackPlayers,
            battingTeam = row.battingTeam,
            teamAName = row.teamAName,
            teamBName = row.teamBName,
            teamAMaxPlayers = row.teamAMaxPlayers,
            teamBMaxPlayers = row.teamBMaxPlayers,
            strikerName = row.strikerName,
            nonStrikerName = row.nonStrikerName,
            bowlerName = row.bowlerName,
            inningsNumber = if (row.inningsNumber == 2) 2 else 1,
            firstInnings = InningsSnapshot.fromJson(row.firstInningsJson)
        )
    }

    suspend fun persistActiveInnings(state: LiveMatchState) {
        activeInningsDao.saveActiveInnings(
            ActiveInningsEntity(
                id = 1,
                matchTitle = state.matchTitle,
                targetRuns = state.targetRuns,
                totalOversLimit = state.totalOversLimit,
                eventsSerialized = DeliveryRecord.serializeList(state.deliveries),
                keepScreenOn = state.keepScreenOn,
                isDarkMode = state.isDarkMode,
                wideAddsExtra = state.wideAddsExtra,
                noBallAddsExtra = state.noBallAddsExtra,
                trackPlayers = state.trackPlayers,
                battingTeam = state.battingTeam,
                teamAName = state.teamAName,
                teamBName = state.teamBName,
                teamAMaxPlayers = state.teamAMaxPlayers,
                teamBMaxPlayers = state.teamBMaxPlayers,
                strikerName = state.strikerName,
                nonStrikerName = state.nonStrikerName,
                bowlerName = state.bowlerName,
                inningsNumber = if (state.inningsNumber == 2) 2 else 1,
                firstInningsJson = state.firstInnings?.toJson().orEmpty(),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun addPlayer(name: String, team: String): Long {
        return playerDao.insertPlayer(
            PlayerEntity(
                name = name.trim(),
                team = team,
                createdAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renamePlayer(id: Long, newName: String) {
        playerDao.renamePlayer(id, newName.trim())
    }

    suspend fun movePlayerToTeam(id: Long, newTeam: String) {
        playerDao.movePlayerToTeam(id, newTeam)
    }

    suspend fun deletePlayer(id: Long) {
        playerDao.deletePlayerById(id)
    }

    suspend fun saveCompletedMatch(state: LiveMatchState): Long {
        val scorecard = state.buildScorecardSnapshot()
        val record = SavedMatchEntity(
            title = state.matchTitle.ifBlank { "${state.teamAName} vs ${state.teamBName}" },
            totalRuns = state.totalRuns,
            wickets = state.wickets,
            legalBalls = state.legalBalls,
            oversFormatted = state.oversFormatted,
            runRate = state.currentRunRate,
            targetRuns = state.targetRuns,
            totalOversLimit = state.totalOversLimit,
            fours = state.fours,
            sixes = state.sixes,
            wides = state.wides,
            noBalls = state.noBalls,
            resultSummary = state.buildResultSummary(),
            eventsSerialized = DeliveryRecord.serializeList(state.deliveries),
            battingTeamName = state.battingTeamName,
            bowlingTeamName = state.bowlingTeamName,
            scorecardJson = scorecard?.toJson().orEmpty(),
            hasTwoInnings = state.firstInnings != null,
            firstInningsJson = state.firstInnings?.toJson().orEmpty(),
            savedAt = System.currentTimeMillis()
        )
        return savedMatchDao.insertMatch(record)
    }

    suspend fun deleteMatch(id: Long) {
        savedMatchDao.deleteMatchById(id)
    }
}
