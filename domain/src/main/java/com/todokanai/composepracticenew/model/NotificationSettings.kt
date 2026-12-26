package com.todokanai.composepracticenew.model

data class NotificationSettings(
    private val chosenSound: Map<NotificationKind.Alerting, Boolean> = emptyMap(),
    private val chosenLockScreen: Map<NotificationKind, Boolean> = emptyMap(),
) {
    fun hasSound(kind: NotificationKind.Alerting): Boolean = chosenSound[kind] ?: kind.soundByDefault

    fun isShownOnLockScreen(kind: NotificationKind): Boolean = chosenLockScreen[kind] ?: true

    companion object {
        /** 저장된 설정을 읽지 못한 동안 쓴다. 사용자가 끈 소리와 잠금화면 표시가 켜지지 않도록 모두 끈다. */
        val Unreadable = NotificationSettings(
            chosenSound = NotificationKind.Alerting.entries.associateWith { false },
            chosenLockScreen = NotificationKind.all.associateWith { false },
        )
    }
}
