package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.RemoteSession

/**
 * 구현은 전송마다 묶은 세션([RemoteSession])의 서버에 자기 연결을 열어 쓰고 끝나면 닫으므로, 화면의 연결이 끊겨도 전송한다.
 * 전송용 연결을 열지 못했거나 전송 중 끊기면 [IoResult.ConnectionLost]를 돌려준다.
 * 작업이 취소됐을 때 파일(업로드는 서버의 파일)의 처리는 [FileActionRepository]와 같다.
 */
interface RemoteFileTransferRepository {

    /**
     * 원격 항목 [items]를 차례로 [localDirPath] 아래 각자의 이름으로 다운로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 받은 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다). 로컬 파일을 열기 시작한 뒤 실패하면 그 파일을 남겨 두고, 그 전에 실패하면 만든 자리를 지우려 한다. 지우지 못하면 실패 원인을 [com.todokanai.composepracticenew.model.FailureReason.LeftoverNotRemoved]로 알린다.
     * 같은 이름의 로컬 항목은 [resolveConflict]에 묻고, 묻는 동안 원격 세션을 붙잡지 않는다.
     */
    suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: ProgressListener): IoResult<Unit>

    /**
     * 로컬 항목 [items]를 차례로 [remoteDirPath] 아래 각자의 이름으로 업로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 올린 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다).
     * 같은 이름의 원격 파일은 묻지 않고 덮어쓴다. 겹침은 호출부가 미리 판정한다(판정과 그 지원 범위는 [com.todokanai.composepracticenew.usecase.ConflictCheckUseCase]).
     */
    suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: ProgressListener): IoResult<Unit>
}
