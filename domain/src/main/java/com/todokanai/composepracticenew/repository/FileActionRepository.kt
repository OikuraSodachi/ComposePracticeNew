package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ArchiveFormat
import com.todokanai.composepracticenew.model.ArchivePassword
import com.todokanai.composepracticenew.model.EntryName
import com.todokanai.composepracticenew.model.ExtractLayout
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.OnNameTaken
import com.todokanai.composepracticenew.model.UnzipTarget

/**
 * 작업이 취소되면([ProgressListener]) 쓰다 만 파일(압축은 만들던 아카이브)을 지우려 하고, 지우지 못하면 [com.todokanai.composepracticenew.model.NoticeMessage.Leftover]로 알린다. 이미 다 쓴 파일은 남긴다.
 * 취소한 뒤 입출력 실패나 연결 끊김으로 쓰기가 멈추면 쓰다 만 파일이 알림 없이 남을 수 있다.
 */
interface FileActionRepository {

    /**
     * 덮어쓰지 않는다: [parentPath] 아래에 [baseName] + [ArchiveFormat.extension] 이름이 이미 있으면 "name (1).zip"처럼 번호를 붙인 이름을 쓴다.
     * [format]이 [supportedArchiveFormats]에 없으면 아무것도 만들지 않고 실패한다.
     * [password]가 null이 아니면 모든 파일 항목을 AES-256으로 암호화하고, null이면 암호화하지 않은 아카이브를 만든다.
     */
    suspend fun compressAction(targetFiles: Set<String>, parentPath: String, baseName: EntryName, format: ArchiveFormat, password: ArchivePassword?, onProgress: ProgressListener): IoResult<Unit>

    fun supportedArchiveFormats(): Set<ArchiveFormat>

    /** [targetPath]는 [targetFiles] 항목의 부모(제자리)·항목 자신·그 안쪽 어느 것도 아니어야 한다 — 구현은 확인하지 않는다. */
    suspend fun copyAction(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit>

    /** 다른 항목이 이미 [newName]이면 [onNameTaken]이 [OnNameTaken.OVERWRITE]일 때만 바꾼다. 그때 파일은 파일을 교체하고 폴더는 폴더에 합친다(겹치는 항목은 교체하고 나머지는 유지). 파일과 폴더처럼 종류가 다르면 항상 실패한다. */
    suspend fun renameFile(targetFile: String, newName: EntryName, onNameTaken: OnNameTaken): IoResult<Unit>

    /** 한 항목이 실패해도 나머지를 계속 지운 뒤, 지우지 못한 항목을 각 대상 이름 아래 경로로 담아 한 번에([IoResult.PartiallyFailed]) 알린다. */
    suspend fun deleteFiles(targetFiles: Set<String>, onProgress: ProgressListener): IoResult<Unit>

    /** 이름이 겹치면 [resolveConflict]로 묻는다. 건너뛴 항목은 원래 자리에 남고, 합친 원본 폴더는 그 안의 항목을 모두 옮긴 뒤에만 지운다. [targetPath]는 [targetFiles] 항목의 부모(제자리)·항목 자신·그 안쪽 어느 것도 아니어야 한다 — 구현은 확인하지 않는다. */
    suspend fun moveFile(targetFiles: Set<String>, targetPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit>

    /**
     * 항목을 [layout]대로 놓는다. 폴더는 이미 있는 폴더에 묻지 않고 합치고, 그 밖의 겹침은 [resolveConflict]로 묻는다.
     * 암호화된 항목의 비밀번호는 [askPassword]로 받는다.
     * 볼륨 이름으로 드러나는 빠진 볼륨은 아카이브를 열 때 아무것도 풀기 전에 실패한다. 번호 분할(`.001`, `.002`, …)의 마지막 볼륨이 빠진 것은 이름으로 알 수 없어 손상된 아카이브로 실패한다(지원 범위 밖).
     */
    suspend fun unzipAction(target: UnzipTarget, destPath: String, layout: ExtractLayout, resolveConflict: WriteConflictResolver, askPassword: ArchivePasswordProvider, onProgress: ProgressListener): IoResult<Unit>

    /**
     * [paths]가 아카이브 하나로 묶이면 [unzipAction]이 열 경로를 돌려준다: 단일 아카이브, 또는 [paths]에 있는 같은 아카이브의 다른 볼륨들과 묶인 분할 압축의 시작 볼륨.
     * [unzipAction]이 풀 수 없는 경로(지원하지 않는 형식, 시작 볼륨이 [paths]에 없는 다른 볼륨)가 있거나, [paths]가 어느 아카이브로도 묶이지 않거나 여러 아카이브로 묶이면 null을 돌려준다.
     */
    fun extractionTargetOf(paths: Set<String>): String?

    suspend fun makeDirectory(parentPath: String, name: EntryName): IoResult<Unit>
}
