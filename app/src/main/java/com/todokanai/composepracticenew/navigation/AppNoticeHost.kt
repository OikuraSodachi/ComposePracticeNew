package com.todokanai.composepracticenew.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.todokanai.composepracticenew.model.OperationNoticeKind
import com.todokanai.composepracticenew.ui.model.AppNotice
import com.todokanai.composepracticenew.ui.model.appNoticeTextOf

@Composable
fun AppNoticeHost(showNotices: suspend (suspend (AppNotice) -> Unit) -> Nothing) {
    val context = LocalContext.current
    // 키 없음 — 호스트가 살아 있는 동안 하나만 둔다. 모든 알림이 한 Snackbar 대기열을 함께 써 한 번에 하나만 보이도록
    val hostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    // 화면이 보이는 동안만 꺼낸다(#449) — 보이지 않는 Activity가 알림을 가져가지 않도록 / showSnackbar는 사라질 때까지 돌아오지 않으므로 다 보여 준 알림만 지운다
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            showNotices { notice ->
                hostState.showSnackbar(appNoticeTextOf(notice).resolve(context), duration = snackbarDurationOf(notice))
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(hostState = hostState)
    }
}

/**
 * 알림 [notice]를 보여 줄 시간을 정한다. 설정 실패, 원격 스토리지 저장·삭제 실패, 작업 실패는 원인을 읽을 수 있게 길게, 작업 완료와 원격 끊김·연결 실패는 확인만 하면 되므로 짧게 보인다.
 * @return Snackbar를 보여 줄 시간
 */
private fun snackbarDurationOf(notice: AppNotice): SnackbarDuration = when (notice) {
    is AppNotice.PreferenceFailed, is AppNotice.RemoteStorageWriteFailed -> SnackbarDuration.Long
    is AppNotice.Operation -> when (notice.notice.kind) {
        OperationNoticeKind.FAILURE -> SnackbarDuration.Long
        OperationNoticeKind.COMPLETION -> SnackbarDuration.Short
    }
    AppNotice.ConnectionLost, is AppNotice.ConnectFailed -> SnackbarDuration.Short
}
