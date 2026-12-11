package com.todokanai.composepracticenew.application

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.todokanai.composepracticenew.R
import com.todokanai.composepracticenew.di.ApplicationScope
import com.todokanai.composepracticenew.myobjects.OperationConstants
import com.todokanai.composepracticenew.service.ConnectionServicePolicy
import com.todokanai.composepracticenew.service.FileOperationForegroundService
import com.todokanai.composepracticenew.service.FtpForegroundService
import com.todokanai.composepracticenew.service.FtpServiceController
import com.todokanai.composepracticenew.tools.LeftoverProgressNotifications
import com.todokanai.composepracticenew.ui.thumbnail.addThumbnailComponents
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class MyApplication : Application(), ImageLoaderFactory {

    @Inject lateinit var connectionServicePolicy: ConnectionServicePolicy
    @Inject lateinit var connectionServiceController: FtpServiceController
    @Inject @ApplicationScope lateinit var appScope: CoroutineScope
    @Inject lateinit var leftoverProgressNotifications: LeftoverProgressNotifications

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        // 이 프로세스의 작업이 아직 없는 지금 남아 있는 진행 알림은 죽은 프로세스의 것이므로 중단 알림으로 바꾼다(#300)
        leftoverProgressNotifications.interruptLeftoverProgress()
        observeRemoteConnection()
    }

    override fun newImageLoader(): ImageLoader =
        ImageLoader.Builder(this)
            .components { addThumbnailComponents() }
            .build()

    // 연결되거나 연결한 서버가 바뀔 때마다 연결 유지 서비스를 시작(알림의 서버 이름 갱신) — 어느 경로로 연결하든 서비스가 연결 상태를 따른다.
    // 멈춤은 서비스가 연결되지 않은 상태를 보고 스스로 한다(startForeground 전에 여기서 멈추면 앱이 종료된다)
    private fun observeRemoteConnection() {
        appScope.launch {
            connectionServicePolicy.startRequests
                .collect { serverName -> connectionServiceController.start(serverName) }
        }
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                FtpForegroundService.CHANNEL_ID,
                getString(R.string.ftp_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                FileOperationForegroundService.CHANNEL_ID,
                getString(R.string.file_operation_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.createNotificationChannel(
            NotificationChannel(
                OperationConstants.CHANNEL_ID,
                getString(R.string.file_manager_notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )
    }
}
