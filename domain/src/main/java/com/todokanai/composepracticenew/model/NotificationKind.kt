package com.todokanai.composepracticenew.model

sealed interface NotificationKind {
    enum class Alerting(val soundByDefault: Boolean) : NotificationKind {
        FINISHED(soundByDefault = true),
        NEEDS_ANSWER(soundByDefault = true),
        CONNECTION_LOST(soundByDefault = false),
    }

    enum class Quiet : NotificationKind {
        PROGRESS,
        CONNECTION,
    }

    companion object {
        val all: List<NotificationKind> = Alerting.entries + Quiet.entries
    }
}
