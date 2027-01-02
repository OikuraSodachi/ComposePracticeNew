package com.todokanai.composepracticenew.compose.settings

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.ui.model.NotificationChoice
import com.todokanai.composepracticenew.ui.model.NotificationChoices
import com.todokanai.composepracticenew.ui.model.NotificationKindStatus
import com.todokanai.composepracticenew.ui.model.NotificationSettingsUiState
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import com.todokanai.composepracticenew.ui.model.notificationKindRes

@Composable
fun NotificationSettingsSection(
    state: NotificationSettingsUiState,
    onSoundChange: (NotificationKind.Alerting, Boolean) -> Unit,
    onLockScreenChange: (NotificationKind, Boolean) -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenKindSettings: (NotificationKind) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_section_notification),
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        )
        if (state.isAppBlocked) AppBlockedNotice(onOpenAppSettings)
        if (state.choices is NotificationChoices.Unreadable) SettingsUnreadableNotice()
        state.kinds.forEach { status ->
            HorizontalDivider()
            NotificationKindSettings(status, choiceOf(state.choices, status.kind), onSoundChange, onLockScreenChange, onOpenKindSettings)
        }
    }
}

private fun choiceOf(choices: NotificationChoices, kind: NotificationKind): NotificationChoice? = when (choices) {
    is NotificationChoices.Loaded -> choices.byKind.getValue(kind)
    NotificationChoices.Unreadable -> null
}

@Composable
private fun AppBlockedNotice(onOpenAppSettings: () -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        SystemNotice(R.string.notification_app_blocked)
        TextButton(onClick = onOpenAppSettings) { Text(stringResource(R.string.notification_open_app_settings)) }
    }
}

@Composable
private fun SettingsUnreadableNotice() {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { SystemNotice(R.string.notification_settings_unreadable) }
}

@Composable
private fun NotificationKindSettings(
    status: NotificationKindStatus,
    choice: NotificationChoice?,
    onSoundChange: (NotificationKind.Alerting, Boolean) -> Unit,
    onLockScreenChange: (NotificationKind, Boolean) -> Unit,
    onOpenKindSettings: (NotificationKind) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(notificationKindRes(status.kind)),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { onOpenKindSettings(status.kind) }) { Text(stringResource(R.string.notification_open_system_settings)) }
        }
        deliveryNoticeRes(status.delivery)?.let { SystemNotice(it) }
        choice?.sound?.let { sound ->
            SwitchRow(R.string.notification_sound, sound.isEnabled) { onSoundChange(sound.kind, it) }
        }
        choice?.let {
            SwitchRow(R.string.notification_lock_screen, it.isShownOnLockScreen) { shown -> onLockScreenChange(status.kind, shown) }
        }
        if (status.isHiddenOnLockScreenBySystem) SystemNotice(R.string.notification_kind_hidden_on_lock_screen)
    }
}

@StringRes
private fun deliveryNoticeRes(delivery: SystemDelivery): Int? = when (delivery) {
    SystemDelivery.ALLOWED -> null
    SystemDelivery.SILENCED -> R.string.notification_kind_silenced
    SystemDelivery.BLOCKED -> R.string.notification_kind_blocked
}

@Composable
private fun SystemNotice(@StringRes text: Int) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error
    )
}

@Composable
private fun SwitchRow(@StringRes label: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = stringResource(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
