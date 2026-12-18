package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

class FileSystemNameRules(fileSystems: Set<NameRuleFileSystem>) : StorageNameRules {

    private val router = FileSystemRouter(fileSystems)

    override fun violationsOf(fullName: String, location: String): Set<FileNameError> =
        router.find(location)?.nameViolationsOf(fullName, location) ?: setOf(FileNameError.UNVERIFIABLE_LOCATION)
}
