package com.todokanai.notificationids

/**
 * 프로세스마다 다시 정해지는 키(작업 인스턴스 ID 등)에 프로세스를 넘어서도 겹치지 않는 알림 id를 붙인다.
 * 키는 프로세스마다 다시 정해지지만 알림은 프로세스보다 오래 남으므로, 키를 알림 id로 그대로 쓰면 이전 프로세스가 남긴 알림을 덮어쓴다.
 * 그래서 처음 id를 붙일 때 알림함에 남은 알림 중 가장 큰 id를 기준으로 삼고 그 뒤부터 차례로 붙인다 — 이 프로세스의 id는 모두 기준보다 커서
 * 남은 알림과도, 서로도 겹치지 않는다. id는 알림함에 알림이 남아 있는 동안 키마다 하나씩 커지며, Int 범위를 넘기면 [idFor]가 예외를 던진다 —
 * 음수로 넘어가 이전 프로세스가 남긴 알림과 말없이 겹치지 않도록.
 * @param K 알림을 띄우는 주체의 키. 같은 주체는 늘 같은 값(equals·hashCode가 같은 값)으로 나타내야 한다 —
 *   키를 HashMap에 담으므로, 같은 주체를 equals가 다른 값(identity로 비교하는 키의 다른 인스턴스 등)으로 나타내면 새 id를 붙이고,
 *   담은 뒤 hashCode가 바뀐 키는 같은 id를 찾지 못하고 [release]로도 지워지지 않는다
 * @param activeIds 지금 알림함에 남아 있는 알림 중, 이 객체로 id를 붙이는 알림과 같은 용도(같은 태그들)의 알림 — 이전 프로세스가 남긴 것 포함 — 이
 *   쓰는 알림 id와 requestCode를 빠짐없이 돌려주는 함수. 이 객체가 아직 id를 붙이지 않은 첫 [idFor]에서 한 번만 불린다.
 *   requestCode는 PendingIntent에서 읽을 수 없으므로 알림 id에서 계산할 수 있는 값(알림 id 그대로 등)이어야 하며, 그렇지 않은 사용은 지원 범위 밖이다.
 *   하나라도 빠지면 새 id가 그 값과 겹쳐, 새 알림이 남은 알림을 덮어쓰거나 같은 requestCode의 PendingIntent가 남은 알림의 클릭 intent를 바꾼다.
 *   PendingIntent는 requestCode와 Intent(`Intent.filterEquals`로 비교)가 같으면 태그·용도와 상관없이 하나로 취급되고, 이 객체의 id는 끝없이 커져 미리 피할 범위가 없다.
 *   그래서 이 객체가 붙인 id를 requestCode로 쓰면서 같은 Intent로 다른 PendingIntent(다른 태그의 알림 등)를 만들면, 그 Intent를 구별되게 만들거나
 *   그 고정 requestCode를 이 함수가 늘 돌려주게 하거나, 0 이하 requestCode를 써서(이 함수가 0 이하 값을 돌려주지 않으면 이 객체의 id는 1 이상) 겹치지 않게 한다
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
     * @throws ArithmeticException 새 id가 Int 범위를 넘을 때. 이 객체가 붙인 id만 남아 있다면 알림이 남아 있는 동안 id를 약 2^31개 붙여야 닿으므로,
     *   닿았다면 [activeIds]가 이 객체가 붙이지 않은 큰 값을 돌려준 것이다 — 계약을 어겨 다른 알림의 값을 돌려줬거나,
     *   같은 용도의 다른 알림이 Int 범위 끝 근처의 id(고정값·hashCode 등)를 쓰는 경우(지원 범위 밖)다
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
