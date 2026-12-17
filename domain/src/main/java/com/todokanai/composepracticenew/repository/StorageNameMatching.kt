package com.todokanai.composepracticenew.repository

/**
 * 저장소가 같은 항목으로 다룰 수 있는 이름끼리 같은 비교 값을 돌려준다. 이름이 놓인 위치로 규칙을 고른다.
 * 규칙을 알 수 없는 저장소는 같은 항목이 될 수 있는 이름을 넓게 묶는다.
 */
fun interface StorageNameMatching {
    fun matchKeyOf(name: String, location: String): String
}
