package com.example.model

import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class DeliveryEvent(
    val defaultRuns: Int,
    val isLegalBall: Boolean,
    val isWicket: Boolean,
    val shortLabel: String,
    val undoLabel: String
) {
    DOT(defaultRuns = 0, isLegalBall = true, isWicket = false, shortLabel = "•", undoLabel = "DOT (0)"),
    RUN_1(defaultRuns = 1, isLegalBall = true, isWicket = false, shortLabel = "1", undoLabel = "1 RUN"),
    RUN_2(defaultRuns = 2, isLegalBall = true, isWicket = false, shortLabel = "2", undoLabel = "2 RUNS"),
    RUN_3(defaultRuns = 3, isLegalBall = true, isWicket = false, shortLabel = "3", undoLabel = "3 RUNS"),
    FOUR(defaultRuns = 4, isLegalBall = true, isWicket = false, shortLabel = "4", undoLabel = "FOUR (4)"),
    SIX(defaultRuns = 6, isLegalBall = true, isWicket = false, shortLabel = "6", undoLabel = "SIX (6)"),
    WIDE(defaultRuns = 1, isLegalBall = false, isWicket = false, shortLabel = "Wd", undoLabel = "WIDE"),
    NO_BALL(defaultRuns = 1, isLegalBall = false, isWicket = false, shortLabel = "Nb", undoLabel = "NO BALL"),
    WICKET(defaultRuns = 0, isLegalBall = true, isWicket = true, shortLabel = "W", undoLabel = "WICKET");

    fun runsForRule(wideAddsExtra: Boolean, noBallAddsExtra: Boolean): Int = when (this) {
        WIDE -> if (wideAddsExtra) 1 else 0
        NO_BALL -> if (noBallAddsExtra) 1 else 0
        else -> defaultRuns
    }

    companion object {
        fun deserializeLegacy(raw: String): List<DeliveryEvent> {
            if (raw.isBlank()) return emptyList()
            return raw.split(",").mapNotNull { token ->
                entries.firstOrNull { it.name == token.trim() }
            }
        }
    }
}

/**
 * Lossless event-sourced delivery record storing the exact runs credited under the rule active
 * when bowled, plus active batters and bowler so Undo restores player stats accurately.
 */
data class DeliveryRecord(
    val event: DeliveryEvent,
    val runsAdded: Int,
    val strikerName: String = "",
    val nonStrikerName: String = "",
    val bowlerName: String = "",
    val dismissedBatterName: String = ""
) {
    val isLegalBall: Boolean get() = event.isLegalBall
    val isWicket: Boolean get() = event.isWicket

    companion object {
        fun serializeList(list: List<DeliveryRecord>): String {
            val array = JSONArray()
            for (r in list) {
                val obj = JSONObject()
                obj.put("e", r.event.name)
                obj.put("r", r.runsAdded)
                obj.put("s", r.strikerName)
                obj.put("ns", r.nonStrikerName)
                obj.put("b", r.bowlerName)
                obj.put("out", r.dismissedBatterName)
                array.put(obj)
            }
            return array.toString()
        }

        fun deserializeList(json: String): List<DeliveryRecord> {
            if (json.isBlank()) return emptyList()
            return runCatching {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.getJSONObject(i)
                        val evName = obj.optString("e")
                        val ev = DeliveryEvent.entries.firstOrNull { it.name == evName } ?: continue
                        add(
                            DeliveryRecord(
                                event = ev,
                                runsAdded = obj.optInt("r", ev.defaultRuns),
                                strikerName = obj.optString("s", ""),
                                nonStrikerName = obj.optString("ns", ""),
                                bowlerName = obj.optString("b", ""),
                                dismissedBatterName = obj.optString("out", "")
                            )
                        )
                    }
                }
            }.getOrElse {
                // Fallback for legacy comma-separated events
                DeliveryEvent.deserializeLegacy(json).map {
                    DeliveryRecord(event = it, runsAdded = it.defaultRuns)
                }
            }
        }
    }
}

data class OverSummary(
    val overNumber: Int,
    val deliveries: List<DeliveryRecord>,
    val runsInOver: Int,
    val wicketsInOver: Int,
    val isComplete: Boolean,
    val bowlerName: String = ""
)

data class BattingStat(
    val name: String,
    val runs: Int = 0,
    val balls: Int = 0,
    val fours: Int = 0,
    val sixes: Int = 0,
    val isOut: Boolean = false
) {
    val strikeRate: String
        get() = if (balls <= 0) "0.0" else String.format(Locale.US, "%.1f", runs * 100.0 / balls)
}

data class BowlingStat(
    val name: String,
    val legalBalls: Int = 0,
    val runsConceded: Int = 0,
    val wickets: Int = 0,
    val wides: Int = 0,
    val noBalls: Int = 0
) {
    val oversFormatted: String get() = LiveMatchState.formatOvers(legalBalls)
    val economy: String get() = LiveMatchState.formatRate(runsConceded, legalBalls)
}

data class MatchScorecardSnapshot(
    val battingTeamName: String,
    val bowlingTeamName: String,
    val batters: List<BattingStat>,
    val bowlers: List<BowlingStat>
) {
    fun toJson(): String {
        val root = JSONObject()
        root.put("bt", battingTeamName)
        root.put("blt", bowlingTeamName)
        val bArr = JSONArray()
        for (b in batters) {
            bArr.put(JSONObject().apply {
                put("n", b.name); put("r", b.runs); put("b", b.balls)
                put("f", b.fours); put("s", b.sixes); put("o", b.isOut)
            })
        }
        val bwArr = JSONArray()
        for (bw in bowlers) {
            bwArr.put(JSONObject().apply {
                put("n", bw.name); put("lb", bw.legalBalls); put("r", bw.runsConceded)
                put("w", bw.wickets); put("wd", bw.wides); put("nb", bw.noBalls)
            })
        }
        root.put("batters", bArr)
        root.put("bowlers", bwArr)
        return root.toString()
    }

    companion object {
        fun fromJson(raw: String): MatchScorecardSnapshot? {
            if (raw.isBlank()) return null
            return runCatching {
                val root = JSONObject(raw)
                val bArr = root.optJSONArray("batters") ?: JSONArray()
                val batters = buildList {
                    for (i in 0 until bArr.length()) {
                        val o = bArr.getJSONObject(i)
                        add(
                            BattingStat(
                                name = o.optString("n"),
                                runs = o.optInt("r"),
                                balls = o.optInt("b"),
                                fours = o.optInt("f"),
                                sixes = o.optInt("s"),
                                isOut = o.optBoolean("o")
                            )
                        )
                    }
                }
                val bwArr = root.optJSONArray("bowlers") ?: JSONArray()
                val bowlers = buildList {
                    for (i in 0 until bwArr.length()) {
                        val o = bwArr.getJSONObject(i)
                        add(
                            BowlingStat(
                                name = o.optString("n"),
                                legalBalls = o.optInt("lb"),
                                runsConceded = o.optInt("r"),
                                wickets = o.optInt("w"),
                                wides = o.optInt("wd"),
                                noBalls = o.optInt("nb")
                            )
                        )
                    }
                }
                MatchScorecardSnapshot(
                    battingTeamName = root.optString("bt", "Team A"),
                    bowlingTeamName = root.optString("blt", "Team B"),
                    batters = batters,
                    bowlers = bowlers
                )
            }.getOrNull()
        }
    }
}

enum class MatchStatus {
    LIVE,
    TARGET_REACHED,
    TIED,
    OVERS_COMPLETE,
    ALL_OUT
}

data class InningsSnapshot(
    val teamId: String, // "A" or "B"
    val teamName: String,
    val bowlingTeamName: String,
    val deliveries: List<DeliveryRecord>,
    val scorecard: MatchScorecardSnapshot? = null
) {
    val totalRuns: Int get() = deliveries.sumOf { it.runsAdded }
    val wickets: Int get() = deliveries.count { it.isWicket }
    val legalBalls: Int get() = deliveries.count { it.isLegalBall }
    val fours: Int get() = deliveries.count { it.event == DeliveryEvent.FOUR }
    val sixes: Int get() = deliveries.count { it.event == DeliveryEvent.SIX }
    val wides: Int get() = deliveries.count { it.event == DeliveryEvent.WIDE }
    val noBalls: Int get() = deliveries.count { it.event == DeliveryEvent.NO_BALL }
    val oversFormatted: String get() = LiveMatchState.formatOvers(legalBalls)
    val runRate: String get() = LiveMatchState.formatRate(totalRuns, legalBalls)
    val extraRunsTotal: Int get() = deliveries.filter { !it.isLegalBall }.sumOf { it.runsAdded }
    val oversList: List<OverSummary> get() = LiveMatchState.groupIntoOvers(deliveries)

    fun toJson(): String {
        val obj = JSONObject()
        obj.put("tid", teamId)
        obj.put("tn", teamName)
        obj.put("btn", bowlingTeamName)
        obj.put("ev", DeliveryRecord.serializeList(deliveries))
        if (scorecard != null) {
            obj.put("sc", scorecard.toJson())
        }
        return obj.toString()
    }

    fun toFirestoreMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "teamId" to (if (teamId == "B") "B" else "A"),
            "teamName" to teamName.trim().ifBlank { "Team A" }.take(40),
            "bowlingTeamName" to bowlingTeamName.trim().ifBlank { "Team B" }.take(40),
            "deliveries" to deliveries.takeLast(600).map { d ->
                mapOf(
                    "e" to d.event.name,
                    "r" to d.runsAdded.toLong(),
                    "s" to d.strikerName.take(40),
                    "ns" to d.nonStrikerName.take(40),
                    "b" to d.bowlerName.take(40),
                    "out" to d.dismissedBatterName.take(40)
                )
            }
        )
        return map
    }

    companion object {
        fun fromJson(raw: String): InningsSnapshot? {
            if (raw.isBlank()) return null
            return runCatching {
                val obj = JSONObject(raw)
                val evRaw = obj.optString("ev", "")
                val deliveries = DeliveryRecord.deserializeList(evRaw)
                val scRaw = obj.optString("sc", "")
                val tid = if (obj.optString("tid") == "B") "B" else "A"
                val tn = obj.optString("tn", if (tid == "A") "Team A" else "Team B")
                val btn = obj.optString("btn", if (tid == "A") "Team B" else "Team A")
                InningsSnapshot(
                    teamId = tid,
                    teamName = tn,
                    bowlingTeamName = btn,
                    deliveries = deliveries,
                    scorecard = MatchScorecardSnapshot.fromJson(scRaw)
                )
            }.getOrNull()
        }

        fun fromFirestoreMap(map: Map<*, *>?): InningsSnapshot? {
            if (map == null) return null
            val tid = if (map["teamId"] == "B") "B" else "A"
            val tn = (map["teamName"] as? String)?.ifBlank { if (tid == "A") "Team A" else "Team B" }
                ?: if (tid == "A") "Team A" else "Team B"
            val btn = (map["bowlingTeamName"] as? String)?.ifBlank { if (tid == "A") "Team B" else "Team A" }
                ?: if (tid == "A") "Team B" else "Team A"
            val deliveriesRaw = map["deliveries"] as? List<*> ?: emptyList<Any>()
            val deliveries = deliveriesRaw.mapNotNull { entry ->
                val dm = entry as? Map<*, *> ?: return@mapNotNull null
                val evName = dm["e"] as? String ?: return@mapNotNull null
                val ev = DeliveryEvent.entries.firstOrNull { it.name == evName } ?: return@mapNotNull null
                DeliveryRecord(
                    event = ev,
                    runsAdded = (dm["r"] as? Number)?.toInt() ?: ev.defaultRuns,
                    strikerName = dm["s"] as? String ?: "",
                    nonStrikerName = dm["ns"] as? String ?: "",
                    bowlerName = dm["b"] as? String ?: "",
                    dismissedBatterName = dm["out"] as? String ?: ""
                )
            }
            return InningsSnapshot(
                teamId = tid,
                teamName = tn,
                bowlingTeamName = btn,
                deliveries = deliveries,
                scorecard = LiveMatchState(
                    deliveries = deliveries,
                    battingTeam = tid,
                    teamAName = if (tid == "A") tn else btn,
                    teamBName = if (tid == "B") tn else btn,
                    trackPlayers = deliveries.any { it.strikerName.isNotBlank() || it.bowlerName.isNotBlank() }
                ).buildScorecardSnapshot()
            )
        }
    }
}

data class TeamConfig(
    val id: String, // "A" or "B"
    val name: String,
    val maxPlayers: Int
)

data class LiveMatchState(
    val matchTitle: String = "Turf Match 1",
    val deliveries: List<DeliveryRecord> = emptyList(),
    val targetRuns: Int? = null,
    val totalOversLimit: Int? = null,
    val keepScreenOn: Boolean = false,
    val isDarkMode: Boolean = false,

    // Turf Rules Settings
    val wideAddsExtra: Boolean = true,
    val noBallAddsExtra: Boolean = true,
    val trackPlayers: Boolean = false,

    // Team Setup
    val battingTeam: String = "A", // "A" or "B"
    val teamAName: String = "Team A",
    val teamBName: String = "Team B",
    val teamAMaxPlayers: Int = 7,
    val teamBMaxPlayers: Int = 7,

    // Active On-Field Players (used when trackPlayers == true)
    val strikerName: String = "",
    val nonStrikerName: String = "",
    val bowlerName: String = "",

    // Unified Match Innings Tracking (1st & 2nd innings stay inside the same match!)
    val inningsNumber: Int = 1,
    val firstInnings: InningsSnapshot? = null
) {
    val totalRuns: Int get() = deliveries.sumOf { it.runsAdded }
    val wickets: Int get() = deliveries.count { it.isWicket }
    val legalBalls: Int get() = deliveries.count { it.isLegalBall }
    val wides: Int get() = deliveries.count { it.event == DeliveryEvent.WIDE }
    val noBalls: Int get() = deliveries.count { it.event == DeliveryEvent.NO_BALL }
    val extraRunsTotal: Int
        get() = deliveries.filter { !it.isLegalBall }.sumOf { it.runsAdded }
    val fours: Int get() = deliveries.count { it.event == DeliveryEvent.FOUR }
    val sixes: Int get() = deliveries.count { it.event == DeliveryEvent.SIX }
    val canUndo: Boolean get() = deliveries.isNotEmpty()
    val lastRecord: DeliveryRecord? get() = deliveries.lastOrNull()
    val lastEvent: DeliveryEvent? get() = deliveries.lastOrNull()?.event

    val battingTeamName: String get() = if (battingTeam == "A") teamAName else teamBName
    val bowlingTeamName: String get() = if (battingTeam == "A") teamBName else teamAName
    val bowlingTeam: String get() = if (battingTeam == "A") "B" else "A"
    val battingTeamSize: Int get() = if (battingTeam == "A") teamAMaxPlayers else teamBMaxPlayers

    val maxWickets: Int
        get() = if (trackPlayers) (battingTeamSize - 1).coerceAtLeast(1) else 10

    val oversFormatted: String get() = formatOvers(legalBalls)
    val currentRunRate: String get() = formatRate(totalRuns, legalBalls)

    val runsNeeded: Int? get() = targetRuns?.let { (it - totalRuns).coerceAtLeast(0) }
    val ballsRemaining: Int? get() = totalOversLimit?.let { ((it * 6) - legalBalls).coerceAtLeast(0) }

    val requiredRunRate: String?
        get() {
            val needed = runsNeeded ?: return null
            val remaining = ballsRemaining ?: return null
            if (needed <= 0 || remaining <= 0) return null
            return formatRate(needed, remaining)
        }

    val chaseProgress: Float
        get() {
            val target = targetRuns ?: return 0f
            if (target <= 0) return 0f
            return (totalRuns.toFloat() / target.toFloat()).coerceIn(0f, 1f)
        }

    val matchStatus: MatchStatus
        get() {
            val target = targetRuns
            if (target != null && totalRuns >= target) return MatchStatus.TARGET_REACHED
            if (wickets >= maxWickets) {
                return if (target != null && totalRuns == target - 1) {
                    MatchStatus.TIED
                } else {
                    MatchStatus.ALL_OUT
                }
            }
            val maxBalls = totalOversLimit?.let { it * 6 }
            if (maxBalls != null && legalBalls >= maxBalls) {
                return if (target != null && totalRuns == target - 1) {
                    MatchStatus.TIED
                } else {
                    MatchStatus.OVERS_COMPLETE
                }
            }
            return MatchStatus.LIVE
        }

    val isInningsComplete: Boolean get() = matchStatus != MatchStatus.LIVE
    val isSecondInnings: Boolean get() = inningsNumber == 2 && firstInnings != null

    val oversList: List<OverSummary> by lazy { groupIntoOvers(deliveries) }

    val currentOver: OverSummary
        get() {
            val all = oversList
            if (all.isEmpty()) return OverSummary(1, emptyList(), 0, 0, false, bowlerName)
            val last = all.last()
            return if (last.isComplete) {
                OverSummary(last.overNumber + 1, emptyList(), 0, 0, false, bowlerName)
            } else {
                last
            }
        }

    val previousOver: OverSummary?
        get() {
            val all = oversList
            if (all.isEmpty()) return null
            val last = all.last()
            return if (last.isComplete) last
            else if (all.size >= 2) all[all.size - 2]
            else null
        }

    val dismissedBatterNames: Set<String>
        get() = deliveries
            .map { it.dismissedBatterName }
            .filter { it.isNotBlank() }
            .toSet()

    val battingStatsMap: Map<String, BattingStat> by lazy {
        val map = linkedMapOf<String, BattingStat>()
        for (d in deliveries) {
            if (d.strikerName.isNotBlank()) {
                val cur = map[d.strikerName] ?: BattingStat(d.strikerName)
                val addRuns = if (d.event.isLegalBall && !d.event.isWicket) d.runsAdded else 0
                val addBall = if (d.event != DeliveryEvent.WIDE) 1 else 0
                map[d.strikerName] = cur.copy(
                    runs = cur.runs + addRuns,
                    balls = cur.balls + addBall,
                    fours = cur.fours + if (d.event == DeliveryEvent.FOUR) 1 else 0,
                    sixes = cur.sixes + if (d.event == DeliveryEvent.SIX) 1 else 0
                )
            }
            if (d.dismissedBatterName.isNotBlank()) {
                val cur = map[d.dismissedBatterName] ?: BattingStat(d.dismissedBatterName)
                map[d.dismissedBatterName] = cur.copy(isOut = true)
            }
        }
        map
    }

    val bowlingStatsMap: Map<String, BowlingStat> by lazy {
        val map = linkedMapOf<String, BowlingStat>()
        for (d in deliveries) {
            if (d.bowlerName.isNotBlank()) {
                val cur = map[d.bowlerName] ?: BowlingStat(d.bowlerName)
                map[d.bowlerName] = cur.copy(
                    legalBalls = cur.legalBalls + if (d.isLegalBall) 1 else 0,
                    runsConceded = cur.runsConceded + d.runsAdded,
                    wickets = cur.wickets + if (d.isWicket) 1 else 0,
                    wides = cur.wides + if (d.event == DeliveryEvent.WIDE) 1 else 0,
                    noBalls = cur.noBalls + if (d.event == DeliveryEvent.NO_BALL) 1 else 0
                )
            }
        }
        map
    }

    val strikerStat: BattingStat?
        get() = strikerName.takeIf { it.isNotBlank() }?.let { battingStatsMap[it] ?: BattingStat(it) }

    val nonStrikerStat: BattingStat?
        get() = nonStrikerName.takeIf { it.isNotBlank() }?.let { battingStatsMap[it] ?: BattingStat(it) }

    val bowlerStat: BowlingStat?
        get() = bowlerName.takeIf { it.isNotBlank() }?.let { bowlingStatsMap[it] ?: BowlingStat(it) }

    fun buildScorecardSnapshot(): MatchScorecardSnapshot? {
        if (!trackPlayers && battingStatsMap.isEmpty() && bowlingStatsMap.isEmpty()) return null
        val battersList = battingStatsMap.values.toMutableList()
        if (strikerName.isNotBlank() && battersList.none { it.name == strikerName }) {
            battersList.add(BattingStat(strikerName))
        }
        if (nonStrikerName.isNotBlank() && battersList.none { it.name == nonStrikerName }) {
            battersList.add(BattingStat(nonStrikerName))
        }
        val bowlersList = bowlingStatsMap.values.toList()
        if (battersList.isEmpty() && bowlersList.isEmpty()) return null
        return MatchScorecardSnapshot(
            battingTeamName = battingTeamName,
            bowlingTeamName = bowlingTeamName,
            batters = battersList,
            bowlers = bowlersList
        )
    }

    fun buildResultSummary(): String {
        val first = firstInnings
        val target = targetRuns ?: first?.let { it.totalRuns + 1 }
        if (first != null) {
            return when (matchStatus) {
                MatchStatus.TARGET_REACHED -> {
                    val wktsLeft = (maxWickets - wickets).coerceAtLeast(0)
                    "$battingTeamName won by $wktsLeft wicket${if (wktsLeft == 1) "" else "s"}"
                }
                MatchStatus.TIED -> "Match tied!"
                MatchStatus.OVERS_COMPLETE, MatchStatus.ALL_OUT -> {
                    val margin = (first.totalRuns - totalRuns).coerceAtLeast(0)
                    if (margin == 0) "Match tied!"
                    else "$bowlingTeamName won by $margin run${if (margin == 1) "" else "s"}"
                }
                MatchStatus.LIVE -> {
                    val needed = ((target ?: 0) - totalRuns).coerceAtLeast(0)
                    val runWord = if (needed == 1) "run" else "runs"
                    val balls = ballsRemaining?.let { rem ->
                        " off $rem ${if (rem == 1) "ball" else "balls"}"
                    } ?: ""
                    "$battingTeamName need $needed $runWord$balls"
                }
            }
        }
        return when (matchStatus) {
            MatchStatus.TARGET_REACHED -> {
                val wktsLeft = (maxWickets - wickets).coerceAtLeast(0)
                "Target chased · $wktsLeft wkt${if (wktsLeft == 1) "" else "s"} in hand"
            }
            MatchStatus.TIED -> "Match tied (scores level)"
            MatchStatus.OVERS_COMPLETE -> {
                if (target != null && totalRuns < target) {
                    val short = target - totalRuns
                    "Short by $short ${if (short == 1) "run" else "runs"}"
                } else {
                    "1st innings complete · ${totalRuns}/${wickets}"
                }
            }
            MatchStatus.ALL_OUT -> {
                if (target != null && totalRuns < target) {
                    val short = target - totalRuns
                    "All out · short by $short ${if (short == 1) "run" else "runs"}"
                } else {
                    "All out · ${totalRuns}/${wickets}"
                }
            }
            MatchStatus.LIVE -> {
                if (target != null) {
                    val needed = (target - totalRuns).coerceAtLeast(0)
                    "Target $target · need $needed ${if (needed == 1) "run" else "runs"}"
                } else {
                    "$battingTeamName innings"
                }
            }
        }
    }

    companion object {
        fun formatOvers(legalBalls: Int): String = "${legalBalls / 6}.${legalBalls % 6}"

        fun formatRate(runs: Int, balls: Int): String {
            if (balls <= 0) return "0.00"
            return String.format(Locale.US, "%.2f", runs * 6.0 / balls)
        }

        fun groupIntoOvers(records: List<DeliveryRecord>): List<OverSummary> {
            if (records.isEmpty()) return emptyList()
            val overs = mutableListOf<OverSummary>()
            var current = mutableListOf<DeliveryRecord>()
            var legalCount = 0
            var overNum = 1

            for (record in records) {
                current.add(record)
                if (record.isLegalBall) legalCount++
                if (legalCount == 6) {
                    overs.add(
                        OverSummary(
                            overNumber = overNum,
                            deliveries = current.toList(),
                            runsInOver = current.sumOf { it.runsAdded },
                            wicketsInOver = current.count { it.isWicket },
                            isComplete = true,
                            bowlerName = current.lastOrNull { it.bowlerName.isNotBlank() }?.bowlerName.orEmpty()
                        )
                    )
                    current = mutableListOf()
                    legalCount = 0
                    overNum++
                }
            }

            if (current.isNotEmpty()) {
                overs.add(
                    OverSummary(
                        overNumber = overNum,
                        deliveries = current.toList(),
                        runsInOver = current.sumOf { it.runsAdded },
                        wicketsInOver = current.count { it.isWicket },
                        isComplete = false,
                        bowlerName = current.lastOrNull { it.bowlerName.isNotBlank() }?.bowlerName.orEmpty()
                    )
                )
            }
            return overs
        }
    }
}
