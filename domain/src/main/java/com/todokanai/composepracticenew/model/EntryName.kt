package com.todokanai.composepracticenew.model

/**
 * 앱이 새로 쓰는 항목의 이름. 앱의 공통 이름 규칙을 지키므로 경로가 아니라 이름 하나다.
 * 저장소의 제약(길이 한도 등)을 지키는지는 보장하지 않는다. 저장소에 이미 있는 이름은 공통 규칙을 어길 수 있어 담지 않는다.
 */
@JvmInline
value class EntryName private constructor(val value: String) {

    companion object {
        /** @return [name]이 공통 규칙을 어기면 null */
        fun of(name: String): EntryName? = if (CommonNameRules.violationsOf(name).isEmpty()) EntryName(name) else null
    }
}
