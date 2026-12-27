package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.LiveMatchState
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

@Composable
fun SaveResetDialog(
    state: LiveMatchState,
    onDismiss: () -> Unit,
    onSaveAndNew: () -> Unit,
    onStartSecondInnings: () -> Unit,
    onReturnToFirstInnings: () -> Unit = {},
    onResetWithoutSaving: () -> Unit
) {
    val c = PitchTheme.colors
    val hasDeliveries = state.deliveries.isNotEmpty()
    val hasMatchData = hasDeliveries || state.firstInnings != null
    val canReturnToFirst = state.inningsNumber == 2 && !hasDeliveries && state.firstInnings != null

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = c.surface,
        titleContentColor = c.inkPrimary,
        textContentColor = c.inkSecondary,
        shape = RoundedCornerShape(24.dp),
        title = {
            Text(
                text = when {
                    state.isSecondInnings -> "Finish match or reset?"
                    hasDeliveries -> "Next innings or save match?"
                    else -> "Reset board?"
                },
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            val first = state.firstInnings
            Text(
                text = when {
                    first != null -> {
                        "${first.teamName} ${first.totalRuns}/${first.wickets} (${first.oversFormatted}) vs " +
                            "${state.battingTeamName} ${state.totalRuns}/${state.wickets} (${state.oversFormatted}).\n" +
                            "Both innings will be saved together as one match."
                    }
                    hasDeliveries -> {
                        "Current score: ${state.battingTeamName} ${state.totalRuns}/${state.wickets} in ${state.oversFormatted} overs. Start 2nd innings inside this same match, or save and start a brand-new match."
                    }
                    else -> stringResource(R.string.msg_empty_reset_dialog)
                },
                style = MaterialTheme.typography.bodyLarge
            )
        },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (state.inningsNumber == 1 && hasDeliveries && state.targetRuns == null) {
                    Button(
                        onClick = {
                            onStartSecondInnings()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_second_innings_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.sixStart,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Start 2nd Innings (Target ${state.totalRuns + 1})",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (canReturnToFirst) {
                    Button(
                        onClick = {
                            onReturnToFirstInnings()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_back_first_innings_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.sixStart,
                            contentColor = PureWhite
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = "Back to 1st Innings",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }

                if (hasMatchData) {
                    Button(
                        onClick = {
                            onSaveAndNew()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("dialog_save_and_new_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = c.fourStart,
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

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        border = BorderStroke(1.5.dp, c.divider),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.action_cancel),
                            color = c.inkSecondary,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(
                        onClick = {
                            onResetWithoutSaving()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("dialog_reset_only_button")
                    ) {
                        Text(
                            text = if (hasDeliveries) {
                                stringResource(R.string.action_discard_reset)
                            } else {
                                stringResource(R.string.action_confirm)
                            },
                            color = c.wicketStart,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    )
}
