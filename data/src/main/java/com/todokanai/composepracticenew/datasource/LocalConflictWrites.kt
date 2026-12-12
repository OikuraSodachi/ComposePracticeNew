package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.model.WriteConflictKind
import java.io.File
import java.io.OutputStream
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardOpenOption

/*
 * 먼저 "없을 때만 만들기"(CREATE_NEW·createDirectory, 확인과 생성이 한 번의 파일 시스템 동작)로 시도하고,
 * 파일 시스템이 이미 있다고 알릴 때만 묻는다 — 목록을 본 뒤 쓰기 전에 생긴 항목도 놓치지 않도록.
 * 이름이 같은지는 파일 시스템이 정하므로, 대소문자만 다른 이름을 같은 항목으로 다루는 볼륨에서도 그대로 맞다.
 * 확인한 뒤 쓰기 전에 다른 앱이 그 자리를 링크로 바꾸는 경우는 지원 범위 밖이다.
 * 사용자가 고른 목적지 폴더 자신은 확인하지 않는다 — 링크를 따라 들어와 고른 폴더일 수 있다.
 * 묻는 함수는 inline 람다로 받아, 일시 중단 함수(복사·이동·다운로드)와 라이브러리 콜백 안의 추출(일시 중단 불가)이 같은 규칙을 쓴다.
 */

internal sealed interface WriteSlot<out T> {

    data class Ready<T>(val value: T) : WriteSlot<T>

    data object Skipped : WriteSlot<Nothing>

    /** 묻지 않는다 — 링크 자리에 쓰면 링크가 가리키는 대상을 바꾸게 된다(#338). */
    data object Link : WriteSlot<Nothing>
}

internal inline fun <T, R> WriteSlot<T>.map(transform: (T) -> R): WriteSlot<R> = when (this) {
    is WriteSlot.Ready -> WriteSlot.Ready(transform(value))
    WriteSlot.Skipped -> WriteSlot.Skipped
    WriteSlot.Link -> WriteSlot.Link
}

internal inline fun createDirectoryResolving(dir: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> {
    try {
        Files.createDirectory(dir.toPath())
        return WriteSlot.Ready(Unit)
    } catch (e: FileAlreadyExistsException) {
        return resolveExisting(dir, sourceIsDirectory = true, ask)
    }
}

/** 압축 해제가 폴더를 다루는 규칙이다 — 이미 있는 폴더는 묻지 않고 합친다. */
internal inline fun mergeDirectoryResolving(dir: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> {
    try {
        Files.createDirectory(dir.toPath())
        return WriteSlot.Ready(Unit)
    } catch (e: FileAlreadyExistsException) {
        if (dir.entryKind == LocalEntryKind.DIRECTORY) return WriteSlot.Ready(Unit)
        return resolveExisting(dir, sourceIsDirectory = true, ask)
    }
}

/** 덮어쓰기는 지우고 다시 만들지 않고 한 번에 비우며 연다 — 지운 뒤 만들기 전에 생긴 항목과 다시 겹치지 않도록. */
internal inline fun openNewFileResolving(file: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<OutputStream> {
    try {
        return WriteSlot.Ready(Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE))
    } catch (e: FileAlreadyExistsException) {
        return resolveExisting(file, sourceIsDirectory = false, ask).map {
            Files.newOutputStream(file.toPath(), StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)
        }
    }
}

/** 덮어쓰기로 한 기존 파일은 여기서 비우지 않는다 — 언제 그 자리를 대신할지(rename으로 대신하기, 받기 시작한 뒤 열기)는 호출부가 정한다. */
internal inline fun reserveFileResolving(file: File, ask: (WriteConflict) -> ConflictChoice): WriteSlot<FileReservation> {
    try {
        Files.createFile(file.toPath())
        return WriteSlot.Ready(FileReservation.CREATED)
    } catch (e: FileAlreadyExistsException) {
        return resolveExisting(file, sourceIsDirectory = false, ask).map { FileReservation.EXISTING }
    }
}

internal enum class FileReservation {
    CREATED,

    EXISTING
}

internal inline fun resolveExisting(target: File, sourceIsDirectory: Boolean, ask: (WriteConflict) -> ConflictChoice): WriteSlot<Unit> {
    val kind = target.entryKind
    if (kind == LocalEntryKind.LINK) return WriteSlot.Link
    return if (ask(conflictOf(target, existingIsDirectory = kind == LocalEntryKind.DIRECTORY, sourceIsDirectory)) == ConflictChoice.PROCEED) WriteSlot.Ready(Unit) else WriteSlot.Skipped
}

internal fun conflictOf(target: File, existingIsDirectory: Boolean, sourceIsDirectory: Boolean): WriteConflict {
    val kind = when {
        existingIsDirectory != sourceIsDirectory -> WriteConflictKind.TYPE_MISMATCH
        sourceIsDirectory -> WriteConflictKind.FOLDER
        else -> WriteConflictKind.FILE
    }
    return WriteConflict(target.name, target.parent.orEmpty(), kind)
}
