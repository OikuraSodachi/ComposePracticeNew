package com.todokanai.notificationids

import java.util.UUID

/**
 * 알림 클릭 intent가 이 프로세스에서 만든 것인지 가려내는 값.
 * 프로세스 안에서만 유효한 값(작업 인스턴스 ID 등)은 프로세스마다 다시 정해지지만 알림과 그 intent는 프로세스보다 오래 남으므로,
 * 그런 값을 담은 intent에 이 값을 함께 담고 받을 때 비교해 이전 프로세스의 intent가 이 프로세스의 다른 대상을 가리키지 않게 한다.
 */
object NotificationProcessToken {

    /** 이 프로세스에서 처음 쓸 때 한 번 정하는 임의 값. 임의 UUID라 다른 프로세스의 값과 같을 확률은 무시할 수 있다. */
    val value: String = UUID.randomUUID().toString()

    /**
     * [token]이 이 프로세스에서 만든 intent의 값인지 판정한다.
     * @param token intent에 담긴 값. 없으면 null
     * @return 이 프로세스의 값이면 true
     */
    fun isFromThisProcess(token: String?): Boolean = token == value
}
