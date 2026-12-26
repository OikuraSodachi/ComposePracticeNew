package com.todokanai.composepracticenew.model

sealed interface NotificationKind {
    /** 저장에 쓰는 값이라 바꾸지 않는다. 종류끼리 겹치지 않는다. */
    val id: String

    enum class Alerting(override val id: String, val soundByDefault: Boolean) : NotificationKind {
        FINISHED("finished", soundByDefault = true),
        NEEDS_ANSWER("needs_answer", soundByDefault = true),
        CONNECTION_LOST("connection_lost", soundByDefault = false),
    }

    enum class Quiet(override val id: String) : NotificationKind {
        PROGRESS("progress"),
        CONNECTION("connection"),
    }

    companion object {
        val all: List<NotificationKind> = Alerting.entries + Quiet.entries
    }
}
