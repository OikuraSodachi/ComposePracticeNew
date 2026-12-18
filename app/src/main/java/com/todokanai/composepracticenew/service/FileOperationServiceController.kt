package com.todokanai.composepracticenew.service

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface FileOperationServiceController {
    fun start(requestId: Int): Boolean
}

@Singleton
class FileOperationServiceControllerImpl @Inject constructor(
    @ApplicationContext private val context: Context
) : FileOperationServiceController {

    override fun start(requestId: Int): Boolean {
        val intent = Intent(context, FileOperationForegroundService::class.java).apply {
            putExtra(FileOperationForegroundService.EXTRA_REQUEST_ID, requestId)
        }
        return context.startForegroundServiceUnlessRefused(intent)
    }
}
