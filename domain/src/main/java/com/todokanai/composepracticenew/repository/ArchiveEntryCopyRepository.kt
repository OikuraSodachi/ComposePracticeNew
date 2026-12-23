package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ArchiveEntryKey
import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.IoResult

/**
 * 형식·비밀번호·분할 압축·충돌 처리는 압축 해제([FileActionRepository.unzipAction])와 같다.
 * 작업이 취소되면([ProgressListener]) 쓰다 만 파일을 지운다(이미 다 쓴 파일은 남긴다).
 */
interface ArchiveEntryCopyRepository {

    /**
     * [selection]의 항목을 [destPath] 안에, 고른 폴더 기준의 상대 위치로 푼다.
     * 암호화된 항목은 고른 항목 안에서 비밀번호를 확인한다 — 고른 항목에 암호화된 것이 없으면 묻지 않는다.
     * @return 결과. 항목을 고른 뒤 압축 파일의 항목 목록이 바뀌었으면 아무것도 풀지 않고 실패한다.
     * 풀 수 없는 경로·링크 항목은 건너뛰고 그 항목들을 담은 [IoResult.PartiallyFailed]
     */
    suspend fun extractEntries(
        selection: ArchiveEntrySelection<ArchiveEntryKey>,
        destPath: String,
        resolveConflict: WriteConflictResolver,
        askPassword: ArchivePasswordProvider,
        onProgress: ProgressListener = ProgressListener {}
    ): IoResult<Unit>
}
