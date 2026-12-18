package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.repository.StorageNameRules

internal object NoStorageNameRules : StorageNameRules {
    override fun violationsOf(fullName: String, location: String): Set<FileNameError> = emptySet()
}
