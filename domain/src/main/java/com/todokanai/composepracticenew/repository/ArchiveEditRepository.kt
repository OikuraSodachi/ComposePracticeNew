package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.ArchiveEntrySelection
import com.todokanai.composepracticenew.model.ArchiveEntryTarget
import com.todokanai.composepracticenew.model.IoResult
import com.todokanai.composepracticenew.model.ProgressPhase

/**
 * 압축 파일 안의 기존 항목을 고친다. 압축 파일은 끝까지 쓴 사본으로 한 번에 교체해, 실패·취소하면 원래 압축 파일이 그대로 남는다.
 * 고칠 항목은 내용 보기가 읽은 목록의 키로 받고, 압축 파일의 목록이 그 목록과 다르면 아무것도 바꾸지 않고 [com.todokanai.composepracticenew.model.FailureReason.ArchiveChangedSinceViewed]로 실패한다.
 * 이름은 압축 파일 안의 이름 그대로(대소문자 구별) 비교한다.
 * 작업이 취소되면 onProgress가 CancellationException을 던진다. 구현은 그것을 잡아 결과로 바꾸지 않고, 쓰던 사본을 지운 뒤 전파한다.
 */
interface ArchiveEditRepository {

    /**
     * [target] 항목의 이름을 [newName]으로 바꾼다. 폴더면 그 아래 항목 전체의 위치가 함께 바뀐다. 압축된 내용은 그대로 옮겨 비밀번호를 묻지 않는다.
     * 같은 폴더에 [newName] 항목이 있으면 [overwrite]일 때만 바꾼다: 파일은 기존 파일을 지우고, 폴더는 두 폴더를 합치며 겹치는 파일은 기존 것을 지운다.
     * @param target 이름을 바꿀 항목. 압축 해제 위치 밖을 가리키는 경로 항목이 아니어야 한다
     * @param newName 새 이름
     * @param overwrite 같은 이름의 항목이 있을 때 덮어쓰거나 합치는지
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과. 이름이 같으면 압축 파일을 다시 쓰지 않고 성공한다. 고칠 수 없는 형식의 압축 파일이면 [com.todokanai.composepracticenew.model.FailureReason.ArchiveNotModifiable], [overwrite]가 아닌데 같은 이름이 있으면 [com.todokanai.composepracticenew.model.FailureReason.NameTaken],
     * 파일과 폴더가 같은 자리에 놓이게 되면 [com.todokanai.composepracticenew.model.FailureReason.KindConflict], 덮어쓰기·합치기에 링크가 끼면 [com.todokanai.composepracticenew.model.FailureReason.UnsupportedLink],
     * 고른 항목만 고칠 수 없으면 [com.todokanai.composepracticenew.model.FailureReason.ArchiveEntriesNotIsolable]로 압축 파일을 바꾸지 않고 실패한다
     */
    suspend fun rename(target: ArchiveEntryTarget, newName: String, overwrite: Boolean, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>

    /**
     * [selection]으로 고른 항목을 지운다. 폴더면 그 아래 항목 전체를, 링크면 링크 자신을 지운다. 압축 해제 위치 밖을 가리키는 경로 항목도 지울 수 있다.
     * 남은 항목의 압축된 내용은 그대로 옮겨 비밀번호를 묻지 않는다.
     * @param selection 지울 항목. 키가 하나 이상이어야 한다
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과. 고칠 수 없는 형식의 압축 파일이면 [com.todokanai.composepracticenew.model.FailureReason.ArchiveNotModifiable],
     * 고른 항목만 지울 수 없으면(고르지 않은 항목이 함께 지워지면) [com.todokanai.composepracticenew.model.FailureReason.ArchiveEntriesNotIsolable]로 압축 파일을 바꾸지 않고 실패한다
     */
    suspend fun delete(selection: ArchiveEntrySelection, onProgress: (ProgressPhase) -> Unit = {}): IoResult<Unit>

    /**
     * [selection]으로 고른 항목을 같은 압축 파일 안의 [destination] 폴더로 옮긴다. 폴더면 그 아래 항목 전체가, 링크면 링크 자신이 옮겨진다. 압축된 내용은 그대로 옮겨 비밀번호를 묻지 않는다.
     * 옮겨 갈 자리에 같은 이름의 항목이 있으면 [resolveConflict]로 묻는다: 폴더끼리는 묻지 않고 합치고, 파일끼리는 덮어쓰거나 건너뛰며, 파일과 폴더가 엇갈리면 건너뛰기만 할 수 있다.
     * 건너뛴 항목(폴더면 그 안쪽 전체)은 원래 자리에 남고, 그 위의 폴더 항목도 원래 자리에 남는다. 같은 이름 판정은 앞서 실행한 같은 압축 파일의 쓰기가 끝난 뒤의 압축 파일로 한다.
     * @param selection 옮길 항목. 키가 하나 이상이어야 하고, 압축 해제 위치 밖을 가리키는 경로 항목이 없어야 한다
     * @param destination 옮겨 갈 폴더의 이름들(루트부터, 비었으면 루트). 고른 항목이 있는 폴더와 다르고, 고른 폴더 자신이나 그 안쪽이 아니어야 한다
     * @param resolveConflict 같은 이름의 항목을 만났을 때 처리 방법을 묻는 통로
     * @param onProgress 진행 상태를 수신하는 콜백
     * @return 결과. 모두 건너뛰면 압축 파일을 다시 쓰지 않고 성공한다. 고칠 수 없는 형식의 압축 파일이면 [com.todokanai.composepracticenew.model.FailureReason.ArchiveNotModifiable],
     * 덮어쓰기·합치기에 링크가 끼면 [com.todokanai.composepracticenew.model.FailureReason.UnsupportedLink], 고른 항목만 옮길 수 없으면 [com.todokanai.composepracticenew.model.FailureReason.ArchiveEntriesNotIsolable]로 압축 파일을 바꾸지 않고 실패한다
     */
    suspend fun move(
        selection: ArchiveEntrySelection,
        destination: List<String>,
        resolveConflict: WriteConflictResolver,
        onProgress: (ProgressPhase) -> Unit = {},
    ): IoResult<Unit>
}
