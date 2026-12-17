package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileNameError

interface StorageNameRules {
    /**
     * @param fullName 저장될 전체 이름(덧붙는 확장자 포함)
     * @param location 이름이 놓일 저장소의 경로 — 새 항목이면 만들 폴더, 이름 변경이면 그 항목 자신
     */
    fun violationsOf(fullName: String, location: String): Set<FileNameError>
}
