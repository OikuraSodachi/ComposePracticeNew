package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.NotificationKind

enum class SystemDelivery {
    ALLOWED,
    SILENCED,
    BLOCKED,
}

data class NotificationSettingsUiState(
    val isAppBlocked: Boolean,
    val kinds: List<NotificationKindSetting>,
) {
    val isUnreadable: Boolean get() = kinds.any { it.choice == null }
}

data class NotificationKindSetting(
    val kind: NotificationKind,
    val choice: NotificationChoice?,
    val delivery: SystemDelivery,
    val isHiddenOnLockScreenBySystem: Boolean,
)

data class NotificationChoice(val sound: SoundSetting?, val isShownOnLockScreen: Boolean)

data class SoundSetting(val kind: NotificationKind.Alerting, val isEnabled: Boolean)
