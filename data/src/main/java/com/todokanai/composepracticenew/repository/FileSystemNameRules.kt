package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation

class FileSystemNameRules(fileSystems: Set<NameRuleFileSystem>) : StorageNameRules {

    private val router = FileSystemRouter(fileSystems)

    override fun violationsOf(fullName: String, location: NameLocation): Set<FileNameError> =
        router.find(location.path)?.nameViolationsOf(fullName, location) ?: setOf(FileNameError.UNVERIFIABLE_LOCATION)
}
