package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError
import com.todokanai.composepracticenew.model.NameLocation

interface StorageNameRules {
    /** @param fullName 저장될 전체 이름(덧붙는 확장자 포함) */
    fun violationsOf(fullName: String, location: NameLocation): Set<FileNameError>
}
