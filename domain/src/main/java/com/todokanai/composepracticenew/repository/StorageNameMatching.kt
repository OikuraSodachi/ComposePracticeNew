package com.todokanai.composepracticenew.repository

/**
 * 저장소가 같은 항목으로 다룰 수 있는 이름끼리 같은 비교 값을 돌려주는 규칙.
 * 대소문자와 Unicode 정규형을 어떻게 다루는지는 저장소(파일 시스템)의 성질이므로 이름이 놓인 위치로 규칙을 고른다. 이름 충돌 판정은 이 값으로만 이름을 비교한다.
 * 규칙을 알 수 없는 저장소는 같은 항목이 될 수 있는 이름을 넓게 묶는다 — 같은 항목을 다른 이름으로 잘못 보면 확인 없이 덮어쓰므로.
 */
fun interface StorageNameMatching {
    fun matchKeyOf(name: String, location: String): String
}
