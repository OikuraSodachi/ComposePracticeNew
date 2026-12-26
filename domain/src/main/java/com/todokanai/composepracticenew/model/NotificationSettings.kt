package com.todokanai.composepracticenew.model

data class NotificationSettings(
    private val chosenSound: Map<NotificationKind.Alerting, Boolean> = emptyMap(),
    private val chosenLockScreen: Map<NotificationKind, Boolean> = emptyMap(),
) {
    fun hasSound(kind: NotificationKind.Alerting): Boolean = chosenSound[kind] ?: kind.soundByDefault

    fun isShownOnLockScreen(kind: NotificationKind): Boolean = chosenLockScreen[kind] ?: true
}
