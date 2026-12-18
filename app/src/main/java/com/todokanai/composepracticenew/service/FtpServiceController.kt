package com.todokanai.composepracticenew.service

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FtpServiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val protectionLoss: ConnectionProtectionLoss
) {

    fun start(serverLabel: String) {
        val intent = Intent(context, FtpForegroundService::class.java).apply {
            putExtra(FtpForegroundService.EXTRA_SERVER_LABEL, serverLabel)
        }
        if (!context.startForegroundServiceUnlessRefused(intent)) protectionLoss.handle()
    }
}
