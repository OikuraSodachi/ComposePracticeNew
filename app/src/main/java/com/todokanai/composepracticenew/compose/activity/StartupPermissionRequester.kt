package com.todokanai.composepracticenew.compose.activity

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

internal class StartupPermissionRequester(private val activity: ComponentActivity) {

    private val notificationPermission =
        activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun requestMissing() {
        if (needsNotificationPermission()) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (!Environment.isExternalStorageManager()) openAllFilesAccessSettings()
    }

    private fun needsNotificationPermission(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(activity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    private fun openAllFilesAccessSettings() {
        activity.startActivity(Intent().apply {
            action = Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION
            data = Uri.fromParts("package", activity.packageName, null)
        })
    }
}
