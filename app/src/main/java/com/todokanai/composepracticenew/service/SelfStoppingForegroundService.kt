package com.todokanai.composepracticenew.service

import android.app.Notification
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.todokanai.composepracticenew.model.StoredNotificationSettings
import com.todokanai.composepracticenew.notification.AppNotificationFactory
import com.todokanai.composepracticenew.notification.NotificationPoster
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

abstract class SelfStoppingForegroundService : Service() {

    @Inject lateinit var notifications: AppNotificationFactory

    @Inject lateinit var poster: NotificationPoster

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var stopWatch: Job? = null

    final override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        stopWatch?.cancel()
        val settingsBeforeEntering = notifications.settings.value
        if (!enterForegroundUnlessRefused(intent)) {
            stopWatch = null
            stopSelf(startId)
            onStartRefused(intent)
            return START_NOT_STICKY
        }
        onForegroundEntered(intent)
        stopWatch = serviceScope.launch {
            val refresh = launch { refreshOnSettingsChange(intent, settingsBeforeEntering) }
            awaitStop()
            refresh.cancel()
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private suspend fun refreshOnSettingsChange(intent: Intent?, applied: StoredNotificationSettings?) {
        var posted = applied
        notifications.settings.collectLatest { current ->
            val notification = foregroundNotificationOf(intent)
            if (current != posted) {
                poster.postIfPermitted(tag = null, notificationId, notification)
                posted = current
            }
            poster.repostUntilVisibilityApplied(tag = null, notificationId, notification)
        }
    }

    private fun enterForegroundUnlessRefused(intent: Intent?): Boolean =
        try {
            ServiceCompat.startForeground(this, notificationId, foregroundNotificationOf(intent), foregroundStartType)
            true
        } catch (e: IllegalStateException) {
            if (!e.isForegroundStartRefusal()) throw e
            false
        }

    final override fun onTimeout(startId: Int, fgsType: Int) {
        stopSelf(startId)
        onTimeLimitReached()
    }

    protected abstract val notificationId: Int

    protected abstract val foregroundStartType: Int

    protected abstract fun foregroundNotificationOf(intent: Intent?): Notification

    protected open fun onForegroundEntered(intent: Intent?) {}

    protected abstract suspend fun awaitStop()

    protected open fun onTimeLimitReached() {}

    protected abstract fun onStartRefused(intent: Intent?)

    override fun onBind(intent: Intent): IBinder? = null

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
