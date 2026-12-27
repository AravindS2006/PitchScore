package com.example.room

import android.util.Log
import com.example.model.RoomMemberInfo
import com.example.model.RoomSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

private const val CLIENT_TAG = "PitchScoreWifiClient"

data class LocalClientState(
    val roomCode: String,
    val hostName: String,
    val openScoring: Boolean,
    val yourCanScore: Boolean,
    val version: Long,
    val lastUpdatedByName: String,
    val members: List<RoomMemberInfo>,
    val snapshot: RoomSnapshot
)

class LocalWifiRoomClient(
    private val hostAddress: String,
    private val port: Int,
    private val clientName: String,
    private val clientId: String = UUID.randomUUID().toString().take(12)
) {
    val baseUrl: String = "http://$hostAddress:$port"
    private var pollJob: Job? = null

    suspend fun fetchState(): Result<LocalClientState> = withContext(Dispatchers.IO) {
        try {
            val encodedName = URLEncoder.encode(clientName.ifBlank { "Player" }, "UTF-8")
            val url = URL("$baseUrl/state?clientId=$clientId&name=$encodedName")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 3500
                readTimeout = 3500
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Could not reach host ($code)."))
            }
            Result.success(parseState(JSONObject(body)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CLIENT_TAG, "fetchState failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun pushUpdate(snapshot: RoomSnapshot): Result<LocalClientState> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("clientId", clientId)
                put("clientName", clientName.ifBlank { "Co-Scorer" })
                put("snapshot", snapshot.toJsonObject())
            }.toString().toByteArray(Charsets.UTF_8)

            val url = URL("$baseUrl/update")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 3500
                readTimeout = 3500
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
                setFixedLengthStreamingMode(payload.size)
            }
            conn.outputStream.use { it.write(payload) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code == 403) {
                return@withContext Result.failure(IllegalStateException("Viewer mode: ask host for scoring control."))
            }
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("Update failed ($code)."))
            }
            Result.success(parseState(JSONObject(body)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(CLIENT_TAG, "pushUpdate failed: ${e.message}")
            Result.failure(e)
        }
    }

    fun startPolling(
        scope: CoroutineScope,
        onState: (LocalClientState) -> Unit,
        onError: (String) -> Unit
    ) {
        stopPolling()
        pollJob = scope.launch(Dispatchers.IO) {
            var consecutiveErrors = 0
            while (isActive) {
                val res = fetchState()
                res.onSuccess { state ->
                    consecutiveErrors = 0
                    onState(state)
                }.onFailure { err ->
                    consecutiveErrors++
                    if (consecutiveErrors == 4) {
                        onError("Connection unstable — check same Wi-Fi/hotspot")
                    }
                }
                delay(700L)
            }
        }
    }

    fun stopPolling() {
        pollJob?.cancel()
        pollJob = null
    }

    suspend fun leave() = withContext(Dispatchers.IO) {
        stopPolling()
        try {
            val payload = JSONObject().put("clientId", clientId).toString().toByteArray(Charsets.UTF_8)
            val conn = (URL("$baseUrl/leave").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 1500
                readTimeout = 1500
                setRequestProperty("Content-Type", "application/json; charset=utf-8")
            }
            conn.outputStream.use { it.write(payload) }
            conn.responseCode
            conn.disconnect()
        } catch (_: Exception) {
        }
    }

    private fun parseState(obj: JSONObject): LocalClientState {
        val mList = mutableListOf<RoomMemberInfo>()
        val mArr = obj.optJSONArray("members")
        if (mArr != null) {
            for (i in 0 until mArr.length()) {
                val m = mArr.optJSONObject(i) ?: continue
                mList.add(
                    RoomMemberInfo(
                        id = m.optString("id"),
                        displayName = m.optString("displayName", "Player"),
                        canScore = m.optBoolean("canScore", false),
                        isHost = m.optBoolean("isHost", false)
                    )
                )
            }
        }
        val snapObj = obj.optJSONObject("snapshot") ?: JSONObject()
        return LocalClientState(
            roomCode = obj.optString("roomCode", "WIFI"),
            hostName = obj.optString("hostName", "Host"),
            openScoring = obj.optBoolean("openScoring", false),
            yourCanScore = obj.optBoolean("yourCanScore", false),
            version = obj.optLong("version", 1L),
            lastUpdatedByName = obj.optString("lastUpdatedByName", ""),
            members = mList,
            snapshot = RoomSnapshot.fromJsonObject(snapObj)
        )
    }

    companion object {
        fun parseAddress(input: String): Pair<String, Int>? {
            val cleaned = input.trim()
                .removePrefix("http://")
                .removePrefix("https://")
                .substringBefore("/")
                .trim()
            if (cleaned.isBlank()) return null
            val host = cleaned.substringBefore(":").trim()
            val portStr = cleaned.substringAfter(":", PITCHSCORE_DEFAULT_PORT.toString()).trim()
            val port = portStr.toIntOrNull()?.takeIf { it in 1024..65535 } ?: PITCHSCORE_DEFAULT_PORT
            if (host.isBlank()) return null
            return host to port
        }
    }
}
