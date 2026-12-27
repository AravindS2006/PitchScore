package com.example.room

import android.net.Uri
import android.util.Log
import com.example.model.BattingStat
import com.example.model.BowlingStat
import com.example.model.DeliveryEvent
import com.example.model.DeliveryRecord
import com.example.model.InningsSnapshot
import com.example.model.LiveMatchState
import com.example.model.MatchStatus
import com.example.model.OverSummary
import com.example.model.RoomMemberInfo
import com.example.model.RoomSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

private const val SERVER_TAG = "PitchScoreWifiServer"

data class LocalServerEvent(
    val snapshot: RoomSnapshot,
    val updatedByName: String,
    val version: Long
)

class LocalWifiRoomServer(
    val roomCode: String,
    val hostName: String,
    initialSnapshot: RoomSnapshot,
    private val onRemoteSnapshotUpdate: (LocalServerEvent) -> Unit,
    private val onMembersChanged: (List<RoomMemberInfo>) -> Unit,
    private val fontBytesProvider: ((String) -> ByteArray?)? = null
) {
    private data class ConnectedClient(
        val id: String,
        var displayName: String,
        var lastSeenMs: Long
    )

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val running = AtomicBoolean(false)
    private val versionCounter = AtomicLong(1L)

    @Volatile
    private var latestSnapshot: RoomSnapshot = initialSnapshot

    @Volatile
    private var openScoring: Boolean = false

    @Volatile
    private var lastUpdatedByName: String = hostName

    @Volatile
    private var lastEmittedMembers: List<RoomMemberInfo> = emptyList()

    private val allowedScorerIds = ConcurrentHashMap.newKeySet<String>()
    private val clients = ConcurrentHashMap<String, ConnectedClient>()
    private val webViewers = ConcurrentHashMap<String, Long>()
    private val fontCache = ConcurrentHashMap<String, ByteArray>()

    var boundPort: Int = PITCHSCORE_DEFAULT_PORT
        private set

    suspend fun start(scope: CoroutineScope): Result<Int> = withContext(Dispatchers.IO) {
        if (running.get()) return@withContext Result.success(boundPort)
        try {
            val wildcard = InetAddress.getByName("0.0.0.0")
            val socket = try {
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(wildcard, PITCHSCORE_DEFAULT_PORT), 50)
                }
            } catch (e: Exception) {
                Log.w(SERVER_TAG, "Default port $PITCHSCORE_DEFAULT_PORT busy, falling back to ephemeral port: ${e.message}")
                ServerSocket().apply {
                    reuseAddress = true
                    bind(InetSocketAddress(wildcard, 0), 50)
                }
            }
            boundPort = socket.localPort
            serverSocket = socket
            running.set(true)
            Log.i(SERVER_TAG, "Wi-Fi room server listening on 0.0.0.0:$boundPort")

            acceptJob = scope.launch(Dispatchers.IO) {
                while (isActive && running.get()) {
                    try {
                        val client = socket.accept()
                        launch(Dispatchers.IO) {
                            handleClient(client)
                        }
                    } catch (_: SocketException) {
                        break
                    } catch (e: Exception) {
                        if (running.get()) {
                            Log.w(SERVER_TAG, "Accept error: ${e.message}")
                        }
                    }
                }
            }
            notifyMembersIfChanged(force = true)
            Result.success(boundPort)
        } catch (e: Exception) {
            Log.e(SERVER_TAG, "Failed to start Wi-Fi room server", e)
            Result.failure(e)
        }
    }

    fun updateSnapshot(snapshot: RoomSnapshot, updatedBy: String = hostName) {
        latestSnapshot = snapshot
        lastUpdatedByName = updatedBy
        versionCounter.incrementAndGet()
    }

    fun setOpenScoring(enabled: Boolean) {
        openScoring = enabled
        versionCounter.incrementAndGet()
        notifyMembersIfChanged(force = true)
    }

    fun setClientCanScore(clientId: String, canScore: Boolean) {
        if (canScore) allowedScorerIds.add(clientId) else allowedScorerIds.remove(clientId)
        versionCounter.incrementAndGet()
        notifyMembersIfChanged(force = true)
    }

    fun getMembersSnapshot(): List<RoomMemberInfo> {
        val now = System.currentTimeMillis()
        clients.entries.removeIf { now - it.value.lastSeenMs > 15_000L }
        val host = RoomMemberInfo(id = "HOST", displayName = hostName, canScore = true, isHost = true)
        val others = clients.values.map {
            RoomMemberInfo(
                id = it.id,
                displayName = it.displayName,
                canScore = openScoring || allowedScorerIds.contains(it.id),
                isHost = false
            )
        }.sortedBy { it.displayName.lowercase() }
        return listOf(host) + others
    }

    private fun getBrowserViewerCount(): Int {
        val now = System.currentTimeMillis()
        webViewers.entries.removeIf { now - it.value > 15_000L }
        return webViewers.size
    }

    fun currentVersion(): Long = versionCounter.get()
    fun isOpenScoring(): Boolean = openScoring

    fun stop() {
        running.set(false)
        acceptJob?.cancel()
        acceptJob = null
        try {
            serverSocket?.close()
        } catch (_: Exception) {
        }
        serverSocket = null
        clients.clear()
        webViewers.clear()
        allowedScorerIds.clear()
        lastEmittedMembers = emptyList()
    }

    private fun handleClient(socket: Socket) {
        socket.soTimeout = 10_000
        try {
            socket.use { s ->
                s.tcpNoDelay = true
                val input = BufferedInputStream(s.getInputStream())
                val requestLine = readLine(input) ?: return
                val parts = requestLine.split(" ")
                if (parts.size < 2) return
                val method = parts[0].uppercase()
                val rawTarget = parts[1]

                var contentLength = 0
                while (true) {
                    val line = readLine(input) ?: break
                    if (line.isEmpty()) break
                    if (line.lowercase().startsWith("content-length:")) {
                        contentLength = line.substringAfter(":").trim().toIntOrNull() ?: 0
                    }
                }

                val body = if (contentLength in 1..300_000) {
                    val buf = ByteArray(contentLength)
                    var readTotal = 0
                    while (readTotal < contentLength) {
                        val n = input.read(buf, readTotal, contentLength - readTotal)
                        if (n <= 0) break
                        readTotal += n
                    }
                    String(buf, 0, readTotal, Charsets.UTF_8)
                } else ""

                val uri = Uri.parse("http://localhost$rawTarget")
                val path = uri.path ?: "/"
                val out = s.getOutputStream()

                if (method == "OPTIONS") {
                    sendEmptyResponse(out, 204, "No Content")
                    return
                }
                if (method == "GET" && path == "/favicon.ico") {
                    sendEmptyResponse(out, 204, "No Content")
                    return
                }
                if (method == "HEAD" && (path == "/" || path == "/index.html")) {
                    sendBinaryResponse(
                        out,
                        200,
                        "text/html; charset=utf-8",
                        buildLiveHtmlPage().toByteArray(Charsets.UTF_8),
                        cacheHeader = "no-store",
                        includeBody = false
                    )
                    return
                }

                when {
                    method == "GET" && (path == "/" || path == "/index.html") -> {
                        sendResponse(out, 200, "text/html; charset=utf-8", buildLiveHtmlPage())
                    }
                    method == "GET" && path == "/font/bebas.ttf" -> {
                        val bytes = fontCache["bebas"] ?: fontBytesProvider?.invoke("bebas")?.also {
                            fontCache["bebas"] = it
                        }
                        if (bytes != null) {
                            sendBinaryResponse(out, 200, "font/ttf", bytes, cacheHeader = "public, max-age=86400")
                        } else {
                            sendResponse(out, 404, "text/plain", "Not found")
                        }
                    }
                    method == "GET" && path == "/state" -> {
                        val clientId = uri.getQueryParameter("clientId").orEmpty().take(64)
                        val clientName = uri.getQueryParameter("name").orEmpty().ifBlank { "Guest" }.take(32)
                        val now = System.currentTimeMillis()
                        if (clientId == "web") {
                            val viewerKey = uri.getQueryParameter("vid").orEmpty().take(32)
                                .ifBlank { s.inetAddress?.hostAddress ?: "web" }
                            if (webViewers.size < 200 || webViewers.containsKey(viewerKey)) {
                                webViewers[viewerKey] = now
                            }
                        } else if (clientId.isNotBlank()) {
                            if (clients.size < 60 || clients.containsKey(clientId)) {
                                clients[clientId] = ConnectedClient(
                                    id = clientId,
                                    displayName = clientName,
                                    lastSeenMs = now
                                )
                            }
                            notifyMembersIfChanged()
                        }
                        val canScore = clientId.isNotBlank() && clientId != "web" &&
                            (openScoring || allowedScorerIds.contains(clientId))
                        val resp = buildStateJson(canScore).toString()
                        sendResponse(out, 200, "application/json; charset=utf-8", resp)
                    }
                    method == "POST" && path == "/update" -> {
                        val json = runCatching { JSONObject(body) }.getOrNull()
                        if (json == null) {
                            sendResponse(out, 400, "application/json", """{"error":"Invalid JSON"}""")
                            return
                        }
                        val clientId = json.optString("clientId").trim()
                        val clientName = json.optString("clientName", "Co-Scorer").ifBlank { "Co-Scorer" }.take(32)
                        val canScore = clientId.isNotBlank() && clientId != "web" &&
                            (openScoring || allowedScorerIds.contains(clientId))
                        if (!canScore) {
                            sendResponse(out, 403, "application/json", """{"error":"Viewer mode: ask host for scoring access"}""")
                            return
                        }
                        val snapObj = json.optJSONObject("snapshot")
                        if (snapObj == null) {
                            sendResponse(out, 400, "application/json", """{"error":"Missing snapshot"}""")
                            return
                        }
                        clients[clientId] = ConnectedClient(clientId, clientName, System.currentTimeMillis())
                        val parsed = RoomSnapshot.fromJsonObject(snapObj)
                        latestSnapshot = parsed
                        lastUpdatedByName = clientName
                        val ver = versionCounter.incrementAndGet()
                        onRemoteSnapshotUpdate(LocalServerEvent(parsed, clientName, ver))
                        notifyMembersIfChanged()
                        sendResponse(out, 200, "application/json; charset=utf-8", buildStateJson(true).toString())
                    }
                    method == "POST" && path == "/leave" -> {
                        val json = runCatching { JSONObject(body) }.getOrNull()
                        val clientId = json?.optString("clientId").orEmpty()
                        if (clientId.isNotBlank()) {
                            clients.remove(clientId)
                            allowedScorerIds.remove(clientId)
                            notifyMembersIfChanged()
                        }
                        sendResponse(out, 200, "application/json", """{"ok":true}""")
                    }
                    else -> {
                        sendResponse(out, 404, "application/json", """{"error":"Not found"}""")
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(SERVER_TAG, "Client handler error: ${e.message}")
        }
    }

    private fun notifyMembersIfChanged(force: Boolean = false) {
        val current = getMembersSnapshot()
        if (force || current != lastEmittedMembers) {
            lastEmittedMembers = current
            onMembersChanged(current)
        }
    }

    private fun buildStateJson(yourCanScore: Boolean): JSONObject {
        val snap = latestSnapshot
        val live = snap.toLiveMatchState(LiveMatchState())
        val membersSnapshot = getMembersSnapshot()

        val mArr = JSONArray()
        for (m in membersSnapshot) {
            mArr.put(
                JSONObject().apply {
                    put("id", m.id)
                    put("displayName", m.displayName)
                    put("canScore", m.canScore)
                    put("isHost", m.isHost)
                }
            )
        }

        val firstSummary = live.firstInnings?.let { first ->
            JSONObject().apply {
                put("teamId", first.teamId)
                put("teamName", first.teamName)
                put("runs", first.totalRuns)
                put("wickets", first.wickets)
                put("overs", first.oversFormatted)
            }
        }

        val firstDetail = live.firstInnings?.let { first -> buildInningsDetailJson(first) }
        val liveScorecard = buildLiveScorecardJson(live)

        return JSONObject().apply {
            put("roomCode", roomCode)
            put("hostName", hostName)
            put("openScoring", openScoring)
            put("active", true)
            put("version", versionCounter.get())
            put("lastUpdatedByName", lastUpdatedByName)
            put("yourCanScore", yourCanScore)
            put("browserViewers", getBrowserViewerCount())
            put("appMembersCount", membersSnapshot.size)
            put("members", mArr)
            put("firstInningsSummary", firstSummary ?: JSONObject.NULL)
            put("firstInningsDetail", firstDetail ?: JSONObject.NULL)
            put("liveScorecard", liveScorecard)
            put("snapshot", snap.toJsonObject())
        }
    }

    private fun buildLiveScorecardJson(live: LiveMatchState): JSONObject {
        val statusLabel = when (live.matchStatus) {
            MatchStatus.LIVE -> if (live.isSecondInnings) "LIVE · 2ND INN" else "LIVE"
            MatchStatus.TARGET_REACHED -> if (live.isSecondInnings) "MATCH WON" else "CHASED"
            MatchStatus.TIED -> "MATCH TIED"
            else -> if (live.isSecondInnings) "MATCH OVER" else "INNINGS OVER"
        }

        // Include active striker / non-striker / bowler even before they face or bowl a ball
        val battersMap = linkedMapOf<String, BattingStat>()
        live.battingStatsMap.forEach { (k, v) -> battersMap[k] = v }
        if (live.strikerName.isNotBlank() && !battersMap.containsKey(live.strikerName)) {
            battersMap[live.strikerName] = BattingStat(live.strikerName)
        }
        if (live.nonStrikerName.isNotBlank() && !battersMap.containsKey(live.nonStrikerName)) {
            battersMap[live.nonStrikerName] = BattingStat(live.nonStrikerName)
        }

        val bowlersMap = linkedMapOf<String, BowlingStat>()
        live.bowlingStatsMap.forEach { (k, v) -> bowlersMap[k] = v }
        if (live.bowlerName.isNotBlank() && !bowlersMap.containsKey(live.bowlerName)) {
            bowlersMap[live.bowlerName] = BowlingStat(live.bowlerName)
        }

        val battersArr = JSONArray()
        battersMap.values.forEach { b ->
            battersArr.put(
                batterJson(
                    stat = b,
                    isStriker = b.name == live.strikerName,
                    isNonStriker = b.name == live.nonStrikerName
                )
            )
        }

        val bowlersArr = JSONArray()
        bowlersMap.values.forEach { bw ->
            bowlersArr.put(bowlerJson(stat = bw, isCurrent = bw.name == live.bowlerName))
        }

        val oversArr = JSONArray()
        live.oversList.forEach { oversArr.put(overJson(it)) }

        val targetInfoText = when {
            live.isSecondInnings || live.targetRuns != null || live.isInningsComplete -> live.buildResultSummary()
            else -> ""
        }

        return JSONObject().apply {
            put("matchTitle", live.matchTitle)
            put("inningsNumber", live.inningsNumber)
            put("battingTeamName", live.battingTeamName)
            put("bowlingTeamName", live.bowlingTeamName)
            put("runs", live.totalRuns)
            put("wickets", live.wickets)
            put("maxWickets", live.maxWickets)
            put("overs", live.oversFormatted)
            put("oversLimit", live.totalOversLimit ?: JSONObject.NULL)
            put("targetRuns", live.targetRuns ?: JSONObject.NULL)
            put("runsNeeded", live.runsNeeded ?: JSONObject.NULL)
            put("ballsRemaining", live.ballsRemaining ?: JSONObject.NULL)
            put("crr", live.currentRunRate)
            put("rrr", live.requiredRunRate ?: JSONObject.NULL)
            put("fours", live.fours)
            put("sixes", live.sixes)
            put("wides", live.wides)
            put("noBalls", live.noBalls)
            put("extrasTotal", live.extraRunsTotal)
            put("trackPlayers", live.trackPlayers)
            put("isLive", live.matchStatus == MatchStatus.LIVE)
            put("status", live.matchStatus.name)
            put("statusLabel", statusLabel)
            put("resultSummary", targetInfoText)
            put("striker", live.strikerStat?.let { batterJson(it, isStriker = true, isNonStriker = false) } ?: JSONObject.NULL)
            put("nonStriker", live.nonStrikerStat?.let { batterJson(it, isStriker = false, isNonStriker = true) } ?: JSONObject.NULL)
            put("bowler", live.bowlerStat?.let { bowlerJson(it, isCurrent = true) } ?: JSONObject.NULL)
            put("batters", battersArr)
            put("bowlers", bowlersArr)
            put("currentOver", overJson(live.currentOver))
            put("previousOver", live.previousOver?.let { overJson(it) } ?: JSONObject.NULL)
            put("oversList", oversArr)
        }
    }

    private fun buildInningsDetailJson(innings: InningsSnapshot): JSONObject {
        val tempState = LiveMatchState(
            deliveries = innings.deliveries,
            battingTeam = innings.teamId,
            teamAName = if (innings.teamId == "A") innings.teamName else innings.bowlingTeamName,
            teamBName = if (innings.teamId == "B") innings.teamName else innings.bowlingTeamName,
            trackPlayers = innings.deliveries.any { it.strikerName.isNotBlank() || it.bowlerName.isNotBlank() }
        )
        val battersArr = JSONArray()
        (innings.scorecard?.batters ?: tempState.battingStatsMap.values.toList()).forEach { b ->
            battersArr.put(batterJson(b, isStriker = false, isNonStriker = false))
        }
        val bowlersArr = JSONArray()
        (innings.scorecard?.bowlers ?: tempState.bowlingStatsMap.values.toList()).forEach { bw ->
            bowlersArr.put(bowlerJson(bw, isCurrent = false))
        }
        val oversArr = JSONArray()
        innings.oversList.forEach { oversArr.put(overJson(it)) }

        return JSONObject().apply {
            put("teamId", innings.teamId)
            put("teamName", innings.teamName)
            put("bowlingTeamName", innings.bowlingTeamName)
            put("runs", innings.totalRuns)
            put("wickets", innings.wickets)
            put("overs", innings.oversFormatted)
            put("crr", innings.runRate)
            put("fours", innings.fours)
            put("sixes", innings.sixes)
            put("wides", innings.wides)
            put("noBalls", innings.noBalls)
            put("extrasTotal", innings.extraRunsTotal)
            put("batters", battersArr)
            put("bowlers", bowlersArr)
            put("oversList", oversArr)
        }
    }

    private fun batterJson(stat: BattingStat, isStriker: Boolean, isNonStriker: Boolean): JSONObject =
        JSONObject().apply {
            put("name", stat.name)
            put("runs", stat.runs)
            put("balls", stat.balls)
            put("fours", stat.fours)
            put("sixes", stat.sixes)
            put("sr", stat.strikeRate)
            put("isOut", stat.isOut)
            put("isStriker", isStriker)
            put("isNonStriker", isNonStriker)
        }

    private fun bowlerJson(stat: BowlingStat, isCurrent: Boolean): JSONObject =
        JSONObject().apply {
            put("name", stat.name)
            put("overs", stat.oversFormatted)
            put("runs", stat.runsConceded)
            put("wickets", stat.wickets)
            put("wides", stat.wides)
            put("noBalls", stat.noBalls)
            put("eco", stat.economy)
            put("isCurrent", isCurrent)
        }

    private fun overJson(over: OverSummary): JSONObject {
        val bArr = JSONArray()
        over.deliveries.forEach { d -> bArr.put(ballJson(d)) }
        return JSONObject().apply {
            put("overNumber", over.overNumber)
            put("bowlerName", over.bowlerName)
            put("runs", over.runsInOver)
            put("wickets", over.wicketsInOver)
            put("isComplete", over.isComplete)
            put("balls", bArr)
        }
    }

    private fun ballJson(record: DeliveryRecord): JSONObject {
        val label = if (!record.isLegalBall && record.runsAdded == 0) {
            "${record.event.shortLabel}0"
        } else {
            record.event.shortLabel
        }
        val cls = when (record.event) {
            DeliveryEvent.FOUR -> "p4"
            DeliveryEvent.SIX -> "p6"
            DeliveryEvent.WICKET -> "pW"
            DeliveryEvent.WIDE, DeliveryEvent.NO_BALL -> "pE"
            DeliveryEvent.DOT -> "pDot"
            else -> "pRun"
        }
        return JSONObject().apply {
            put("label", label)
            put("cls", cls)
        }
    }

    private fun sendResponse(out: OutputStream, status: Int, contentType: String, body: String) {
        sendBinaryResponse(out, status, contentType, body.toByteArray(Charsets.UTF_8), cacheHeader = "no-store")
    }

    private fun sendEmptyResponse(out: OutputStream, status: Int, statusText: String) {
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Access-Control-Allow-Methods: GET, POST, HEAD, OPTIONS\r\n")
            append("Access-Control-Allow-Headers: Content-Type\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        out.flush()
    }

    private fun sendBinaryResponse(
        out: OutputStream,
        status: Int,
        contentType: String,
        bytes: ByteArray,
        cacheHeader: String = "no-store",
        includeBody: Boolean = true
    ) {
        val statusText = when (status) {
            200 -> "OK"
            204 -> "No Content"
            400 -> "Bad Request"
            403 -> "Forbidden"
            else -> "Not Found"
        }
        val headers = buildString {
            append("HTTP/1.1 $status $statusText\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Cache-Control: $cacheHeader\r\n")
            append("Access-Control-Allow-Origin: *\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.UTF_8))
        if (includeBody) {
            out.write(bytes)
        }
        out.flush()
    }

    private fun readLine(input: BufferedInputStream): String? {
        val out = ByteArrayOutputStream()
        var foundAny = false
        while (true) {
            val b = input.read()
            if (b == -1) return if (foundAny) out.toString("UTF-8") else null
            foundAny = true
            if (b == '\n'.code) break
            if (b != '\r'.code) out.write(b)
            if (out.size() > 8192) break
        }
        return out.toString("UTF-8")
    }

    private fun buildLiveHtmlPage(): String {
        val snap = latestSnapshot
        val live = snap.toLiveMatchState(LiveMatchState())
        val titleEsc = escapeHtml(live.matchTitle)
        val roomEsc = escapeHtml(roomCode)
        return """
            <!doctype html>
            <html lang="en">
            <head>
              <meta charset="utf-8" />
              <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1" />
              <title>$titleEsc · PitchScore</title>
              <style>
                @font-face {
                  font-family: 'PitchDisplay';
                  src: url('/font/bebas.ttf') format('truetype');
                  font-weight: 400;
                  font-style: normal;
                  font-display: swap;
                }
                :root {
                  --bg: #F4F2EC;
                  --card: #FFFFFF;
                  --card-subtle: #F9F8F4;
                  --line: #E0DDD4;
                  --line-soft: #ECEAE3;
                  --ink: #14171A;
                  --ink-2: #3A3F45;
                  --muted: #686E75;
                  --accent: #0F6B43;
                  --accent-soft: #EBF5EF;
                  --accent-line: #B7DBC7;
                  --crimson: #B91C1C;
                  --crimson-soft: #FEF2F2;
                  --cobalt: #1D4ED8;
                  --amber: #B45309;
                  --amber-soft: #FEF3C7;
                  --amber-line: #FCD34D;
                  --dot-live: #15803D;
                  --tab-bar: #0F6B43;
                  --font-display: 'PitchDisplay', 'DIN Condensed', 'Arial Narrow', sans-serif;
                  --font-sans: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'Helvetica Neue', Arial, sans-serif;
                }
                [data-theme="dark"] {
                  --bg: #101214;
                  --card: #181B1F;
                  --card-subtle: #1F2328;
                  --line: #2C3138;
                  --line-soft: #23272D;
                  --ink: #F2F1EC;
                  --ink-2: #CFD3D8;
                  --muted: #8B929B;
                  --accent: #34A86F;
                  --accent-soft: rgba(52,168,111,.13);
                  --accent-line: rgba(52,168,111,.36);
                  --crimson: #EF4444;
                  --crimson-soft: rgba(239,68,68,.15);
                  --cobalt: #3B82F6;
                  --amber: #F59E0B;
                  --amber-soft: rgba(245,158,11,.15);
                  --amber-line: rgba(245,158,11,.4);
                  --dot-live: #22C55E;
                  --tab-bar: #34A86F;
                }
                * { box-sizing: border-box; }
                body {
                  margin: 0;
                  padding: 12px 12px 36px;
                  font-family: var(--font-sans);
                  background: var(--bg);
                  color: var(--ink);
                  -webkit-font-smoothing: antialiased;
                }
                .wrap {
                  max-width: 540px;
                  margin: 0 auto;
                  display: flex;
                  flex-direction: column;
                  gap: 10px;
                }
                .topbar {
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  gap: 8px;
                  padding: 2px 2px 0;
                }
                .conn {
                  font-size: 12px;
                  font-weight: 600;
                  color: var(--muted);
                  display: flex;
                  align-items: center;
                  gap: 7px;
                  min-width: 0;
                }
                .connText {
                  white-space: nowrap;
                  overflow: hidden;
                  text-overflow: ellipsis;
                }
                .dot {
                  display: inline-block;
                  width: 7px;
                  height: 7px;
                  border-radius: 50%;
                  background: var(--dot-live);
                  flex-shrink: 0;
                }
                .dot.err { background: var(--crimson); }
                .topActions { display: flex; gap: 6px; flex-shrink: 0; }
                .btnSm {
                  background: var(--card);
                  border: 1px solid var(--line);
                  color: var(--ink-2);
                  border-radius: 6px;
                  padding: 5px 10px;
                  font-family: var(--font-sans);
                  font-size: 11px;
                  font-weight: 600;
                  cursor: pointer;
                }
                .btnSm:active { opacity: 0.72; }

                .board {
                  background: var(--card);
                  border: 1px solid var(--line);
                  border-top: 3px solid var(--accent);
                  border-radius: 10px;
                  overflow: hidden;
                }
                .board.ended { border-top-color: var(--ink-2); }
                .boardHead {
                  padding: 11px 14px 9px;
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  gap: 8px;
                  border-bottom: 1px solid var(--line-soft);
                }
                .matchMeta {
                  min-width: 0;
                  font-size: 12px;
                  font-weight: 600;
                  color: var(--muted);
                  white-space: nowrap;
                  overflow: hidden;
                  text-overflow: ellipsis;
                }
                .matchMeta b { color: var(--ink); font-weight: 700; }
                .tags { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
                .tagLive {
                  display: inline-flex;
                  align-items: center;
                  gap: 5px;
                  font-size: 10px;
                  font-weight: 700;
                  letter-spacing: 0.08em;
                  padding: 3px 7px;
                  border-radius: 4px;
                  background: var(--crimson-soft);
                  color: var(--crimson);
                }
                .tagLive.isLive {
                  background: var(--accent-soft);
                  color: var(--accent);
                }
                .tagTgt {
                  font-size: 10px;
                  font-weight: 700;
                  letter-spacing: 0.05em;
                  padding: 3px 7px;
                  border-radius: 4px;
                  background: var(--card-subtle);
                  border: 1px solid var(--line);
                  color: var(--ink-2);
                  font-variant-numeric: tabular-nums;
                }

                .teamsBlock {
                  padding: 10px 14px 12px;
                  display: flex;
                  flex-direction: column;
                  gap: 7px;
                  border-bottom: 1px solid var(--line-soft);
                }
                .teamRow {
                  display: flex;
                  justify-content: space-between;
                  align-items: baseline;
                  gap: 10px;
                }
                .teamName {
                  display: inline-flex;
                  align-items: center;
                  gap: 7px;
                  font-size: 15px;
                  font-weight: 600;
                  color: var(--muted);
                  min-width: 0;
                  overflow: hidden;
                  text-overflow: ellipsis;
                  white-space: nowrap;
                }
                .teamRow.batting .teamName {
                  color: var(--ink);
                  font-weight: 700;
                }
                .batDot {
                  width: 6px;
                  height: 6px;
                  border-radius: 50%;
                  background: var(--accent);
                  flex-shrink: 0;
                }
                .teamScore {
                  font-size: 15px;
                  font-weight: 600;
                  color: var(--muted);
                  font-variant-numeric: tabular-nums;
                  white-space: nowrap;
                  flex-shrink: 0;
                }
                .teamRow.batting .teamScore { color: var(--ink); font-weight: 700; }
                .teamScore .ovMini {
                  font-size: 12px;
                  font-weight: 500;
                  color: var(--muted);
                  margin-left: 4px;
                }

                .heroRow {
                  padding: 14px 14px 12px;
                  display: flex;
                  justify-content: space-between;
                  align-items: flex-end;
                  gap: 12px;
                }
                .heroLeft { min-width: 0; }
                .heroLabel {
                  font-size: 10px;
                  font-weight: 700;
                  letter-spacing: 0.09em;
                  text-transform: uppercase;
                  color: var(--muted);
                  margin-bottom: 2px;
                }
                .bigScore {
                  font-family: var(--font-display);
                  font-size: 62px;
                  line-height: 0.88;
                  letter-spacing: 0.01em;
                  color: var(--ink);
                  font-variant-numeric: tabular-nums;
                }
                .bigWkts {
                  font-family: var(--font-display);
                  font-size: 38px;
                  color: var(--crimson);
                  margin-left: 2px;
                }
                .bigWkts.zero { color: var(--muted); }
                .heroRight {
                  text-align: right;
                  flex-shrink: 0;
                  padding-left: 12px;
                  border-left: 1px solid var(--line-soft);
                }
                .oversBig {
                  font-family: var(--font-display);
                  font-size: 36px;
                  line-height: 0.92;
                  color: var(--ink);
                  font-variant-numeric: tabular-nums;
                }
                .oversLimit {
                  font-family: var(--font-display);
                  font-size: 24px;
                  color: var(--muted);
                }

                .resultBar {
                  margin: 0 14px 10px;
                  padding: 7px 10px;
                  border-radius: 6px;
                  background: var(--accent-soft);
                  border: 1px solid var(--accent-line);
                  color: var(--accent);
                  font-size: 12px;
                  font-weight: 700;
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  gap: 8px;
                }
                .resultBar.ended {
                  background: var(--card-subtle);
                  border-color: var(--line);
                  color: var(--ink);
                }
                .rrrTag {
                  font-variant-numeric: tabular-nums;
                  font-size: 11px;
                  font-weight: 600;
                  opacity: 0.85;
                  white-space: nowrap;
                }

                .statGrid {
                  display: grid;
                  grid-template-columns: repeat(4, 1fr);
                  border-top: 1px solid var(--line-soft);
                  background: var(--card-subtle);
                }
                .statCell {
                  padding: 8px 6px;
                  text-align: center;
                  border-right: 1px solid var(--line-soft);
                }
                .statCell:last-child { border-right: none; }
                .statLbl {
                  font-size: 9px;
                  font-weight: 700;
                  letter-spacing: 0.08em;
                  color: var(--muted);
                  text-transform: uppercase;
                }
                .statVal {
                  margin-top: 2px;
                  font-family: var(--font-display);
                  font-size: 20px;
                  line-height: 1;
                  color: var(--ink);
                  font-variant-numeric: tabular-nums;
                  letter-spacing: 0.02em;
                }
                .statVal.four { color: var(--accent); }
                .statVal.ext { color: var(--amber); }

                .tabs {
                  display: flex;
                  background: var(--card);
                  border: 1px solid var(--line);
                  border-radius: 10px;
                  overflow: hidden;
                }
                .tab {
                  flex: 1;
                  background: transparent;
                  border: none;
                  border-bottom: 2px solid transparent;
                  color: var(--muted);
                  font-family: var(--font-sans);
                  font-size: 13px;
                  font-weight: 600;
                  padding: 11px 6px;
                  cursor: pointer;
                }
                .tab.active {
                  color: var(--ink);
                  font-weight: 700;
                  border-bottom-color: var(--tab-bar);
                  background: var(--card-subtle);
                }

                .panel {
                  background: var(--card);
                  border: 1px solid var(--line);
                  border-radius: 10px;
                  padding: 12px 14px;
                }
                .panelFlush { padding: 0; overflow: hidden; }
                .secHead {
                  font-size: 10px;
                  font-weight: 700;
                  letter-spacing: 0.09em;
                  text-transform: uppercase;
                  color: var(--muted);
                  padding: 10px 14px 6px;
                  border-bottom: 1px solid var(--line-soft);
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                }
                .subTabs {
                  display: flex;
                  gap: 0;
                  background: var(--card);
                  border: 1px solid var(--line);
                  border-radius: 8px;
                  overflow: hidden;
                  margin-bottom: 10px;
                }
                .subTab {
                  flex: 1;
                  background: transparent;
                  border: none;
                  border-right: 1px solid var(--line-soft);
                  color: var(--muted);
                  font-family: var(--font-sans);
                  font-size: 12px;
                  font-weight: 600;
                  padding: 9px 8px;
                  cursor: pointer;
                  font-variant-numeric: tabular-nums;
                }
                .subTab:last-child { border-right: none; }
                .subTab.active {
                  color: var(--accent);
                  font-weight: 700;
                  background: var(--accent-soft);
                }

                table {
                  width: 100%;
                  border-collapse: collapse;
                  font-size: 13px;
                  font-variant-numeric: tabular-nums;
                }
                th {
                  text-align: right;
                  color: var(--muted);
                  font-size: 10px;
                  font-weight: 700;
                  letter-spacing: 0.06em;
                  padding: 7px 6px;
                  border-bottom: 1px solid var(--line-soft);
                  background: var(--card-subtle);
                }
                th:first-child, td:first-child { text-align: left; padding-left: 14px; }
                th:last-child, td:last-child { padding-right: 14px; }
                td {
                  text-align: right;
                  padding: 9px 6px;
                  border-bottom: 1px solid var(--line-soft);
                  font-weight: 500;
                  color: var(--ink-2);
                }
                tr:last-child td { border-bottom: none; }
                td.numStrong { font-weight: 700; color: var(--ink); }
                td.curName { color: var(--ink); font-weight: 700; box-shadow: inset 3px 0 0 var(--accent); }
                td.curBowl { color: var(--ink); font-weight: 700; box-shadow: inset 3px 0 0 var(--amber); }
                .star { color: var(--accent); font-weight: 800; margin-left: 2px; }
                .outTag {
                  font-size: 10px;
                  color: var(--crimson);
                  font-weight: 600;
                  margin-left: 5px;
                  text-transform: uppercase;
                }
                .tblFoot {
                  padding: 8px 14px;
                  border-top: 1px solid var(--line-soft);
                  background: var(--card-subtle);
                  font-size: 12px;
                  color: var(--muted);
                  font-variant-numeric: tabular-nums;
                }
                .dividerRow { border-top: 1px solid var(--line); }

                .overHead {
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  gap: 8px;
                }
                .overTitle { font-size: 13px; font-weight: 700; color: var(--ink); letter-spacing: 0.02em; }
                .overBowler { font-size: 12px; color: var(--muted); font-weight: 500; margin-left: 6px; }
                .overRunsTag {
                  font-size: 12px;
                  font-weight: 700;
                  color: var(--ink-2);
                  font-variant-numeric: tabular-nums;
                }
                .pills {
                  display: flex;
                  flex-wrap: wrap;
                  gap: 6px;
                  margin-top: 9px;
                }
                .pill {
                  min-width: 28px;
                  height: 28px;
                  padding: 0 7px;
                  border-radius: 6px;
                  display: inline-flex;
                  align-items: center;
                  justify-content: center;
                  font-size: 12px;
                  font-weight: 700;
                  font-variant-numeric: tabular-nums;
                  background: var(--card-subtle);
                  border: 1px solid var(--line);
                  color: var(--ink);
                }
                .pDot { color: var(--muted); }
                .p4 { background: var(--accent); border-color: var(--accent); color: #fff; }
                .p6 { background: var(--cobalt); border-color: var(--cobalt); color: #fff; }
                .pW { background: var(--crimson); border-color: var(--crimson); color: #fff; }
                .pE { background: var(--amber-soft); border-color: var(--amber-line); color: var(--amber); }

                .prevOver {
                  margin-top: 10px;
                  padding-top: 9px;
                  border-top: 1px solid var(--line-soft);
                  font-size: 12px;
                  color: var(--muted);
                }
                .prevOver b { color: var(--ink-2); font-weight: 600; }

                .overLedgerRow {
                  padding: 10px 14px;
                  border-bottom: 1px solid var(--line-soft);
                }
                .overLedgerRow:last-child { border-bottom: none; }
                .overLedgerRow .pills { margin-top: 7px; }
                .wktNote { color: var(--crimson); font-weight: 700; }

                .footBar {
                  display: flex;
                  justify-content: space-between;
                  align-items: center;
                  font-size: 11px;
                  color: var(--muted);
                  padding: 2px 4px;
                }
                .footBar b { color: var(--ink-2); font-weight: 600; }
                .empty {
                  text-align: center;
                  color: var(--muted);
                  font-size: 12px;
                  padding: 16px 12px;
                }
                .muted { color: var(--muted); font-size: 12px; }
              </style>
            </head>
            <body>
              <div class="wrap">
                <div class="topbar">
                  <div class="conn">
                    <span class="dot" id="connDot"></span>
                    <span class="connText" id="connText">Connecting · Room $roomEsc</span>
                  </div>
                  <div class="topActions">
                    <button class="btnSm" id="themeBtn" onclick="toggleTheme()">Dark</button>
                    <button class="btnSm" onclick="refresh()">Refresh</button>
                  </div>
                </div>

                <div class="board" id="boardCard">
                  <div class="boardHead">
                    <div class="matchMeta"><b id="title">$titleEsc</b> · <span id="innLabel">1st Inn</span></div>
                    <div class="tags">
                      <span class="tagTgt" id="tgtBadge" style="display:none;"></span>
                      <span class="tagLive isLive" id="statusWrap"><span class="dot" id="liveDot"></span><span id="statusBadge">LIVE</span></span>
                    </div>
                  </div>

                  <div class="teamsBlock">
                    <div class="teamRow" id="rowLeft">
                      <span class="teamName" id="nameLeft"><span class="batDot" id="dotLeft" style="display:none;"></span><span id="txtLeft">—</span></span>
                      <span class="teamScore" id="scoreLeft">—</span>
                    </div>
                    <div class="teamRow" id="rowRight">
                      <span class="teamName" id="nameRight"><span class="batDot" id="dotRight" style="display:none;"></span><span id="txtRight">—</span></span>
                      <span class="teamScore" id="scoreRight">—</span>
                    </div>
                  </div>

                  <div class="heroRow">
                    <div class="heroLeft">
                      <div class="heroLabel" id="heroTeamMeta">SCORE</div>
                      <div>
                        <span class="bigScore" id="runs">0</span><span class="bigWkts zero" id="wkts">/0</span>
                      </div>
                    </div>
                    <div class="heroRight">
                      <div class="heroLabel">OVERS</div>
                      <div>
                        <span class="oversBig" id="overs">0.0</span><span class="oversLimit" id="oversLimit"></span>
                      </div>
                    </div>
                  </div>

                  <div class="resultBar" id="resultStrip" style="display:none;">
                    <span id="resultText"></span>
                    <span class="rrrTag" id="rrrText"></span>
                  </div>

                  <div class="statGrid">
                    <div class="statCell"><div class="statLbl">CRR</div><div class="statVal" id="crr">0.00</div></div>
                    <div class="statCell"><div class="statLbl">4s</div><div class="statVal four" id="fours">0</div></div>
                    <div class="statCell"><div class="statLbl">6s</div><div class="statVal" id="sixes">0</div></div>
                    <div class="statCell"><div class="statLbl">Extras</div><div class="statVal ext" id="extras">0</div></div>
                  </div>
                </div>

                <div class="tabs">
                  <button class="tab active" id="tabLive" onclick="setTab('live')">Live</button>
                  <button class="tab" id="tabScore" onclick="setTab('score')">Scorecard</button>
                  <button class="tab" id="tabOvers" onclick="setTab('overs')">Overs</button>
                </div>

                <div id="liveView" style="display:flex;flex-direction:column;gap:10px;">
                  <div class="panel panelFlush" id="activePlayersPanel" style="display:none;">
                    <div id="creaseTable"></div>
                    <div id="curBowlerTable" class="dividerRow"></div>
                  </div>

                  <div class="panel">
                    <div class="overHead">
                      <div style="min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">
                        <span class="overTitle" id="curOverTitle">OVER 1</span>
                        <span class="overBowler" id="curOverBowler"></span>
                      </div>
                      <span class="overRunsTag" id="curOverRuns"></span>
                    </div>
                    <div class="pills" id="overPills"></div>
                    <div class="prevOver" id="prevOverLine" style="display:none;"></div>
                  </div>
                </div>

                <div id="scoreView" style="display:none;">
                  <div class="subTabs" id="innSwitcherScore" style="display:none;"></div>
                  <div class="panel panelFlush" id="battingTableCard"></div>
                  <div class="panel panelFlush" id="bowlingTableCard" style="margin-top:10px;"></div>
                </div>

                <div id="oversView" style="display:none;">
                  <div class="subTabs" id="innSwitcherOvers" style="display:none;"></div>
                  <div class="panel panelFlush" id="allOversCard"></div>
                </div>

                <div class="footBar">
                  <span>Host: <b id="hostName">—</b></span>
                  <span id="updatedBy"></span>
                </div>
              </div>

              <script>
                let activeTab = 'live';
                let selectedInnings = 2;
                let lastData = null;
                let viewerId = '';
                try {
                  viewerId = sessionStorage.getItem('ps_vid') || ('v' + Math.random().toString(36).slice(2, 10));
                  sessionStorage.setItem('ps_vid', viewerId);
                } catch(e) { viewerId = 'web1'; }

                function applyTheme(t) {
                  document.documentElement.setAttribute('data-theme', t);
                  document.getElementById('themeBtn').textContent = t === 'dark' ? 'Light' : 'Dark';
                }
                function toggleTheme() {
                  const cur = document.documentElement.getAttribute('data-theme') === 'dark' ? 'dark' : 'light';
                  const next = cur === 'dark' ? 'light' : 'dark';
                  applyTheme(next);
                  try { localStorage.setItem('ps_theme', next); } catch(e) {}
                }
                try {
                  const saved = localStorage.getItem('ps_theme');
                  if (saved === 'dark' || saved === 'light') applyTheme(saved);
                } catch(e) {}

                function el(tag, cls, text) {
                  const node = document.createElement(tag);
                  if (cls) node.className = cls;
                  if (text !== undefined && text !== null) node.textContent = String(text);
                  return node;
                }

                function setTab(t) {
                  activeTab = t;
                  document.getElementById('tabLive').className = 'tab' + (t==='live'?' active':'');
                  document.getElementById('tabScore').className = 'tab' + (t==='score'?' active':'');
                  document.getElementById('tabOvers').className = 'tab' + (t==='overs'?' active':'');
                  document.getElementById('liveView').style.display = t==='live'?'flex':'none';
                  document.getElementById('scoreView').style.display = t==='score'?'block':'none';
                  document.getElementById('oversView').style.display = t==='overs'?'block':'none';
                  if (lastData) renderDetails(lastData);
                }

                function renderCrease(live) {
                  const show = live.trackPlayers || (live.batters && live.batters.length > 0) || (live.bowlers && live.bowlers.length > 0);
                  const panel = document.getElementById('activePlayersPanel');
                  if (!show) { panel.style.display = 'none'; return; }
                  panel.style.display = 'block';

                  const cBox = document.getElementById('creaseTable');
                  cBox.innerHTML = '';
                  const bt = el('table');
                  const bh = el('tr');
                  ['BATTER','R','B','4s','6s','SR'].forEach(h => bh.appendChild(el('th', '', h)));
                  bt.appendChild(bh);

                  const activeBatters = [];
                  if (live.striker) activeBatters.push(live.striker);
                  if (live.nonStriker) activeBatters.push(live.nonStriker);

                  if (activeBatters.length === 0) {
                    const tr = el('tr');
                    const td = el('td', 'muted', 'Batters not selected yet');
                    td.colSpan = 6;
                    td.style.textAlign = 'left';
                    tr.appendChild(td);
                    bt.appendChild(tr);
                  } else {
                    activeBatters.forEach(b => {
                      const tr = el('tr');
                      const nameTd = el('td', b.isStriker ? 'curName' : '');
                      nameTd.appendChild(el('span', '', b.name));
                      if (b.isStriker) nameTd.appendChild(el('span', 'star', '*'));
                      tr.appendChild(nameTd);
                      tr.appendChild(el('td', 'numStrong', b.runs));
                      tr.appendChild(el('td', '', b.balls));
                      tr.appendChild(el('td', '', b.fours));
                      tr.appendChild(el('td', '', b.sixes));
                      tr.appendChild(el('td', '', b.sr));
                      bt.appendChild(tr);
                    });
                  }
                  cBox.appendChild(bt);

                  const bwBox = document.getElementById('curBowlerTable');
                  bwBox.innerHTML = '';
                  const bwt = el('table');
                  const bwh = el('tr');
                  ['BOWLER','O','R','W','ECO'].forEach(h => bwh.appendChild(el('th', '', h)));
                  bwt.appendChild(bwh);
                  const bw = live.bowler;
                  const btr = el('tr');
                  if (!bw) {
                    const td = el('td', 'muted', 'Bowler not selected yet');
                    td.colSpan = 5;
                    td.style.textAlign = 'left';
                    btr.appendChild(td);
                  } else {
                    btr.appendChild(el('td', 'curBowl', bw.name));
                    btr.appendChild(el('td', '', bw.overs));
                    btr.appendChild(el('td', '', bw.runs));
                    btr.appendChild(el('td', 'numStrong', bw.wickets));
                    btr.appendChild(el('td', '', bw.eco));
                  }
                  bwt.appendChild(btr);
                  bwBox.appendChild(bwt);
                }

                function renderInningsSwitcher(containerId, first, live) {
                  const box = document.getElementById(containerId);
                  box.innerHTML = '';
                  if (!first) { box.style.display = 'none'; return; }
                  box.style.display = 'flex';
                  const b1 = el('button', 'subTab' + (selectedInnings===1?' active':''), first.teamName + ' ' + first.runs + '/' + first.wickets + ' (' + first.overs + ')');
                  b1.onclick = () => { selectedInnings = 1; renderDetails(lastData); };
                  const b2 = el('button', 'subTab' + (selectedInnings===2?' active':''), live.battingTeamName + ' ' + live.runs + '/' + live.wickets + ' (' + live.overs + ')');
                  b2.onclick = () => { selectedInnings = 2; renderDetails(lastData); };
                  box.appendChild(b1); box.appendChild(b2);
                }

                function renderScorecard(inn, teamLabel, bowlLabel) {
                  const batCard = document.getElementById('battingTableCard');
                  batCard.innerHTML = '';
                  const bHead = el('div', 'secHead');
                  bHead.appendChild(el('span', '', teamLabel + ' Batting'));
                  bHead.appendChild(el('span', '', inn.runs + '/' + inn.wickets + ' (' + inn.overs + ')'));
                  batCard.appendChild(bHead);

                  const batters = inn.batters || [];
                  if (batters.length === 0) {
                    batCard.appendChild(el('div', 'empty', 'No batter stats recorded for this innings.'));
                  } else {
                    const tbl = el('table');
                    const hr = el('tr');
                    ['BATTER','R','B','4s','6s','SR'].forEach(h => hr.appendChild(el('th', '', h)));
                    tbl.appendChild(hr);
                    batters.forEach(b => {
                      const tr = el('tr');
                      const nameTd = el('td', b.isStriker ? 'curName' : '');
                      nameTd.appendChild(el('span', '', b.name));
                      if (b.isStriker) nameTd.appendChild(el('span', 'star', '*'));
                      if (b.isOut) nameTd.appendChild(el('span', 'outTag', 'out'));
                      tr.appendChild(nameTd);
                      tr.appendChild(el('td', 'numStrong', b.runs));
                      tr.appendChild(el('td', '', b.balls));
                      tr.appendChild(el('td', '', b.fours));
                      tr.appendChild(el('td', '', b.sixes));
                      tr.appendChild(el('td', '', b.sr));
                      tbl.appendChild(tr);
                    });
                    batCard.appendChild(tbl);
                  }
                  batCard.appendChild(el('div', 'tblFoot',
                    'Extras ' + (inn.extrasTotal||0) + ' (Wd ' + (inn.wides||0) + ', Nb ' + (inn.noBalls||0) + ')  ·  Fours ' + (inn.fours||0) + '  ·  Sixes ' + (inn.sixes||0)
                  ));

                  const bowlCard = document.getElementById('bowlingTableCard');
                  bowlCard.innerHTML = '';
                  const bwHead = el('div', 'secHead');
                  bwHead.appendChild(el('span', '', bowlLabel + ' Bowling'));
                  bowlCard.appendChild(bwHead);

                  const bowlers = inn.bowlers || [];
                  if (bowlers.length === 0) {
                    bowlCard.appendChild(el('div', 'empty', 'No bowler figures recorded for this innings.'));
                  } else {
                    const tbl = el('table');
                    const hr = el('tr');
                    ['BOWLER','O','R','W','WD/NB','ECO'].forEach(h => hr.appendChild(el('th', '', h)));
                    tbl.appendChild(hr);
                    bowlers.forEach(bw => {
                      const tr = el('tr');
                      tr.appendChild(el('td', bw.isCurrent ? 'curBowl' : '', bw.name));
                      tr.appendChild(el('td', '', bw.overs));
                      tr.appendChild(el('td', '', bw.runs));
                      tr.appendChild(el('td', 'numStrong', bw.wickets));
                      tr.appendChild(el('td', '', bw.wides + '/' + bw.noBalls));
                      tr.appendChild(el('td', '', bw.eco));
                      tbl.appendChild(tr);
                    });
                    bowlCard.appendChild(tbl);
                  }
                }

                function renderOvers(oversList) {
                  const box = document.getElementById('allOversCard');
                  box.innerHTML = '';
                  const head = el('div', 'secHead');
                  head.appendChild(el('span', '', 'Over by Over'));
                  head.appendChild(el('span', '', (oversList ? oversList.length : 0) + ' overs'));
                  box.appendChild(head);

                  if (!oversList || oversList.length === 0) {
                    box.appendChild(el('div', 'empty', 'No deliveries bowled in this innings yet.'));
                    return;
                  }
                  oversList.slice().reverse().forEach(ov => {
                    const row = el('div', 'overLedgerRow');
                    const top = el('div', 'overHead');
                    const left = el('div');
                    left.appendChild(el('span', 'overTitle', 'Ov ' + ov.overNumber));
                    if (ov.bowlerName) left.appendChild(el('span', 'overBowler', ov.bowlerName));
                    top.appendChild(left);
                    const sum = el('span', 'overRunsTag');
                    sum.appendChild(el('span', '', ov.runs + ' run' + (ov.runs === 1 ? '' : 's')));
                    if (ov.wickets > 0) {
                      sum.appendChild(el('span', 'wktNote', ' · ' + ov.wickets + 'w'));
                    }
                    top.appendChild(sum);
                    row.appendChild(top);
                    const pills = el('div', 'pills');
                    (ov.balls || []).forEach(b => pills.appendChild(el('div', 'pill ' + b.cls, b.label)));
                    row.appendChild(pills);
                    box.appendChild(row);
                  });
                }

                function renderDetails(data) {
                  const live = data.liveScorecard;
                  const first = data.firstInningsDetail;
                  if (!first) selectedInnings = 2;
                  else if (selectedInnings !== 1 && selectedInnings !== 2) selectedInnings = 2;

                  renderInningsSwitcher('innSwitcherScore', first, live);
                  renderInningsSwitcher('innSwitcherOvers', first, live);

                  if (selectedInnings === 1 && first) {
                    renderScorecard(first, first.teamName, first.bowlingTeamName);
                    renderOvers(first.oversList || []);
                  } else {
                    renderScorecard(live, live.battingTeamName, live.bowlingTeamName);
                    renderOvers(live.oversList || []);
                  }
                }

                function setTeamRow(prefix, name, scoreText, oversText, isBatting) {
                  const row = document.getElementById('row' + prefix);
                  const dot = document.getElementById('dot' + prefix);
                  const txt = document.getElementById('txt' + prefix);
                  const sc = document.getElementById('score' + prefix);
                  row.className = isBatting ? 'teamRow batting' : 'teamRow';
                  dot.style.display = isBatting ? 'inline-block' : 'none';
                  txt.textContent = name;
                  sc.innerHTML = '';
                  sc.appendChild(el('span', '', scoreText));
                  if (oversText) sc.appendChild(el('span', 'ovMini', '(' + oversText + ')'));
                }

                async function refresh() {
                  try {
                    const res = await fetch('/state?clientId=web&name=Browser&vid=' + encodeURIComponent(viewerId), {cache:'no-store'});
                    if (!res.ok) throw new Error('HTTP ' + res.status);
                    const data = await res.json();
                    lastData = data;
                    const live = data.liveScorecard;
                    const first = data.firstInningsSummary;

                    document.getElementById('connDot').className = 'dot';
                    const viewers = (data.browserViewers || 0) + Math.max(0, (data.appMembersCount || 1) - 1);
                    document.getElementById('connText').textContent = 'Room ' + data.roomCode + (viewers > 0 ? (' · ' + viewers + ' watching') : '');

                    const board = document.getElementById('boardCard');
                    board.className = live.isLive ? 'board' : 'board ended';

                    document.getElementById('title').textContent = live.matchTitle;
                    document.getElementById('innLabel').textContent = live.inningsNumber === 2 ? '2nd Inn' : '1st Inn';

                    const sw = document.getElementById('statusWrap');
                    sw.className = live.isLive ? 'tagLive isLive' : 'tagLive';
                    document.getElementById('liveDot').className = live.isLive ? 'dot' : 'dot err';
                    document.getElementById('statusBadge').textContent = live.statusLabel;

                    const tgtBadge = document.getElementById('tgtBadge');
                    if (live.targetRuns) { tgtBadge.style.display = 'inline-block'; tgtBadge.textContent = 'TGT ' + live.targetRuns; }
                    else tgtBadge.style.display = 'none';

                    const ovStr = typeof live.overs === 'string' ? live.overs : '0.0';
                    const ovFull = ovStr + (live.oversLimit ? ('/' + live.oversLimit) : '');
                    if (first) {
                      setTeamRow('Left', first.teamName, first.runs + '/' + first.wickets, first.overs, false);
                      setTeamRow('Right', live.battingTeamName, live.runs + '/' + live.wickets, ovFull, true);
                    } else {
                      setTeamRow('Left', live.battingTeamName, live.runs + '/' + live.wickets, ovFull, true);
                      setTeamRow('Right', live.bowlingTeamName, 'Yet to bat', '', false);
                    }

                    document.getElementById('heroTeamMeta').textContent =
                      live.battingTeamName + (live.trackPlayers ? (' · MAX ' + live.maxWickets + 'W') : '');
                    document.getElementById('runs').textContent = live.runs;
                    const wkEl = document.getElementById('wkts');
                    wkEl.textContent = '/' + live.wickets;
                    wkEl.className = live.wickets > 0 ? 'bigWkts' : 'bigWkts zero';
                    document.getElementById('overs').textContent = ovStr;
                    document.getElementById('oversLimit').textContent = live.oversLimit ? ('/' + live.oversLimit) : '';

                    document.getElementById('crr').textContent = live.crr;
                    document.getElementById('fours').textContent = live.fours;
                    document.getElementById('sixes').textContent = live.sixes;
                    document.getElementById('extras').textContent = (live.wides + live.noBalls > 0)
                      ? (live.extrasTotal)
                      : '0';

                    const rs = document.getElementById('resultStrip');
                    if (live.resultSummary) {
                      rs.style.display = 'flex';
                      rs.className = live.isLive ? 'resultBar' : 'resultBar ended';
                      document.getElementById('resultText').textContent = live.resultSummary;
                      document.getElementById('rrrText').textContent = (live.isLive && live.rrr) ? ('RRR ' + live.rrr) : '';
                    } else {
                      rs.style.display = 'none';
                    }

                    renderCrease(live);

                    const co = live.currentOver || {overNumber:1, runs:0, bowlerName:'', balls:[]};
                    document.getElementById('curOverTitle').textContent = 'OVER ' + co.overNumber;
                    document.getElementById('curOverBowler').textContent = co.bowlerName ? ('· ' + co.bowlerName) : '';
                    document.getElementById('curOverRuns').textContent = (co.balls && co.balls.length > 0) ? (co.runs + ' run' + (co.runs === 1 ? '' : 's')) : '';
                    const pillBox = document.getElementById('overPills');
                    pillBox.innerHTML = '';
                    if (!co.balls || co.balls.length === 0) {
                      pillBox.appendChild(el('span', 'muted', 'Waiting for first ball of Over ' + co.overNumber));
                    } else {
                      co.balls.forEach(b => pillBox.appendChild(el('div', 'pill ' + b.cls, b.label)));
                    }

                    const po = live.previousOver;
                    const poLine = document.getElementById('prevOverLine');
                    if (po) {
                      poLine.style.display = 'block';
                      poLine.innerHTML = '';
                      poLine.appendChild(el('span', '', 'Last over: '));
                      poLine.appendChild(el('b', '', 'Over ' + po.overNumber + (po.bowlerName ? (' (' + po.bowlerName + ')') : '')));
                      poLine.appendChild(el('span', '', ' · ' + po.runs + ' run' + (po.runs === 1 ? '' : 's') + (po.wickets > 0 ? (' · ' + po.wickets + 'w') : '')));
                      if (po.balls && po.balls.length > 0) {
                        const mp = el('div', 'pills');
                        mp.style.marginTop = '6px';
                        po.balls.forEach(b => mp.appendChild(el('div', 'pill ' + b.cls, b.label)));
                        poLine.appendChild(mp);
                      }
                    } else {
                      poLine.style.display = 'none';
                    }

                    document.getElementById('hostName').textContent = data.hostName;
                    document.getElementById('updatedBy').textContent = data.lastUpdatedByName ? ('Updated by ' + data.lastUpdatedByName) : '';

                    renderDetails(data);
                  } catch (e) {
                    document.getElementById('connDot').className = 'dot err';
                    document.getElementById('connText').textContent = 'Reconnecting · check same Wi-Fi/hotspot';
                  }
                }
                refresh();
                setInterval(refresh, 1000);
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    private fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }
}
