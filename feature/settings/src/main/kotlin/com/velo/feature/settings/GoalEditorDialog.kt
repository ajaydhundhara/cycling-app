package com.velo.feature.settings

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.velo.core.common.MetricFormatter
import com.velo.core.model.UnitSystem
import com.velo.domain.usecase.GoalPeriod
import com.velo.domain.usecase.GoalValidation

@Composable
internal fun GoalEditorDialog(
    state: GoalEditorState,
    unitSystem: UnitSystem,
    onInputChange: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val errorText = when (state.error) {
        GoalValidation.NotANumber -> stringResource(R.string.goal_error_nan)
        GoalValidation.TooSmall -> stringResource(R.string.goal_error_small)
        GoalValidation.TooLarge -> stringResource(R.string.goal_error_large)
        is GoalValidation.Valid, null -> null
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(
                    if (state.period == GoalPeriod.DAILY) R.string.goal_dialog_daily_title else R.string.goal_dialog_weekly_title,
                ),
            )
        },
        text = {
            OutlinedTextField(
                value = state.input,
                onValueChange = onInputChange,
                label = { Text(stringResource(R.string.goal_dialog_label, MetricFormatter.distanceUnit(unitSystem))) },
                isError = errorText != null,
                supportingText = errorText?.let { { Text(it) } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            )
        },
        confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.goal_dialog_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.goal_dialog_cancel)) } },
    )
}
