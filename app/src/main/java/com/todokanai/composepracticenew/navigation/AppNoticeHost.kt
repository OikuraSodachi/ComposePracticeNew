package com.todokanai.composepracticenew.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
    val currentContext by rememberUpdatedState(LocalContext.current)
    val hostState = remember { SnackbarHostState() }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner, showNotices) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            showNotices { notice ->
                hostState.showSnackbar(appNoticeTextOf(notice).resolve(currentContext), duration = snackbarDurationOf(notice))
            }
        }
    }
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        SnackbarHost(hostState = hostState)
    }
}

private fun snackbarDurationOf(notice: AppNotice): SnackbarDuration = when (notice) {
    is AppNotice.PreferenceFailed, is AppNotice.RemoteStorageWriteFailed, AppNotice.RemoteStorageListReset -> SnackbarDuration.Long
    is AppNotice.Operation -> when (notice.notice.kind) {
        OperationNoticeKind.FAILURE -> SnackbarDuration.Long
        OperationNoticeKind.COMPLETION -> SnackbarDuration.Short
    }
    AppNotice.ConnectionLost, is AppNotice.ConnectFailed -> SnackbarDuration.Short
}
