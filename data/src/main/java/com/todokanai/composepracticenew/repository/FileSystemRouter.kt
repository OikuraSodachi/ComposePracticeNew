package com.todokanai.composepracticenew.repository

import android.util.Log
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.onSuccess

private const val TAG = "FileExplorerRepo"

/** 주입된 파일 시스템 집합에만 의존하게 둔다 — 탐색 상태에 조회 방법으로 넘겨도 보유한 저장소의 생성 중 상태를 읽지 않도록. */
internal class FileSystemRouter<T : PathHandlingFileSystem>(private val fileSystems: Set<T>) {

    /** 화면마다 그 화면이 다루는 경로의 파일 시스템 집합을 주입하므로, 처리자가 없는 경로는 배선 오류다 — "읽을 수 없음·부모 없음"으로 덮으면 배선 오류가 틀린 원인으로 보이므로 실패시킨다. */
    fun resolve(path: String): T =
        checkNotNull(find(path)) { "No file system handles path: $path" }

    /** 처리자가 없음이 배선 오류가 아니라 입력에 따른 결과인 호출부가 쓴다. */
    fun find(path: String): T? =
        fileSystems.firstOrNull { it.handles(path) }
}

internal suspend fun FileSystemRouter<out NavigableFileSystem>.listFiles(path: String): IoResult<ListedDirectory> {
    Log.d(TAG, "fileList 갱신 — path=$path")
    return resolve(path).listFiles(path).onSuccess {
        Log.d(TAG, "fileList 결과 — path=$path size=${it.entries.size} unreadable=${it.unreadableCount}")
    }
}
