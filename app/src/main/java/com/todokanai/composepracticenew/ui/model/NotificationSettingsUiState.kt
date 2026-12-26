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
)

data class NotificationKindSetting(
    val kind: NotificationKind,
    val sound: SoundSetting?,
    val isShownOnLockScreen: Boolean,
    val delivery: SystemDelivery,
    val isHiddenOnLockScreenBySystem: Boolean,
)

data class SoundSetting(val kind: NotificationKind.Alerting, val isEnabled: Boolean)
