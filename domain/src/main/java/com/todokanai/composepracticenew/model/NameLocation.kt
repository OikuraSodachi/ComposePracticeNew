package com.todokanai.composepracticenew.model

sealed interface NameLocation {
    /** 이름이 놓일 저장소를 정하는 경로 */
    val path: String

    data class NewIn(val folderPath: String) : NameLocation {
        override val path: String get() = folderPath
    }

    data class RenameOf(val itemPath: String) : NameLocation {
        override val path: String get() = itemPath
    }
}
