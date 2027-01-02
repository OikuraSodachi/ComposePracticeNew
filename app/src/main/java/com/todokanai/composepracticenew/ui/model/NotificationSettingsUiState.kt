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
    val choices: NotificationChoices,
)

sealed interface NotificationChoices {
    data class Loaded(val byKind: Map<NotificationKind, NotificationChoice>) : NotificationChoices

    data object Unreadable : NotificationChoices
}

data class NotificationKindStatus(
    val kind: NotificationKind,
    val delivery: SystemDelivery,
    val isHiddenOnLockScreenBySystem: Boolean,
)

data class NotificationChoice(val sound: SoundSetting?, val isShownOnLockScreen: Boolean)

data class SoundSetting(val kind: NotificationKind.Alerting, val isEnabled: Boolean)
