package com.todokanai.composepracticenew.compose.frag

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.dropUnlessResumed
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.compose.settings.NotificationSettingsSection
import com.todokanai.composepracticenew.compose.settings.TransferLimitSection
import com.todokanai.composepracticenew.notification.openAppNotificationSettings
import com.todokanai.composepracticenew.notification.openNotificationSettingsOf
import com.todokanai.composepracticenew.viewmodel.NotificationSettingsViewModel
import com.todokanai.composepracticenew.viewmodel.TransferLimitViewModel
import com.todokanai.inputpolicy.compose.isLifecycleResumed

@Composable
fun SettingsFrag(
    modifier: Modifier,
    notificationViewModel: NotificationSettingsViewModel,
    transferLimitViewModel: TransferLimitViewModel
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(16.dp)
        )
        NotificationSettings(notificationViewModel)
        TransferLimitSettings(transferLimitViewModel)
    }
}

@Composable
private fun TransferLimitSettings(viewModel: TransferLimitViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    uiState?.let { TransferLimitSection(it, viewModel::onLimitChange) }
}

@Composable
private fun NotificationSettings(viewModel: NotificationSettingsViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshSystemStatus() }

    uiState?.let { state ->
        NotificationSettingsSection(
            state = state,
            onSoundChange = viewModel::onSoundChange,
            onLockScreenChange = viewModel::onLockScreenChange,
            onOpenAppSettings = dropUnlessResumed { if (!context.openAppNotificationSettings()) viewModel.onSystemSettingsUnavailable() },
            onOpenKindSettings = { kind ->
                if (lifecycleOwner.isLifecycleResumed && !context.openNotificationSettingsOf(kind)) viewModel.onSystemSettingsUnavailable()
            }
        )
    }
}
