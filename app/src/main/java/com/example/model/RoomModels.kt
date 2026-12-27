package com.example.model

import com.example.data.PlayerEntity
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom

enum class RoomTransport {
    NONE,
    CLOUD,
    LOCAL_WIFI
}

enum class RoomRole {
    HOST,
    SCORER,
    VIEWER
}

data class RoomPlayerEntry(
    val name: String,
    val team: String
)

data class RoomMemberInfo(
    val id: String,
    val displayName: String,
    val canScore: Boolean,
    val isHost: Boolean
)

data class DiscoveredLocalRoom(
    val roomCode: String,
    val matchTitle: String,
    val hostName: String,
    val hostAddress: String,
    val port: Int
)

data class RoomSnapshot(
    val matchTitle: String = "Turf Match 1",
    val deliveries: List<DeliveryRecord> = emptyList(),
    val targetRuns: Int? = null,
    val totalOversLimit: Int? = null,
    val wideAddsExtra: Boolean = true,
    val noBallAddsExtra: Boolean = true,
    val trackPlayers: Boolean = false,
    val battingTeam: String = "A",
    val teamAName: String = "Team A",
    val teamBName: String = "Team B",
    val teamAMaxPlayers: Int = 7,
    val teamBMaxPlayers: Int = 7,
    val strikerName: String = "",
    val nonStrikerName: String = "",
    val bowlerName: String = "",
    val players: List<RoomPlayerEntry> = emptyList(),
    val inningsNumber: Int = 1,
    val firstInnings: InningsSnapshot? = null
) {
    fun toLiveMatchState(existing: LiveMatchState): LiveMatchState {
        return existing.copy(
            matchTitle = matchTitle.ifBlank { "Turf Match 1" },
            deliveries = deliveries,
            targetRuns = targetRuns,
            totalOversLimit = totalOversLimit,
            wideAddsExtra = wideAddsExtra,
            noBallAddsExtra = noBallAddsExtra,
            trackPlayers = trackPlayers,
            battingTeam = if (battingTeam == "B") "B" else "A",
            teamAName = teamAName.ifBlank { "Team A" },
            teamBName = teamBName.ifBlank { "Team B" },
            teamAMaxPlayers = teamAMaxPlayers.coerceIn(2, 15),
            teamBMaxPlayers = teamBMaxPlayers.coerceIn(2, 15),
            strikerName = strikerName,
            nonStrikerName = nonStrikerName,
            bowlerName = bowlerName,
            inningsNumber = if (inningsNumber == 2) 2 else 1,
            firstInnings = firstInnings
        )
    }

    fun toJsonObject(): JSONObject {
        val root = JSONObject()
        root.put("matchTitle", matchTitle)
        if (targetRuns != null) root.put("targetRuns", targetRuns) else root.put("targetRuns", JSONObject.NULL)
        if (totalOversLimit != null) root.put("totalOversLimit", totalOversLimit) else root.put("totalOversLimit", JSONObject.NULL)
        root.put("wideAddsExtra", wideAddsExtra)
        root.put("noBallAddsExtra", noBallAddsExtra)
        root.put("trackPlayers", trackPlayers)
        root.put("battingTeam", battingTeam)
        root.put("teamAName", teamAName)
        root.put("teamBName", teamBName)
        root.put("teamAMaxPlayers", teamAMaxPlayers)
        root.put("teamBMaxPlayers", teamBMaxPlayers)
        root.put("strikerName", strikerName)
        root.put("nonStrikerName", nonStrikerName)
        root.put("bowlerName", bowlerName)
        root.put("inningsNumber", if (inningsNumber == 2) 2 else 1)
        if (firstInnings != null) {
            root.put("firstInnings", firstInnings.toJson())
        } else {
            root.put("firstInnings", JSONObject.NULL)
        }

        val dArr = JSONArray()
        for (d in deliveries.takeLast(600)) {
            dArr.put(
                JSONObject().apply {
                    put("e", d.event.name)
                    put("r", d.runsAdded)
                    put("s", d.strikerName)
                    put("ns", d.nonStrikerName)
                    put("b", d.bowlerName)
                    put("out", d.dismissedBatterName)
                }
            )
        }
        root.put("deliveries", dArr)

        val pArr = JSONArray()
        for (p in players.take(40)) {
            pArr.put(
                JSONObject().apply {
                    put("name", p.name)
                    put("team", if (p.team == "B") "B" else "A")
                }
            )
        }
        root.put("players", pArr)
        return root
    }

    companion object {
        fun fromLiveState(state: LiveMatchState, players: List<PlayerEntity>): RoomSnapshot {
            return RoomSnapshot(
                matchTitle = state.matchTitle.trim().ifBlank { "Turf Match 1" }.take(80),
                deliveries = state.deliveries.takeLast(600),
                targetRuns = state.targetRuns?.takeIf { it in 1..9999 },
                totalOversLimit = state.totalOversLimit?.takeIf { it in 1..99 },
                wideAddsExtra = state.wideAddsExtra,
                noBallAddsExtra = state.noBallAddsExtra,
                trackPlayers = state.trackPlayers,
                battingTeam = if (state.battingTeam == "B") "B" else "A",
                teamAName = state.teamAName.trim().ifBlank { "Team A" }.take(40),
                teamBName = state.teamBName.trim().ifBlank { "Team B" }.take(40),
                teamAMaxPlayers = state.teamAMaxPlayers.coerceIn(2, 15),
                teamBMaxPlayers = state.teamBMaxPlayers.coerceIn(2, 15),
                strikerName = state.strikerName.trim().take(40),
                nonStrikerName = state.nonStrikerName.trim().take(40),
                bowlerName = state.bowlerName.trim().take(40),
                players = players.take(40).map {
                    RoomPlayerEntry(
                        name = it.name.trim().take(40),
                        team = if (it.team == "B") "B" else "A"
                    )
                }.filter { it.name.isNotBlank() },
                inningsNumber = if (state.inningsNumber == 2) 2 else 1,
                firstInnings = state.firstInnings
            )
        }

        fun fromJsonObject(obj: JSONObject): RoomSnapshot {
            val dList = mutableListOf<DeliveryRecord>()
            val dArr = obj.optJSONArray("deliveries") ?: JSONArray()
            for (i in 0 until dArr.length()) {
                val item = dArr.optJSONObject(i) ?: continue
                val evName = item.optString("e")
                val ev = DeliveryEvent.entries.firstOrNull { it.name == evName } ?: continue
                dList.add(
                    DeliveryRecord(
                        event = ev,
                        runsAdded = item.optInt("r", ev.defaultRuns),
                        strikerName = item.optString("s", ""),
                        nonStrikerName = item.optString("ns", ""),
                        bowlerName = item.optString("b", ""),
                        dismissedBatterName = item.optString("out", "")
                    )
                )
            }

            val pList = mutableListOf<RoomPlayerEntry>()
            val pArr = obj.optJSONArray("players") ?: JSONArray()
            for (i in 0 until pArr.length()) {
                val item = pArr.optJSONObject(i) ?: continue
                val name = item.optString("name").trim()
                if (name.isNotBlank()) {
                    pList.add(
                        RoomPlayerEntry(
                            name = name.take(40),
                            team = if (item.optString("team") == "B") "B" else "A"
                        )
                    )
                }
            }

            val target = if (obj.has("targetRuns") && !obj.isNull("targetRuns")) {
                obj.optInt("targetRuns").takeIf { it in 1..9999 }
            } else null

            val oversLimit = if (obj.has("totalOversLimit") && !obj.isNull("totalOversLimit")) {
                obj.optInt("totalOversLimit").takeIf { it in 1..99 }
            } else null

            val firstInnings = if (obj.has("firstInnings") && !obj.isNull("firstInnings")) {
                InningsSnapshot.fromJson(obj.optString("firstInnings", ""))
            } else null

            return RoomSnapshot(
                matchTitle = obj.optString("matchTitle", "Turf Match 1").ifBlank { "Turf Match 1" },
                deliveries = dList,
                targetRuns = target,
                totalOversLimit = oversLimit,
                wideAddsExtra = obj.optBoolean("wideAddsExtra", true),
                noBallAddsExtra = obj.optBoolean("noBallAddsExtra", true),
                trackPlayers = obj.optBoolean("trackPlayers", false),
                battingTeam = if (obj.optString("battingTeam") == "B") "B" else "A",
                teamAName = obj.optString("teamAName", "Team A").ifBlank { "Team A" },
                teamBName = obj.optString("teamBName", "Team B").ifBlank { "Team B" },
                teamAMaxPlayers = obj.optInt("teamAMaxPlayers", 7).coerceIn(2, 15),
                teamBMaxPlayers = obj.optInt("teamBMaxPlayers", 7).coerceIn(2, 15),
                strikerName = obj.optString("strikerName", ""),
                nonStrikerName = obj.optString("nonStrikerName", ""),
                bowlerName = obj.optString("bowlerName", ""),
                players = pList,
                inningsNumber = if (obj.optInt("inningsNumber", 1) == 2) 2 else 1,
                firstInnings = firstInnings
            )
        }
    }
}

data class ActiveRoomSession(
    val transport: RoomTransport = RoomTransport.NONE,
    val roomCode: String = "",
    val hostName: String = "",
    val role: RoomRole = RoomRole.VIEWER,
    val openScoring: Boolean = false,
    val active: Boolean = true,
    val localServerUrl: String = "",
    val lastUpdatedByName: String = "",
    val version: Long = 0L,
    val members: List<RoomMemberInfo> = emptyList(),
    val controllerUids: List<String> = emptyList(),
    val memberUids: List<String> = emptyList()
) {
    val isConnected: Boolean get() = transport != RoomTransport.NONE && roomCode.isNotBlank()
    val canControl: Boolean
        get() = !isConnected || role == RoomRole.HOST || role == RoomRole.SCORER || openScoring
}

object RoomCodeGenerator {
    private const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun generate(length: Int = 6): String {
        val sb = StringBuilder(length)
        repeat(length) {
            sb.append(CHARS[random.nextInt(CHARS.length)])
        }
        return sb.toString()
    }

    fun normalize(raw: String): String {
        return raw.trim().uppercase().filter { it in 'A'..'Z' || it in '0'..'9' }.take(10)
    }
}
