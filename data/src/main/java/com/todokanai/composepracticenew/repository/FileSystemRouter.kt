package com.todokanai.composepracticenew.repository

import android.util.Log
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.onSuccess

private const val TAG = "FileExplorerRepo"

internal class FileSystemRouter<T : PathHandlingFileSystem>(private val fileSystems: Set<T>) {

    fun resolve(path: String): T =
        checkNotNull(find(path)) { "No file system handles path: $path" }

    fun find(path: String): T? =
        fileSystems.firstOrNull { it.handles(path) }
}

internal suspend fun FileSystemRouter<out NavigableFileSystem>.listFiles(path: String): IoResult<ListedDirectory> {
    Log.d(TAG, "fileList 갱신 — path=$path")
    return resolve(path).listFiles(path).onSuccess {
        Log.d(TAG, "fileList 결과 — path=$path size=${it.entries.size} unreadable=${it.unreadableCount}")
    }
}
