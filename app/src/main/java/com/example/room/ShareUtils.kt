package com.example.room

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.example.model.ActiveRoomSession
import com.example.model.LiveMatchState
import com.example.model.RoomTransport

object ShareUtils {

    fun buildLiveScoreSummary(
        state: LiveMatchState,
        roomSession: ActiveRoomSession? = null
    ): String {
        val sb = StringBuilder()
        val first = state.firstInnings
        if (first != null) {
            sb.appendLine("${state.matchTitle} — ${first.teamName} vs ${state.battingTeamName}")
            sb.appendLine("${first.teamName}: ${first.totalRuns}/${first.wickets} (${first.oversFormatted} ov)")
            sb.appendLine("vs ${state.battingTeamName}: ${state.totalRuns}/${state.wickets} (${state.oversFormatted}${state.totalOversLimit?.let { "/$it" } ?: ""} ov)*  CRR ${state.currentRunRate}")
            sb.appendLine(state.buildResultSummary())
        } else {
            sb.appendLine("${state.matchTitle} — ${state.battingTeamName} vs ${state.bowlingTeamName}")
            sb.appendLine("Score: ${state.totalRuns}/${state.wickets} (${state.oversFormatted}${state.totalOversLimit?.let { "/$it" } ?: ""} ov)  CRR ${state.currentRunRate}")
            state.targetRuns?.let { target ->
                val needed = (target - state.totalRuns).coerceAtLeast(0)
                if (needed == 0) {
                    sb.appendLine("Target $target chased!")
                } else {
                    val left = state.ballsRemaining?.let { " off $it balls" } ?: ""
                    val rrr = state.requiredRunRate?.let { " (RRR $it)" } ?: ""
                    sb.appendLine("Target $target · Need $needed$left$rrr")
                }
            }
        }

        if (state.trackPlayers) {
            val batters = buildList {
                state.strikerStat?.let { add("${it.name}* ${it.runs}(${it.balls}) SR ${it.strikeRate}") }
                state.nonStrikerStat?.let { add("${it.name} ${it.runs}(${it.balls}) SR ${it.strikeRate}") }
            }
            if (batters.isNotEmpty()) {
                sb.appendLine("Bat: ${batters.joinToString(" | ")}")
            }
            state.bowlerStat?.let {
                sb.appendLine("Bowl: ${it.name} ${it.oversFormatted}-${it.runsConceded}-${it.wickets} (ECO ${it.economy})")
            }
        }

        val currentOverBalls = state.currentOver.deliveries.joinToString(" ") { it.event.shortLabel }
        if (currentOverBalls.isNotBlank()) {
            sb.appendLine("This over (${state.currentOver.overNumber}): $currentOverBalls")
        }
        sb.appendLine("4s: ${state.fours}  6s: ${state.sixes}  Extras: ${state.extraRunsTotal} (${state.wides}w ${state.noBalls}n)")

        if (roomSession != null && roomSession.isConnected) {
            when (roomSession.transport) {
                RoomTransport.CLOUD -> {
                    sb.appendLine("Live Room Code: ${roomSession.roomCode} (PitchScore Cloud)")
                }
                RoomTransport.LOCAL_WIFI -> {
                    sb.appendLine("Live Wi-Fi Room: ${roomSession.roomCode} · ${roomSession.localServerUrl}")
                }
                RoomTransport.NONE -> Unit
            }
        }
        return sb.toString().trim()
    }

    fun shareText(context: Context, text: String, chooserTitle: String = "Share Score") {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
    }
}
