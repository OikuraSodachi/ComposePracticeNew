package com.todokanai.composepracticenew.model

/** [destinationPath]는 판정에 쓴 목록의 경로다. 실행은 이 경로에 한다 — 판정한 폴더와 실행하는 폴더가 달라지지 않도록. */
data class UploadConflicts<T>(val destinationPath: String, val conflicts: List<T>, val collisions: List<NameCollision>)

/**
 * 같은 폴더에 함께 올라가는 이름 중 목적지 저장소가 같은 항목으로 다룰 수 있는 이름 묶음.
 * @param folderLabel 이름들이 놓일 폴더의 표시용 경로(올리는 폴더 이름부터). 처음 선택한 항목끼리면 null
 * @param names 같은 항목이 될 수 있는 이름(두 개 이상, 올리는 순서)
 */
data class NameCollision(val folderLabel: String?, val names: List<String>)
