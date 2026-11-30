package com.todokanai.notificationids

/**
 * 프로세스마다 다시 정해지는 키(작업 인스턴스 ID 등)에 프로세스를 넘어서도 겹치지 않는 알림 id를 붙인다.
 * 키는 프로세스마다 다시 정해지지만 알림은 프로세스보다 오래 남으므로, 키를 알림 id로 그대로 쓰면 이전 프로세스가 남긴 알림을 덮어쓴다.
 * 지켜야 할 조건은 README의 지원 범위 절에 있다.
 * @param K 알림을 띄우는 주체의 키. 같은 주체는 늘 같은 값(equals·hashCode가 같은 값)으로 나타내야 한다 —
 *   키를 HashMap에 담으므로, 같은 주체를 equals가 다른 값(identity로 비교하는 키의 다른 인스턴스 등)으로 나타내면 새 id를 붙이고,
 *   담은 뒤 hashCode가 바뀐 키는 같은 id를 찾지 못하고 [release]로도 지워지지 않는다
 * @param activeIds 이 객체가 붙일 id와 겹치면 안 되는 값을 돌려주는 함수. 첫 [idFor]에서 한 번 불린다. 돌려줄 값은 README의 지원 범위 절에 있다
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
