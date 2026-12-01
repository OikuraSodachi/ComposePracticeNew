package com.todokanai.notificationids

/**
 * 프로세스마다 다시 정해지는 키(작업 인스턴스 ID 등)에 프로세스를 넘어서도 겹치지 않는 알림 id를 붙인다.
 * 지켜야 할 조건은 README의 지원 범위 절에 있다.
 * @param K 알림을 띄우는 주체의 키. 같은 주체는 늘 같은 값(equals·hashCode가 같은 값)으로 나타낸다(README의 지원 범위 절)
 * @param activeIds 이 객체가 붙일 id와 겹치면 안 되는 값을 돌려주는 함수(호출 시점·돌려줄 값은 README의 지원 범위 절)
 */
class NotificationIds<K : Any>(private val activeIds: () -> Collection<Int>) {

    /** 키별로 붙인 알림 id. 그 키의 알림이 끝나면([release]) 지운다. */
    private val assigned = HashMap<K, Int>()

    /** 마지막으로 붙인 알림 id. null이면 아직 기준을 정하지 않았다. */
    private var last: Int? = null

    /**
     * [key]의 알림 id를 돌려준다. 처음이면 새 id를 붙인다.
     * @param key 알림을 띄우는 주체의 키
     * @return 그 키의 알림 id
     * @throws ArithmeticException 새 id가 Int 범위를 넘을 때(README의 지원 범위 절)
     */
    @Synchronized
    fun idFor(key: K): Int = assigned.getOrPut(key) {
        val next = Math.addExact(last ?: activeIds().maxOrNull() ?: 0, 1)
        last = next
        next
    }

    /**
     * [key]에 붙인 알림 id를 잊는다. 그 키의 알림을 더 띄우지 않을 때 부른다. 잊은 id는 다시 붙이지 않는다.
     * @param key 알림을 띄우는 주체의 키
     */
    @Synchronized
    fun release(key: K) {
        assigned.remove(key)
    }
}
