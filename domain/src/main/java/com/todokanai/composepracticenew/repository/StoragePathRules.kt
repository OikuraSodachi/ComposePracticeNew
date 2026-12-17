package com.todokanai.composepracticenew.repository

interface StoragePathRules {
    /**
     * 루트이면 null을 반환한다.
     * 부모는 [path]보다 위의 경로여야 한다 — 호출부가 이 함수를 따라 루트(null)까지 올라간다.
     */
    fun getParentPath(path: String): String?
    fun displayNameOf(path: String): String
}
