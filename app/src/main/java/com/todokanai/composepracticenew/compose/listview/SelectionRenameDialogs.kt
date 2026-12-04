package com.todokanai.composepracticenew.compose.listview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import com.todokanai.composepracticenew.compose.dialog.RenameConflictDialog
import com.todokanai.composepracticenew.compose.dialog.RenameDialog
import com.todokanai.composepracticenew.ui.model.PendingRename

/**
 * 선택한 항목 하나의 이름 변경 다이얼로그와 그 덮어쓰기 확인을 렌더링한다. 로컬·원격 목록과 압축 파일 내용 보기가 항목 타입만 바꿔 함께 쓴다.
 * 대상은 선택에서만 구한다(#369) — 열림 플래그와 따로 두면 선택이 하나가 아니게 됐을 때 대상 없이 열린다.
 *
 * @param openId 다이얼로그를 연 회차의 id. 이름 변경 입력 상태를 회차마다 분리하는 키로 쓴다
 * @param selectedList 현재 선택된 항목 목록
 * @param isOpen 이름 변경 다이얼로그가 열렸는지
 * @param onDismiss 이름 변경 다이얼로그를 닫는 콜백
 * @param nameOf 항목의 지금 이름을 꺼내는 함수
 * @param isDirectoryOf 항목이 폴더인지 판별하는 함수 — 폴더가 아니면 확장자를 뺀 부분만 골라 둔다
 * @param rename 이름 변경 다이얼로그의 콜백 묶음
 * @param pendingRename 덮어쓰기 확인을 기다리는 이름 변경. null이면 확인 다이얼로그를 표시하지 않음
 */
@Composable
fun <T, I> SelectionRenameDialogs(
    openId: Long,
    selectedList: List<T>,
    isOpen: Boolean,
    onDismiss: () -> Unit,
    nameOf: (T) -> String,
    isDirectoryOf: (T) -> Boolean,
    rename: RenameActions<T, I>,
    pendingRename: PendingRename?,
) {
    // openId를 키로 — 연 회차마다 입력 상태(rememberSaveable)를 분리해, 화면 이동·프로세스 종료 때 저장된 이전 입력값이
    // 새로 연 다이얼로그에 복원되지 않게 한다. 회전 시에는 openId가 그대로라 입력값이 유지된다
    key(openId) {
        selectedList.singleOrNull()?.takeIf { isOpen }?.let { target ->
            RenameDialog(
                currentName = nameOf(target),
                isDirectory = isDirectoryOf(target),
                onConfirm = { name -> rename.onSubmitItem()?.let { rename.onRename(it, name) } },
                onDismiss = onDismiss,
                validate = { name -> rename.validate(target, name) }
            )
        }
    }
    pendingRename?.let { pending ->
        RenameConflictDialog(
            pending = pending,
            onConfirm = rename.onConfirmOverwrite,
            onDismiss = rename.onCancelOverwrite
        )
    }
}
