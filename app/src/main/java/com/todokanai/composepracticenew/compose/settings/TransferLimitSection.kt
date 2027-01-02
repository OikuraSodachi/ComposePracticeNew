package com.todokanai.composepracticenew.compose.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.presets.dialog.SingleChoiceDialog
import com.todokanai.composepracticenew.model.TransferDirection
import com.todokanai.composepracticenew.model.TransferLimits
import com.todokanai.composepracticenew.model.TransferRateLimit
import com.todokanai.composepracticenew.tools.independent.readableFileSize_td
import com.todokanai.composepracticenew.ui.model.TransferLimitUiState
import com.todokanai.composepracticenew.ui.model.transferRateLimitOptions

@Composable
fun TransferLimitSection(
    state: TransferLimitUiState,
    onLimitChange: (TransferDirection, TransferRateLimit) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_section_transfer),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        when (state) {
            is TransferLimitUiState.Loaded -> LimitRows(state.limits, onLimitChange)
            TransferLimitUiState.Unreadable -> LimitsUnreadableNotice()
        }
    }
}

@Composable
private fun LimitsUnreadableNotice() {
    Text(
        text = stringResource(R.string.transfer_limit_unreadable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun LimitRows(limits: TransferLimits, onLimitChange: (TransferDirection, TransferRateLimit) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf<TransferDirection?>(null) }

    TransferDirection.entries.forEach { direction ->
        HorizontalDivider()
        LimitRow(titleRes(direction), limitLabel(limits.limitOf(direction))) { choosing = direction }
    }
    choosing?.let { direction ->
        SingleChoiceDialog(
            title = stringResource(titleRes(direction)),
            options = transferRateLimitOptions,
            selected = limits.limitOf(direction),
            labelOf = { limitLabel(it) },
            onSelect = { onLimitChange(direction, it) },
            onDismiss = { choosing = null }
        )
    }
}

@Composable
private fun LimitRow(@StringRes title: Int, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = stringResource(title), modifier = Modifier.weight(1f))
        Text(text = value, color = MaterialTheme.colorScheme.primary)
    }
}

@StringRes
private fun titleRes(direction: TransferDirection): Int = when (direction) {
    TransferDirection.UPLOAD -> R.string.transfer_limit_upload
    TransferDirection.DOWNLOAD -> R.string.transfer_limit_download
}

@Composable
private fun limitLabel(limit: TransferRateLimit): String = when (limit) {
    TransferRateLimit.Unlimited -> stringResource(R.string.transfer_limit_unlimited)
    is TransferRateLimit.BytesPerSecond -> stringResource(R.string.transfer_limit_per_second, readableFileSize_td(limit.value))
}
