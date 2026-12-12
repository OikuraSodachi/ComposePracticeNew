package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.IoResult

/**
 * 경로 종류별 파일 시스템 역할의 공통 계약: 어느 경로를 맡는지 판별한다.
 * 역할마다 구현은 Hilt `@IntoSet`으로 등록되며 순서가 보장되지 않으므로, 같은 역할 집합 안의 [handles]는 서로 배타적이어야 한다.
 * 역할은 쓰는 곳마다 나뉜다(#442) — 한 역할만 바꾸거나(로컬 목록을 SAF로 등) 가짜로 만들 때 다른 역할을 함께 구현하지 않도록.
 */
interface PathHandlingFileSystem {
    fun handles(path: String): Boolean
}

interface NavigableFileSystem : PathHandlingFileSystem {
    suspend fun listFiles(path: String): IoResult<ListedDirectory>

    suspend fun resolveNavigationPath(path: String): String?
}

interface PathRuleFileSystem : PathHandlingFileSystem {
    fun getParent(path: String): String?

    fun displayName(path: String): String
}

interface NameRuleFileSystem : PathHandlingFileSystem {
    /** [location]은 같은 종류 안에서도 볼륨마다 제약이 다를 때 고르는 데 쓴다. */
    fun nameViolationsOf(fullName: String, location: String): Set<FileNameError>
}

interface NameMatchFileSystem : PathHandlingFileSystem {
    /** [location]은 같은 종류 안에서도 볼륨마다 비교 규칙이 다를 때 고르는 데 쓴다. */
    fun nameMatchKeyOf(name: String, location: String): String
}
