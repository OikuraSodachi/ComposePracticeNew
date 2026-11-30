package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileHolderItem
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase
import com.todokanai.composepracticenew.model.RemoteSession

/**
 * 원격 스토리지와 로컬 파일시스템 사이의 파일 전송 계약.
 * 목적지는 디렉터리와 이름으로 받고, 그 안의 경로는 구현이 각 저장소의 경로 규칙으로 만든다.
 * 전송은 실행을 요청할 때 묶은 세션([RemoteSession])의 서버에서만 한다. 구현은 전송마다 그 서버에 자기 연결을 열어 쓰고 끝나면 닫으며,
 * 그 사이 다른 서버에 접속했거나 화면의 연결이 끊겼어도 고른 서버로 보낸다(#436).
 * 실패는 결과로 알린다. 전송용 연결을 열지 못했거나 전송 중 끊기면 [IoResult.ConnectionLost]를 돌려준다.
 * 작업이 취소되면 onProgress가 CancellationException을 던진다. 구현은 그것을 잡아 결과로 바꾸지 않고 전파한다(쓰다 만 파일의 정리는 `.claude/rules/local-tree.md`·`.claude/rules/ftp.md`).
 */
interface RemoteFileTransferRepository {

    /**
     * 원격 항목 [items]를 차례로 localDirPath 아래 각자의 이름으로 다운로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 받은 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다). 받다 실패한 로컬 파일은 남겨 둔다.
     * 같은 이름의 로컬 항목은 [resolveConflict]에 묻는다(`.claude/rules/write-conflicts.md`).
     * @param session 실행을 요청할 때 묶은 세션. 이 세션의 서버에서 받는다
     * @param items 다운로드할 원격 파일 또는 디렉터리 항목
     * @param localDirPath 저장할 로컬 디렉터리의 절대 경로
     * @param resolveConflict 같은 이름의 로컬 항목을 만났을 때 처리 방법을 묻는 통로
     * @param onProgress 전송 진행 상태를 수신하는 콜백
     * @return 전송 결과
     */
    suspend fun download(session: RemoteSession, items: List<FileHolderItem>, localDirPath: String, resolveConflict: WriteConflictResolver, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>

    /**
     * 로컬 항목 [items]를 차례로 remoteDirPath 아래 각자의 이름으로 업로드한다. 진행률은 모든 항목을 합쳐 보고한다.
     * 일부 파일이 실패해도 나머지를 끝까지 올린 뒤 실패한 파일을 모아 알린다(연결이 끊기면 멈춘다).
     * 같은 이름의 원격 파일은 묻지 않고 덮어쓴다 — 겹침은 호출부가 목록으로 판정한다(`.claude/rules/write-conflicts.md`).
     * @param session 실행을 요청할 때 묶은 세션. 이 세션의 서버로 올린다
     * @param items 업로드할 로컬 파일 또는 디렉터리 항목
     * @param remoteDirPath 저장할 원격 디렉터리의 절대 경로
     * @param onProgress 전송 진행 상태를 수신하는 콜백
     * @return 전송 결과
     */
    suspend fun upload(session: RemoteSession, items: List<FileHolderItem>, remoteDirPath: String, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>
}
