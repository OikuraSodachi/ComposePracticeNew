package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.repository.StorageNameRules

class FileNameUseCase(private val storageNames: StorageNameRules) {

    fun validate(name: String, location: String, suffix: String = ""): Set<FileNameError> =
        CommonNameRules.violationsOf(name) + storageNames.violationsOf(name + suffix, location)
}
