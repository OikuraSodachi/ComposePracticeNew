package com.todokanai.composepracticenew.model

/** @param path 작업 대상 기준 상대 표시 경로. 저장소의 경로 규칙과 무관하게 이름들을 '/'로 잇는다. 표시 전용이며 저장소에 경로로 넘기지 않는다. 빈 문자열이면 작업 대상 자신이다. [reason]이 [FailureReason.ListingEntryFailure]면 항목이 아니라 그 항목이 나온 폴더의 경로다 */
data class FailedItem(val path: String, val reason: FailureReason?) {

    fun under(parentPath: String): FailedItem = copy(path = joinedPath(parentPath, path))

    private fun joinedPath(parentPath: String, childPath: String): String = when {
        childPath.isEmpty() -> parentPath
        parentPath.isEmpty() -> childPath
        else -> "$parentPath/$childPath"
    }
}
