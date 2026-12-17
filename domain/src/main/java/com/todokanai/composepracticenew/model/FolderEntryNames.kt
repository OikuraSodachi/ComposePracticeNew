package com.todokanai.composepracticenew.model

/**
 * @param folderLabel 읽기 시작한 폴더 이름부터 '/'로 이은 폴더의 표시용 경로. 표시 전용이며 경로로 쓰지 않는다
 * @param names 폴더 바로 안의 항목 이름
 */
data class FolderEntryNames(val folderLabel: String, val names: List<String>)
