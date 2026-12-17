package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.RemoteSession

/**
 * 구현은 전송마다 묶은 세션([RemoteSession])의 서버에 자기 연결을 열어 쓰고 끝나면 닫으므로, 화면의 연결이 끊겨도 전송한다.
 * 전송용 연결을 열지 못했거나 전송 중 끊기면 [IoResult.ConnectionLost]를 돌려준다.
 * 작업이 취소되면 onProgress가 CancellationException을 던진다. 구현은 그것을 잡아 결과로 바꾸지 않고, 쓰다 만 파일을 지운 뒤 전파한다(이미 다 보낸 파일은 남긴다).
 */
interface RemoteFileTransferRepository {

    /**
     * 원격 항목 [items]를 차례로 [localDirPath] 아래 각자의 이름으로 다운로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 받은 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다). 데이터를 받기 시작한 뒤 실패한 로컬 파일은 남겨 두고, 받기 전에 실패하면 만든 자리를 지운다.
     * 같은 이름의 로컬 항목은 [resolveConflict]에 묻고, 묻는 동안 원격 세션을 붙잡지 않는다.
     * @param localDirPath 저장할 로컬 디렉터리의 절대 경로
     */
    suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>

    /**
     * 로컬 항목 [items]를 차례로 [remoteDirPath] 아래 각자의 이름으로 업로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 올린 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다).
     * 같은 이름의 원격 파일은 묻지 않고 덮어쓴다. 겹침은 호출부가 미리 판정한다(판정과 그 지원 범위는 [com.todokanai.composepracticenew.usecase.ConflictCheckUseCase]).
     * @param remoteDirPath 저장할 원격 디렉터리의 절대 경로
     */
    suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>
}
