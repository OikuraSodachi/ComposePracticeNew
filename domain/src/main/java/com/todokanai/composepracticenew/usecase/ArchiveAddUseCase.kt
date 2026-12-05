package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.FileOperationType
import com.todokanai.composepracticenew.operation.FileOperationOrchestrator
import com.todokanai.composepracticenew.repository.ArchiveAddRepository
import com.todokanai.composepracticenew.repository.ArchiveModifiability

/** 로컬 파일·폴더를 기존 압축 파일 안의 폴더에 넣는 UseCase. */
class ArchiveAddUseCase(
    private val orchestrator: FileOperationOrchestrator,
    private val repository: ArchiveAddRepository,
    private val modifiability: ArchiveModifiability,
) {

    /** [archivePath]의 압축 파일이 항목을 넣을 수 있는 형식인지 판정한다. 내용 보기가 추가 메뉴를 보일지 정하는 데 쓴다. */
    fun canAddTo(archivePath: String): Boolean = modifiability.canModify(archivePath)

    /**
     * [sources]를 [archivePath] 압축 파일 안의 [folderNames] 폴더에 넣는다. 같은 이름의 항목과 암호화된 압축 파일의 비밀번호는 실행 중에 묻는다([ArchiveAddRepository.addFiles]).
     * @param sources 넣을 로컬 파일·폴더 경로. 비어 있지 않아야 한다
     * @param folderNames 압축 파일 루트부터 넣을 폴더까지의 폴더 이름들. 비었으면 루트
     * @param onRefresh 작업 완료 후 목록을 갱신하는 suspend 콜백
     */
    fun add(sources: Set<String>, archivePath: String, folderNames: List<String>, onRefresh: suspend () -> Unit) {
        // 빈 선택은 선택 상태가 꺼내 주지 않는다 — 여기 닿았다면 구현 오류다
        require(sources.isNotEmpty()) { "넣을 항목 없이 압축 파일에 추가할 수 없습니다" }
        orchestrator.launchAsking(FileOperationType.ARCHIVE_ADD, onRefresh) { onProgress, prompts ->
            repository.addFiles(sources, archivePath, folderNames, resolveConflict = prompts, askPassword = prompts, onProgress = onProgress)
        }
    }
}
