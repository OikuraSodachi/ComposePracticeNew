package com.todokanai.composepracticenew.ui.model

import com.todokanai.composepracticenew.model.NotificationKind

enum class SystemDelivery {
    ALLOWED,
    SILENCED,
    BLOCKED,
}

data class NotificationSettingsUiState(
    val isAppBlocked: Boolean,
    val kinds: List<NotificationKindStatus>,
    val choices: Map<NotificationKind, NotificationChoice>?,
) {
    val isUnreadable: Boolean get() = choices == null
}

data class NotificationKindStatus(
    val kind: NotificationKind,
    val delivery: SystemDelivery,
    val isHiddenOnLockScreenBySystem: Boolean,
)

data class NotificationChoice(val sound: SoundSetting?, val isShownOnLockScreen: Boolean)

data class SoundSetting(val kind: NotificationKind.Alerting, val isEnabled: Boolean)
