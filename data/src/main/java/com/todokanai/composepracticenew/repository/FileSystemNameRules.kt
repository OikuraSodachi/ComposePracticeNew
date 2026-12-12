package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

class FileSystemNameRules(fileSystems: Set<NameRuleFileSystem>) : StorageNameRules {

    private val router = FileSystemRouter(fileSystems)

    // 처리할 파일 시스템이 없는 위치는 제약을 확인할 수 없다 — 확인하지 못한 이름을 유효로 보고하지 않도록 판정 불가를 위반으로 돌려준다
    override fun violationsOf(fullName: String, location: String): Set<FileNameError> =
        router.find(location)?.nameViolationsOf(fullName, location) ?: setOf(FileNameError.UNVERIFIABLE_LOCATION)
}
