package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.SportsBaseball
import androidx.compose.material.icons.filled.SportsCricket
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DeliveryEvent
import com.example.model.DeliveryRecord
import com.example.model.LiveMatchState
import com.example.model.MatchStatus
import com.example.model.OverSummary
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@Composable
fun HeroScoreboardCard(
    state: LiveMatchState,
    eventPulseKey: Int,
    compactMode: Boolean = false,
    onTapScorecard: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    val pulseAlpha = remember { Animatable(0f) }

    val pulseColor = when (state.lastEvent) {
        DeliveryEvent.FOUR -> c.fourStart
        DeliveryEvent.SIX -> c.sixStart
        DeliveryEvent.WICKET -> c.wicketStart
        else -> Color.Transparent
    }

    LaunchedEffect(eventPulseKey) {
        if (eventPulseKey > 0 && pulseColor != Color.Transparent) {
            pulseAlpha.snapTo(0.45f)
            pulseAlpha.animateTo(0f, animationSpec = tween(durationMillis = 480))
        }
    }

    val statusLabel = when (state.matchStatus) {
        MatchStatus.LIVE -> if (state.isSecondInnings) "LIVE · 2ND INN" else stringResource(R.string.label_status_live)
        MatchStatus.TARGET_REACHED -> if (state.isSecondInnings) "MATCH WON" else stringResource(R.string.label_status_chased)
        MatchStatus.TIED -> "MATCH TIED"
        else -> if (state.isSecondInnings) "MATCH OVER" else stringResource(R.string.label_status_complete)
    }

    val statusDotColor = when (state.matchStatus) {
        MatchStatus.LIVE -> c.heroAccent
        MatchStatus.TARGET_REACHED -> c.fourStart
        MatchStatus.ALL_OUT -> c.heroWicketInk
        else -> c.heroInkMuted
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onTapScorecard != null) {
                    Modifier.clickable(onClickLabel = "Open live scorecard", onClick = onTapScorecard)
                } else {
                    Modifier
                }
            )
            .testTag("hero_scoreboard_card"),
        shape = RoundedCornerShape(16.dp),
        color = c.heroGradientStart,
        shadowElevation = if (c.isDark) 0.dp else 4.dp,
        border = BorderStroke(1.dp, if (c.isDark) c.divider else c.heroGradientEnd)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(c.heroGradientStart, c.heroGradientMid, c.heroGradientEnd)
                    )
                )
        ) {
            // Subtle stadium geometric arc & floodlight glow
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(c.heroAccent.copy(alpha = 0.2f), Color.Transparent),
                        center = Offset(w * 0.9f, h * 0.1f),
                        radius = w * 0.6f
                    ),
                    radius = w * 0.6f,
                    center = Offset(w * 0.9f, h * 0.1f)
                )
                drawCircle(
                    color = PureWhite.copy(alpha = 0.06f),
                    radius = h * 0.95f,
                    center = Offset(w * 0.95f, h * 0.55f),
                    style = Stroke(width = 2.dp.toPx())
                )
                drawCircle(
                    color = PureWhite.copy(alpha = 0.04f),
                    radius = h * 0.62f,
                    center = Offset(w * 0.95f, h * 0.55f),
                    style = Stroke(width = 1.5.dp.toPx())
                )
                if (pulseAlpha.value > 0.01f && pulseColor != Color.Transparent) {
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(pulseColor.copy(alpha = pulseAlpha.value), Color.Transparent),
                            center = Offset(w * 0.35f, h * 0.5f),
                            radius = w * 0.85f
                        )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (compactMode) 6.dp else 9.dp),
                verticalArrangement = Arrangement.spacedBy(if (compactMode) 3.dp else 5.dp)
            ) {
                // Top broadcast row: LIVE badge + Batting team + Target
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
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = c.heroChipBg
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusDotColor)
                                )
                                Text(
                                    text = statusLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 1.sp,
                                        fontWeight = FontWeight.ExtraBold
                                    ),
                                    color = c.heroInk
                                )
                            }
                        }

                        if (state.trackPlayers) {
                            Text(
                                text = "${state.battingTeamName.uppercase()} · MAX ${state.maxWickets}W",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    letterSpacing = 0.7.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = c.heroInk.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    state.targetRuns?.let { target ->
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = c.heroAccent.copy(alpha = 0.22f),
                            border = BorderStroke(1.dp, c.heroAccent.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = stringResource(R.string.label_target_short, target),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = c.heroAccent,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                            )
                        }
                    }
                }

                // Live VS Match Strip (shows both teams side by side in the same match!)
                val firstInnings = state.firstInnings
                if (firstInnings != null || state.deliveries.isNotEmpty() || state.trackPlayers) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(PureWhite.copy(alpha = 0.11f))
                            .border(1.dp, PureWhite.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 3.dp)
                            .testTag("live_vs_strip"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val batMarker = if (state.matchStatus == MatchStatus.LIVE) "*" else ""
                        val leftText = if (firstInnings != null) {
                            "${firstInnings.teamName.uppercase()} ${firstInnings.totalRuns}/${firstInnings.wickets} (${firstInnings.oversFormatted})"
                        } else {
                            "${state.battingTeamName.uppercase()} ${state.totalRuns}/${state.wickets} (${state.oversFormatted})$batMarker"
                        }
                        val rightText = if (firstInnings != null) {
                            "${state.battingTeamName.uppercase()} ${state.totalRuns}/${state.wickets} (${state.oversFormatted})$batMarker"
                        } else {
                            "${state.bowlingTeamName.uppercase()} YET TO BAT"
                        }

                        Text(
                            text = leftText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = BarlowCondensedFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.4.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (firstInnings != null) c.heroInk.copy(alpha = 0.88f) else c.heroInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Surface(
                            shape = RoundedCornerShape(99.dp),
                            color = c.heroAccent.copy(alpha = 0.25f),
                            modifier = Modifier.padding(horizontal = 6.dp)
                        ) {
                            Text(
                                text = "VS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 10.sp,
                                    letterSpacing = 0.8.sp,
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = c.heroAccent,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                        Text(
                            text = rightText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = BarlowCondensedFamily,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = 0.4.sp,
                                fontFeatureSettings = "tnum"
                            ),
                            color = if (firstInnings != null) c.heroInk else c.heroInkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Main Hero Row: Massive Score & Overs Glass Pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        modifier = Modifier.weight(1f)
                    ) {
                        AnimatedContent(
                            targetState = "${state.totalRuns}",
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMediumLow)
                                ) { -it / 4 } + fadeIn()).togetherWith(
                                    slideOutVertically { it / 4 } + fadeOut()
                                )
                            },
                            label = "hero_runs"
                        ) { runsText ->
                            val sizeSp = when {
                                compactMode && runsText.length >= 3 -> 44.sp
                                compactMode -> 50.sp
                                runsText.length >= 3 -> 54.sp
                                else -> 62.sp
                            }
                            Text(
                                text = runsText,
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontSize = sizeSp,
                                    lineHeight = sizeSp * 0.90f,
                                    fontWeight = FontWeight.Normal,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                color = c.heroInk,
                                maxLines = 1
                            )
                        }
                        AnimatedContent(
                            targetState = "${state.wickets}",
                            transitionSpec = { fadeIn().togetherWith(fadeOut()) },
                            label = "hero_wkts"
                        ) { wktsText ->
                            Text(
                                text = "/$wktsText",
                                style = MaterialTheme.typography.displayMedium.copy(
                                    fontSize = if (compactMode) 28.sp else 34.sp,
                                    lineHeight = if (compactMode) 30.sp else 36.sp,
                                    fontWeight = FontWeight.Normal,
                                    platformStyle = PlatformTextStyle(includeFontPadding = false)
                                ),
                                color = if (state.wickets > 0) c.heroWicketInk else c.heroInkMuted,
                                maxLines = 1,
                                modifier = Modifier.padding(bottom = if (compactMode) 2.dp else 4.dp, start = 2.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(10.dp))

                    // Crisp Overs Readout
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = c.heroChipBg,
                        border = BorderStroke(1.dp, PureWhite.copy(alpha = 0.14f)),
                        modifier = Modifier.testTag("overs_display_box")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = if (compactMode) 3.dp else 5.dp
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.label_overs),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 9.sp,
                                    letterSpacing = 1.sp
                                ),
                                color = c.heroInkMuted
                            )
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = state.oversFormatted,
                                    style = MaterialTheme.typography.displayMedium.copy(
                                        fontSize = if (compactMode) 24.sp else 28.sp,
                                        lineHeight = if (compactMode) 25.sp else 29.sp,
                                        fontFamily = BarlowCondensedFamily,
                                        fontWeight = FontWeight.Normal,
                                        platformStyle = PlatformTextStyle(includeFontPadding = false)
                                    ),
                                    color = c.heroInk,
                                    maxLines = 1
                                )
                                state.totalOversLimit?.let { limit ->
                                    Text(
                                        text = "/$limit",
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontFamily = BarlowCondensedFamily,
                                            fontWeight = FontWeight.Normal,
                                            fontSize = 18.sp
                                        ),
                                        color = c.heroInkMuted,
                                        modifier = Modifier.padding(bottom = 1.dp, start = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Telemetry Footer Ribbon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(PureWhite.copy(alpha = 0.08f))
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    HeroStatItem(label = stringResource(R.string.label_crr), value = state.currentRunRate)
                    RibbonDivider()
                    HeroStatItem(label = "4s", value = "${state.fours}", accent = c.heroAccent)
                    RibbonDivider()
                    HeroStatItem(label = "6s", value = "${state.sixes}")
                    RibbonDivider()
                    HeroStatItem(
                        label = "EXT",
                        value = if (state.wides + state.noBalls > 0) {
                            "${state.extraRunsTotal} (${state.wides}w ${state.noBalls}n)"
                        } else {
                            "0"
                        },
                        accent = if (state.wides + state.noBalls > 0) Color(0xFFFCD34D) else c.heroInk
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroStatItem(label: String, value: String, accent: Color? = null) {
    val c = PitchTheme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.5.sp),
            color = c.heroInkMuted
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.copy(
                fontFamily = BarlowCondensedFamily,
                fontSize = 16.sp,
                fontWeight = FontWeight.Normal,
                letterSpacing = 0.3.sp,
                fontFeatureSettings = "tnum"
            ),
            color = accent ?: c.heroInk,
            maxLines = 1
        )
    }
}

@Composable
private fun RibbonDivider() {
    Box(
        modifier = Modifier
            .height(12.dp)
            .width(1.dp)
            .background(PureWhite.copy(alpha = 0.16f))
    )
}

/**
 * Turf Active Batters & Bowler Broadcast Card (inspired by CricHeroes mobile layout).
 * Shown cleanly when Player Tracking is enabled in Settings.
 */
@Composable
fun ActivePlayersCard(
    state: LiveMatchState,
    onPickStriker: () -> Unit,
    onPickNonStriker: () -> Unit,
    onSwapStrike: () -> Unit,
    onPickBowler: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    val striker = state.strikerStat
    val nonStriker = state.nonStrikerStat
    val bowler = state.bowlerStat

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("active_players_card"),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        border = BorderStroke(1.dp, c.divider),
        shadowElevation = if (c.isDark) 0.dp else 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Batters Row + quick Swap Strike button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Striker Chip
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.fourSoft)
                        .clickable(onClick = onPickStriker)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("striker_player_button")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsCricket,
                            contentDescription = null,
                            tint = c.fourInk,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (striker != null) "${striker.name}*" else "Pick Striker*",
                            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                            color = c.fourInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = striker?.let { "${it.runs} (${it.balls}) · SR ${it.strikeRate}" } ?: "Tap to choose",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.fourInk.copy(alpha = 0.85f),
                        maxLines = 1
                    )
                }

                // Swap Strike Pill
                Surface(
                    onClick = onSwapStrike,
                    shape = CircleShape,
                    color = c.surfaceTonal,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("swap_strike_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = "Swap strike",
                            tint = c.inkPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Non-Striker Chip
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .background(c.surfaceTonal)
                        .clickable(onClick = onPickNonStriker)
                        .padding(horizontal = 9.dp, vertical = 4.dp)
                        .testTag("non_striker_player_button")
                ) {
                    Text(
                        text = nonStriker?.name ?: "Non-Striker",
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                        color = c.inkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = nonStriker?.let { "${it.runs} (${it.balls}) · SR ${it.strikeRate}" } ?: "Tap to choose",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.sp,
                            fontFeatureSettings = "tnum"
                        ),
                        color = c.inkMuted,
                        maxLines = 1
                    )
                }
            }

            HorizontalDivider(color = c.divider)

            // Active Bowler Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onPickBowler)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
                    .testTag("active_bowler_button"),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Filled.SportsBaseball,
                        contentDescription = null,
                        tint = c.extraStart,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = bowler?.name ?: "Select Bowler",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (bowler != null) c.inkPrimary else c.extraInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Text(
                    text = bowler?.let { "${it.oversFormatted}-${it.runsConceded}-${it.wickets}  ·  ECO ${it.economy}" }
                        ?: "Tap to pick",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = BarlowCondensedFamily,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Normal,
                        letterSpacing = 0.3.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    color = c.inkSecondary,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
fun TargetChaseStrip(
    state: LiveMatchState,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    val target = state.targetRuns ?: return
    val needed = state.runsNeeded ?: return
    val ballsLeft = state.ballsRemaining
    val animatedProgress by animateFloatAsState(
        targetValue = state.chaseProgress,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
        label = "chase_progress"
    )
    val isReached = state.totalRuns >= target
    val isEndedWithoutWin = state.matchStatus != MatchStatus.LIVE && !isReached

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("target_chase_strip"),
        shape = RoundedCornerShape(14.dp),
        color = when {
            isReached -> c.fourStart
            isEndedWithoutWin -> c.surfaceTonal
            else -> c.fourSoft
        },
        border = when {
            isReached -> null
            isEndedWithoutWin -> BorderStroke(1.dp, c.divider)
            else -> BorderStroke(1.dp, c.fourStart.copy(alpha = 0.4f))
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = if (isReached) Icons.Filled.EmojiEvents else Icons.Filled.Flag,
                        contentDescription = null,
                        tint = when {
                            isReached -> PureWhite
                            isEndedWithoutWin -> c.inkSecondary
                            else -> c.fourInk
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = when {
                            isReached -> if (state.isSecondInnings) state.buildResultSummary() else stringResource(R.string.label_target_reached)
                            isEndedWithoutWin -> state.buildResultSummary()
                            ballsLeft != null -> stringResource(R.string.label_need_format, needed, ballsLeft)
                            needed == 1 -> stringResource(R.string.label_need_unlimited, needed)
                            else -> stringResource(R.string.label_need_unlimited_plural, needed)
                        },
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold),
                        color = when {
                            isReached -> PureWhite
                            isEndedWithoutWin -> c.inkPrimary
                            else -> c.fourInk
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                val rrr = state.requiredRunRate
                if (!isReached && !isEndedWithoutWin && rrr != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (c.isDark) c.surface else PureWhite
                    ) {
                        Text(
                            text = "RRR $rrr",
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontFamily = BarlowCondensedFamily,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                fontFeatureSettings = "tnum"
                            ),
                            color = c.fourInk,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            if (!isReached && !isEndedWithoutWin) {
                Spacer(modifier = Modifier.height(5.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(99.dp))
                        .background(if (c.isDark) c.surface.copy(alpha = 0.7f) else PureWhite)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedProgress)
                            .height(6.dp)
                            .clip(RoundedCornerShape(99.dp))
                            .background(Brush.horizontalGradient(listOf(c.fourStart, c.fourEnd)))
                    )
                }
            }
        }
    }
}

@Composable
fun CompletionBanner(
    state: LiveMatchState,
    visible: Boolean,
    onSaveAndNew: () -> Unit,
    onStartSecondInnings: () -> Unit,
    onKeepScoring: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    AnimatedVisibility(
        visible = visible && state.isInningsComplete,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        val isWin = state.matchStatus == MatchStatus.TARGET_REACHED
        val bgColor = when (state.matchStatus) {
            MatchStatus.TARGET_REACHED -> c.fourSoft
            MatchStatus.ALL_OUT -> c.wicketSoft
            else -> c.surfaceTonal
        }
        val accentColor = when (state.matchStatus) {
            MatchStatus.TARGET_REACHED -> c.fourStart
            MatchStatus.ALL_OUT -> c.wicketStart
            else -> c.sixStart
        }
        val inkColor = when (state.matchStatus) {
            MatchStatus.TARGET_REACHED -> c.fourInk
            MatchStatus.ALL_OUT -> c.wicketInk
            else -> c.inkPrimary
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("innings_complete_banner"),
            shape = RoundedCornerShape(16.dp),
            color = bgColor,
            border = BorderStroke(1.5.dp, accentColor.copy(alpha = 0.6f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (isWin) Icons.Filled.EmojiEvents else Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = inkColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = state.buildResultSummary(),
                        style = MaterialTheme.typography.titleMedium,
                        color = inkColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.inningsNumber == 1 && state.targetRuns == null && state.deliveries.isNotEmpty()) {
                        Button(
                            onClick = onStartSecondInnings,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("banner_second_innings_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = PureWhite
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("Start 2nd Innings", style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Button(
                            onClick = onSaveAndNew,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("banner_save_new_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accentColor,
                                contentColor = PureWhite
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.action_save_and_new),
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onKeepScoring,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("banner_continue_button"),
                        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.6f)),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Dismiss",
                            style = MaterialTheme.typography.labelLarge,
                            color = inkColor
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun OverTimelineStrip(
    currentOver: OverSummary,
    previousOver: OverSummary?,
    hasAnyBalls: Boolean,
    onTapOvers: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    val listState = rememberLazyListState()

    LaunchedEffect(currentOver.deliveries.size, currentOver.overNumber) {
        if (currentOver.deliveries.isNotEmpty()) {
            listState.animateScrollToItem(currentOver.deliveries.size - 1)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClickLabel = "Open over-by-over breakdown", onClick = onTapOvers)
            .testTag("over_timeline_strip"),
        shape = RoundedCornerShape(14.dp),
        color = c.surface,
        shadowElevation = if (c.isDark) 0.dp else 1.dp,
        border = BorderStroke(1.dp, c.divider)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "OVER ${currentOver.overNumber}",
                        style = MaterialTheme.typography.labelLarge.copy(
                            letterSpacing = 0.8.sp,
                            fontWeight = FontWeight.ExtraBold
                        ),
                        color = c.inkPrimary
                    )
                    if (currentOver.deliveries.isNotEmpty()) {
                        Surface(shape = RoundedCornerShape(6.dp), color = c.surfaceTonal) {
                            Text(
                                text = "+${currentOver.runsInOver}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum",
                                    fontWeight = FontWeight.ExtraBold
                                ),
                                color = c.inkPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    previousOver?.let { prev ->
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = c.surfaceTonal.copy(alpha = 0.8f)
                        ) {
                            Text(
                                text = "PREV ${prev.runsInOver}r" +
                                    if (prev.wicketsInOver > 0) "/${prev.wicketsInOver}w" else "",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = c.inkSecondary,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = "All Overs ›",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = c.fourInk
                    )
                }
            }

            if (!hasAnyBalls) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .background(c.fourSoft)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SportsCricket,
                            contentDescription = null,
                            tint = c.fourInk,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        text = stringResource(R.string.label_no_balls_yet),
                        style = MaterialTheme.typography.bodyMedium,
                        color = c.inkMuted
                    )
                }
            } else {
                LazyRow(
                    state = listState,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    contentPadding = PaddingValues(end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    if (currentOver.deliveries.isEmpty()) {
                        item(key = "over_ready") {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .height(32.dp)
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(c.fourSoft)
                                    .padding(horizontal = 12.dp)
                            ) {
                                Text(
                                    text = "Over ${currentOver.overNumber} ready",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = c.fourInk
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = currentOver.deliveries,
                            key = { index, _ -> "${currentOver.overNumber}_$index" }
                        ) { _, record ->
                            DeliveryPill(record = record)
                        }
                    }

                    val legalBowled = currentOver.deliveries.count { it.isLegalBall }
                    val remaining = (6 - legalBowled).coerceAtLeast(0)
                    items(remaining) { idx ->
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx == 0) c.surfaceTonal else c.surfaceTonal.copy(alpha = 0.45f)
                                )
                                .border(
                                    width = if (idx == 0) 1.5.dp else 1.dp,
                                    color = if (idx == 0) c.fourStart.copy(alpha = 0.65f) else c.divider,
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun DeliveryPill(
    event: DeliveryEvent,
    compact: Boolean = false
) {
    DeliveryPill(
        record = DeliveryRecord(event = event, runsAdded = event.defaultRuns),
        compact = compact
    )
}

@Composable
fun DeliveryPill(
    record: DeliveryRecord,
    compact: Boolean = false
) {
    val c = PitchTheme.colors
    val event = record.event
    val (bg, fg, border) = when (event) {
        DeliveryEvent.FOUR -> Triple(c.fourStart, PureWhite, c.fourEnd)
        DeliveryEvent.SIX -> Triple(c.sixStart, PureWhite, c.sixEnd)
        DeliveryEvent.WICKET -> Triple(c.wicketStart, PureWhite, c.wicketEnd)
        DeliveryEvent.WIDE, DeliveryEvent.NO_BALL -> Triple(c.extraSoft, c.extraInk, c.extraStart.copy(alpha = 0.55f))
        DeliveryEvent.DOT -> Triple(c.surfaceTonal, c.inkMuted, c.divider)
        else -> Triple(c.surfaceTonal, c.inkPrimary, c.divider)
    }

    val height = if (compact) 28.dp else 33.dp
    val fontSize = if (compact) 11.sp else 13.sp
    val isExtra = !event.isLegalBall
    val label = if (isExtra && record.runsAdded == 0) "${event.shortLabel}⁰" else event.shortLabel

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .height(height)
            .then(if (isExtra) Modifier else Modifier.width(height))
            .clip(CircleShape)
            .background(bg)
            .border(1.dp, border, CircleShape)
            .padding(horizontal = if (isExtra) 8.dp else 0.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontSize = if (event == DeliveryEvent.DOT) 18.sp else fontSize,
                fontWeight = FontWeight.ExtraBold,
                fontFeatureSettings = "tnum"
            ),
            color = fg,
            maxLines = 1
        )
    }
}
