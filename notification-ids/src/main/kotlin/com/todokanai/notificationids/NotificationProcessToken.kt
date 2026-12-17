package com.todokanai.notificationids

import java.util.UUID

/** 이 프로세스에서 만든 알림 intent인지 가리는 값. 쓰는 법은 notification-ids README의 쓰는 법 절. */
object NotificationProcessToken {

    val value: String = UUID.randomUUID().toString()

    fun isFromThisProcess(token: String?): Boolean = token == value
}
