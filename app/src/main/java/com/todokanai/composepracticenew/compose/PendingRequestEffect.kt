package com.todokanai.composepracticenew.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.filterNotNull

@Composable
fun <T : Any> PendingRequestEffect(
    request: StateFlow<T?>,
    minActiveState: Lifecycle.State,
    onHandled: (T) -> Unit,
    handle: (T) -> Unit,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentHandle by rememberUpdatedState(handle)
    val currentOnHandled by rememberUpdatedState(onHandled)
    LaunchedEffect(request, lifecycleOwner, minActiveState) {
        lifecycleOwner.repeatOnLifecycle(minActiveState) {
            request.filterNotNull().collect { pending ->
                currentHandle(pending)
                currentOnHandled(pending)
            }
        }
    }
}
