package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.PitchTheme
import com.example.ui.theme.PureWhite

private val QuickOverOptions = listOf(5, 6, 8, 10, 12, 15, 20)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TargetSetupSheet(
    currentTitle: String,
    currentTarget: Int?,
    currentOversLimit: Int?,
    isTargetLocked: Boolean = false,
    onDismiss: () -> Unit,
    onApply: (title: String, targetRuns: Int?, totalOversLimit: Int?) -> Unit,
    onClearTarget: () -> Unit
) {
    val c = PitchTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var titleText by remember { mutableStateOf(currentTitle) }
    var targetText by remember { mutableStateOf(currentTarget?.toString().orEmpty()) }
    var oversText by remember { mutableStateOf(currentOversLimit?.toString().orEmpty()) }
    var targetError by remember { mutableStateOf<String?>(null) }
    var oversError by remember { mutableStateOf<String?>(null) }

    val errTarget = stringResource(R.string.label_error_target)
    val errOvers = stringResource(R.string.label_error_overs)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.surface,
        contentColor = c.inkPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.title_target_sheet),
                    style = MaterialTheme.typography.titleLarge,
                    color = c.inkPrimary
                )
                val showClear = if (isTargetLocked) {
                    currentOversLimit != null
                } else {
                    currentTarget != null || currentOversLimit != null
                }
                if (showClear) {
                    TextButton(
                        onClick = {
                            onClearTarget()
                            onDismiss()
                        },
                        modifier = Modifier.testTag("clear_target_button")
                    ) {
                        Text(
                            text = if (isTargetLocked) "Clear Overs" else stringResource(R.string.action_clear_target),
                            color = c.wicketStart,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = titleText,
                onValueChange = { if (it.length <= 32) titleText = it },
                label = { Text(stringResource(R.string.hint_match_title)) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = c.fourStart,
                    unfocusedBorderColor = c.divider,
                    focusedLabelColor = c.fourInk,
                    unfocusedLabelColor = c.inkMuted,
                    focusedTextColor = c.inkPrimary,
                    unfocusedTextColor = c.inkPrimary,
                    focusedContainerColor = c.surface,
                    unfocusedContainerColor = c.surfaceTonal
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_match_title")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { input ->
                        if (!isTargetLocked && input.length <= 4 && input.all { it.isDigit() }) {
                            targetText = input
                            targetError = null
                        }
                    },
                    enabled = !isTargetLocked,
                    readOnly = isTargetLocked,
                    label = { Text("Target runs") },
                    singleLine = true,
                    isError = !isTargetLocked && targetError != null,
                    supportingText = if (isTargetLocked) {
                        { Text("Locked from 1st innings") }
                    } else {
                        targetError?.let { { Text(it) } }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.fourStart,
                        unfocusedBorderColor = c.divider,
                        focusedLabelColor = c.fourInk,
                        unfocusedLabelColor = c.inkMuted,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceTonal,
                        disabledTextColor = c.inkMuted,
                        disabledBorderColor = c.divider,
                        disabledLabelColor = c.inkMuted,
                        disabledContainerColor = c.surfaceTonal,
                        disabledSupportingTextColor = c.inkMuted
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_target_runs")
                )

                OutlinedTextField(
                    value = oversText,
                    onValueChange = { input ->
                        if (input.length <= 2 && input.all { it.isDigit() }) {
                            oversText = input
                            oversError = null
                        }
                    },
                    label = { Text("Total overs") },
                    singleLine = true,
                    isError = oversError != null,
                    supportingText = oversError?.let { { Text(it) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.sixStart,
                        unfocusedBorderColor = c.divider,
                        focusedLabelColor = c.inkPrimary,
                        unfocusedLabelColor = c.inkMuted,
                        focusedTextColor = c.inkPrimary,
                        unfocusedTextColor = c.inkPrimary,
                        focusedContainerColor = c.surface,
                        unfocusedContainerColor = c.surfaceTonal
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("input_total_overs")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.label_quick_overs),
                    style = MaterialTheme.typography.labelMedium,
                    color = c.inkMuted
                )
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(QuickOverOptions) { overVal ->
                        val selected = oversText == overVal.toString()
                        FilterChip(
                            selected = selected,
                            onClick = {
                                oversText = if (selected) "" else overVal.toString()
                                oversError = null
                            },
                            label = { Text(text = "$overVal ov", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = c.fourSoft,
                                selectedLabelColor = c.fourInk,
                                containerColor = c.surfaceTonal,
                                labelColor = c.inkPrimary
                            ),
                            border = BorderStroke(1.5.dp, if (selected) c.fourStart else c.divider),
                            modifier = Modifier.height(48.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("cancel_target_button"),
                    border = BorderStroke(1.5.dp, c.divider),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_cancel),
                        color = c.inkSecondary,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                Button(
                    onClick = {
                        val parsedTarget = if (isTargetLocked) {
                            currentTarget
                        } else if (targetText.isBlank()) {
                            null
                        } else {
                            targetText.toIntOrNull()
                        }
                        val parsedOvers = if (oversText.isBlank()) null else oversText.toIntOrNull()

                        var valid = true
                        if (!isTargetLocked && targetText.isNotBlank() && (parsedTarget == null || parsedTarget < 1)) {
                            targetError = errTarget
                            valid = false
                        }
                        if (oversText.isNotBlank() && (parsedOvers == null || parsedOvers !in 1..99)) {
                            oversError = errOvers
                            valid = false
                        }
                        if (valid) {
                            onApply(titleText, parsedTarget, parsedOvers)
                            onDismiss()
                        }
                    },
                    modifier = Modifier
                        .weight(1.4f)
                        .height(52.dp)
                        .testTag("apply_target_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = c.fourStart,
                        contentColor = PureWhite
                    ),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Text(
                        text = stringResource(R.string.action_apply_target),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}
