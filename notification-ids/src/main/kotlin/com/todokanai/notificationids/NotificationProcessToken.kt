package com.todokanai.notificationids

import java.util.UUID

/**
 * 알림 클릭 intent가 이 프로세스에서 만든 것인지 가려내는 값. 프로세스 안에서만 유효한 값을 담은 intent에 함께 담고, 받을 때 [isFromThisProcess]로 비교한다.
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
