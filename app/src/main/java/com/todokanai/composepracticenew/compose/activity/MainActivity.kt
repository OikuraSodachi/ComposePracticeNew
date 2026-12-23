package com.todokanai.composepracticenew.compose.activity

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModelStoreOwner
import com.todokanai.composepracticenew.navigation.AppNavHost
import com.todokanai.composepracticenew.ui.theme.ComposePracticeTheme
import com.todokanai.composepracticenew.viewmodel.ProgressDialogViewModel
import com.todokanai.composepracticenew.viewmodel.StartupPermissionViewModel
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val progressDialogViewModel: ProgressDialogViewModel by viewModels()
    private val startupPermissionViewModel: StartupPermissionViewModel by viewModels()
    private val permissions = StartupPermissionRequester(this) { startupPermissionViewModel.onAllFilesAccessSettingsUnavailable() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HomeScreen(viewModelStoreOwner = this, onExitApp = ::finishAndRemoveTask)
        }

        permissions.requestMissing()

        if (isNewLaunchIntent(hasSavedState = savedInstanceState != null, intentFlags = intent.flags)) {
            showProgressDialogOf(intent)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        showProgressDialogOf(intent)
    }

    private fun showProgressDialogOf(intent: Intent?) {
        val request = progressDialogRequestOf(intent) ?: return
        progressDialogViewModel.requestShowProgressDialog(request.operationTypeId, request.instanceId)
    }
}

@Composable
private fun HomeScreen(viewModelStoreOwner: ViewModelStoreOwner, onExitApp: () -> Unit) {
    ComposePracticeTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Box(modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)) {
                AppNavHost(viewModelStoreOwner = viewModelStoreOwner, onExitApp = onExitApp)
            }
        }
    }
}
