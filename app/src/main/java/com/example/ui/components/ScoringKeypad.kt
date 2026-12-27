package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.DeliveryEvent
import com.example.model.DeliveryRecord
import com.example.ui.theme.BarlowCondensedFamily
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@Composable
fun ScoringKeypad(
    lastRecord: DeliveryRecord?,
    wideAddsExtra: Boolean,
    noBallAddsExtra: Boolean,
    isInningsComplete: Boolean = false,
    onDelivery: (DeliveryEvent) -> Unit,
    onUndo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = PitchTheme.colors
    val keysEnabled = !isInningsComplete

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        // Row 1: 0 (Dot), 1, 2
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TactileRunKey(
                primaryLabel = "0",
                secondaryLabel = stringResource(R.string.key_dot_sub),
                topColor = c.surfaceElevated,
                bottomColor = c.surfaceElevated,
                lipColor = c.keyLipNeutral,
                contentColor = c.inkPrimary,
                subLabelColor = c.inkMuted,
                borderColor = c.keyBorderSubtle,
                testTag = "key_dot_0",
                contentDescription = "Record dot ball, 0 runs",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.DOT) },
                modifier = Modifier.weight(1f)
            )
            TactileRunKey(
                primaryLabel = "1",
                secondaryLabel = stringResource(R.string.key_run_sub),
                topColor = c.surfaceElevated,
                bottomColor = c.surfaceElevated,
                lipColor = c.keyLipNeutral,
                contentColor = c.inkPrimary,
                subLabelColor = c.inkSecondary,
                borderColor = c.keyBorderSubtle,
                testTag = "key_run_1",
                contentDescription = "Record 1 run",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.RUN_1) },
                modifier = Modifier.weight(1f)
            )
            TactileRunKey(
                primaryLabel = "2",
                secondaryLabel = stringResource(R.string.key_runs_sub),
                topColor = c.surfaceElevated,
                bottomColor = c.surfaceElevated,
                lipColor = c.keyLipNeutral,
                contentColor = c.inkPrimary,
                subLabelColor = c.inkSecondary,
                borderColor = c.keyBorderSubtle,
                testTag = "key_run_2",
                contentDescription = "Record 2 runs",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.RUN_2) },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 2: 3, 4 (Emerald Boundary), 6 (Royal/Navy Maximum)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TactileRunKey(
                primaryLabel = "3",
                secondaryLabel = stringResource(R.string.key_runs_sub),
                topColor = c.surfaceElevated,
                bottomColor = c.surfaceElevated,
                lipColor = c.keyLipNeutral,
                contentColor = c.inkPrimary,
                subLabelColor = c.inkSecondary,
                borderColor = c.keyBorderSubtle,
                testTag = "key_run_3",
                contentDescription = "Record 3 runs",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.RUN_3) },
                modifier = Modifier.weight(1f)
            )
            TactileRunKey(
                primaryLabel = "4",
                secondaryLabel = stringResource(R.string.key_four_sub),
                topColor = c.fourStart,
                bottomColor = c.fourEnd,
                lipColor = c.fourLip,
                contentColor = PureWhite,
                subLabelColor = PureWhite.copy(alpha = 0.88f),
                borderColor = null,
                testTag = "key_run_4",
                contentDescription = "Record boundary, 4 runs",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.FOUR) },
                modifier = Modifier.weight(1f)
            )
            TactileRunKey(
                primaryLabel = "6",
                secondaryLabel = stringResource(R.string.key_six_sub),
                topColor = c.sixStart,
                bottomColor = c.sixEnd,
                lipColor = c.sixLip,
                contentColor = PureWhite,
                subLabelColor = PureWhite.copy(alpha = 0.88f),
                borderColor = null,
                testTag = "key_run_6",
                contentDescription = "Record six, 6 runs",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.SIX) },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 3: Wide, No Ball (dynamic rule labels!), Wicket
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.92f),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            TactileActionKey(
                title = stringResource(R.string.key_wide),
                subtitle = if (wideAddsExtra) "+1 EXTRA" else "NO RUN",
                topColor = c.extraStart,
                bottomColor = c.extraEnd,
                lipColor = c.extraLip,
                testTag = "key_wide",
                contentDescription = if (wideAddsExtra) "Record wide ball, plus 1 extra run" else "Record wide ball, 0 extra runs, re-bowl",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.WIDE) },
                modifier = Modifier.weight(1f)
            )
            TactileActionKey(
                title = stringResource(R.string.key_no_ball),
                subtitle = if (noBallAddsExtra) "+1 EXTRA" else "NO RUN",
                topColor = c.extraStart,
                bottomColor = c.extraEnd,
                lipColor = c.extraLip,
                testTag = "key_no_ball",
                contentDescription = if (noBallAddsExtra) "Record no ball, plus 1 extra run" else "Record no ball, 0 extra runs, re-bowl",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.NO_BALL) },
                modifier = Modifier.weight(1f)
            )
            TactileActionKey(
                title = stringResource(R.string.key_wicket),
                subtitle = stringResource(R.string.key_wicket_sub),
                topColor = c.wicketStart,
                bottomColor = c.wicketEnd,
                lipColor = c.wicketLip,
                testTag = "key_wicket",
                contentDescription = "Record wicket out",
                enabled = keysEnabled,
                onClick = { onDelivery(DeliveryEvent.WICKET) },
                modifier = Modifier.weight(1f)
            )
        }

        // Row 4: Sleek Undo Bar with embedded DeliveryPill preview
        val canUndo = lastRecord != null
        val undoInteraction = remember { MutableInteractionSource() }
        val isUndoPressed by undoInteraction.collectIsPressedAsState()
        val undoScale by animateFloatAsState(
            targetValue = if (isUndoPressed && canUndo) 0.98f else 1f,
            animationSpec = spring(stiffness = Spring.StiffnessHigh),
            label = "undo_scale"
        )

        Surface(
            onClick = onUndo,
            enabled = canUndo,
            interactionSource = undoInteraction,
            shape = RoundedCornerShape(12.dp),
            color = if (canUndo) c.undoBg else c.surface.copy(alpha = 0.6f),
            border = BorderStroke(
                width = 1.dp,
                color = if (canUndo) c.undoBorder.copy(alpha = 0.6f) else c.divider
            ),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .graphicsLayer {
                    scaleX = undoScale
                    scaleY = undoScale
                }
                .testTag("key_undo")
                .semantics {
                    contentDescription = if (lastRecord != null) {
                        "Undo last delivery: ${lastRecord.event.undoLabel}"
                    } else {
                        "Undo disabled, no balls logged"
                    }
                }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (canUndo) c.surface.copy(alpha = 0.85f) else c.surfaceTonal.copy(alpha = 0.6f)
                        )
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Undo,
                        contentDescription = null,
                        tint = if (canUndo) c.undoInk else c.inkMuted.copy(alpha = 0.55f),
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (lastRecord != null) {
                        "${stringResource(R.string.action_undo_last_prefix)} · ${lastRecord.event.undoLabel}"
                    } else {
                        stringResource(R.string.action_no_balls_to_undo)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.4.sp
                    ),
                    color = if (canUndo) c.undoInk else c.inkMuted.copy(alpha = 0.55f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (lastRecord != null) {
                    Spacer(modifier = Modifier.width(10.dp))
                    DeliveryPill(record = lastRecord, compact = true)
                }
            }
        }
    }
}

@Composable
private fun TactileRunKey(
    primaryLabel: String,
    secondaryLabel: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    contentColor: Color,
    subLabelColor: Color,
    borderColor: Color?,
    testTag: String,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val lipDepth by animateDpAsState(
        targetValue = if (!enabled || isPressed) 1.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "lip_$primaryLabel"
    )
    val pressOffset by animateFloatAsState(
        targetValue = if (enabled && isPressed) 3f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "offset_$primaryLabel"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .clip(RoundedCornerShape(12.dp))
            .background(lipColor)
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            border = borderColor?.let { BorderStroke(1.dp, it) },
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = lipDepth)
                .graphicsLayer { translationY = pressOffset }
                .testTag(testTag)
                .semantics { this.contentDescription = contentDescription }
        ) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            ) {
                val h = maxHeight
                val digitSp = (h.value * 0.60f).coerceIn(24f, 44f).sp
                val subSp = if (h < 54.dp) 8.5.sp else 9.5.sp
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 2.dp)
                ) {
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = BarlowCondensedFamily,
                            fontSize = digitSp,
                            lineHeight = digitSp * 0.92f,
                            fontWeight = FontWeight.Normal,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = contentColor,
                        maxLines = 1
                    )
                    if (h >= 40.dp) {
                        Text(
                            text = secondaryLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = subSp,
                                lineHeight = subSp * 1.1f,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.7.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            color = subLabelColor,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TactileActionKey(
    title: String,
    subtitle: String,
    topColor: Color,
    bottomColor: Color,
    lipColor: Color,
    testTag: String,
    contentDescription: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val lipDepth by animateDpAsState(
        targetValue = if (!enabled || isPressed) 1.dp else 4.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "action_lip_$title"
    )
    val pressOffset by animateFloatAsState(
        targetValue = if (enabled && isPressed) 3f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "action_offset_$title"
    )

    Box(
        modifier = modifier
            .fillMaxHeight()
            .graphicsLayer { alpha = if (enabled) 1f else 0.42f }
            .clip(RoundedCornerShape(12.dp))
            .background(lipColor)
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            interactionSource = interactionSource,
            shape = RoundedCornerShape(12.dp),
            color = Color.Transparent,
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = lipDepth)
                .graphicsLayer { translationY = pressOffset }
                .testTag(testTag)
                .semantics { this.contentDescription = contentDescription }
        ) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .background(Brush.verticalGradient(listOf(topColor, bottomColor)))
            ) {
                val h = maxHeight
                val titleSp = (h.value * 0.40f).coerceIn(18f, 26f).sp
                val subSp = if (h < 50.dp) 8.5.sp else 9.5.sp
                Column(
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontFamily = BarlowCondensedFamily,
                            fontSize = titleSp,
                            lineHeight = titleSp * 0.98f,
                            fontWeight = FontWeight.Normal,
                            letterSpacing = 0.6.sp,
                            platformStyle = PlatformTextStyle(includeFontPadding = false)
                        ),
                        color = PureWhite,
                        maxLines = 1
                    )
                    if (h >= 40.dp) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontSize = subSp,
                                lineHeight = subSp * 1.15f,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 0.5.sp,
                                platformStyle = PlatformTextStyle(includeFontPadding = false)
                            ),
                            color = PureWhite.copy(alpha = 0.9f),
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}
