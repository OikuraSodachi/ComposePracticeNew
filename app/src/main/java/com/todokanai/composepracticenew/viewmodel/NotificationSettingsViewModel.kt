package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.model.NotificationSettings
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import com.todokanai.composepracticenew.notification.SystemNotificationStatus
import com.todokanai.composepracticenew.ui.model.NotificationChoice
import com.todokanai.composepracticenew.ui.model.NotificationChoices
import com.todokanai.composepracticenew.ui.model.NotificationKindStatus
import com.todokanai.composepracticenew.ui.model.NotificationSettingsUiState
import com.todokanai.composepracticenew.ui.model.SoundSetting
import com.todokanai.composepracticenew.ui.model.SystemDelivery
import com.todokanai.composepracticenew.usecase.NotificationSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class NotificationSettingsViewModel @Inject constructor(
    private val useCase: NotificationSettingsUseCase,
    private val systemStatus: SystemNotificationStatus
) : ViewModel() {

    private val system = MutableStateFlow(readSystem())

    val uiState: StateFlow<NotificationSettingsUiState?> = combine(useCase.settings, system, ::uiStateOf)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun refreshSystemStatus() {
        system.value = readSystem()
    }

    fun onSoundChange(kind: NotificationKind.Alerting, enabled: Boolean) = useCase.saveSound(kind, enabled)

    fun onLockScreenChange(kind: NotificationKind, shown: Boolean) = useCase.saveLockScreen(kind, shown)

    fun onSystemSettingsUnavailable() = useCase.reportSystemSettingsUnavailable()

    private fun readSystem() = SystemSnapshot(
        isAppBlocked = systemStatus.isAppBlocked(),
        deliveries = NotificationKind.all.associateWith(systemStatus::deliveryOf),
        hiddenOnLockScreen = NotificationKind.all.filterTo(mutableSetOf(), systemStatus::isHiddenOnLockScreen),
    )

    private fun uiStateOf(stored: StoredNotificationSettings, system: SystemSnapshot) = NotificationSettingsUiState(
        isAppBlocked = system.isAppBlocked,
        kinds = NotificationKind.all.map { kind ->
            NotificationKindStatus(
                kind = kind,
                delivery = system.deliveries.getValue(kind),
                isHiddenOnLockScreenBySystem = kind in system.hiddenOnLockScreen,
            )
        },
        choices = choicesOf(stored)
    )

    private fun choicesOf(stored: StoredNotificationSettings): NotificationChoices = when (stored) {
        is StoredNotificationSettings.Loaded -> NotificationChoices.Loaded(NotificationKind.all.associateWith { choiceOf(stored.settings, it) })
        StoredNotificationSettings.Unreadable -> NotificationChoices.Unreadable
    }

    private fun choiceOf(settings: NotificationSettings, kind: NotificationKind) =
        NotificationChoice(soundSettingOf(settings, kind), settings.isShownOnLockScreen(kind))

    private fun soundSettingOf(settings: NotificationSettings, kind: NotificationKind): SoundSetting? = when (kind) {
        is NotificationKind.Alerting -> SoundSetting(kind, settings.hasSound(kind))
        is NotificationKind.Quiet -> null
    }

    private data class SystemSnapshot(
        val isAppBlocked: Boolean,
        val deliveries: Map<NotificationKind, SystemDelivery>,
        val hiddenOnLockScreen: Set<NotificationKind>,
    )
}
