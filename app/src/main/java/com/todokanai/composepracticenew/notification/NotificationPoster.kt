package com.todokanai.composepracticenew.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import javax.inject.Inject

class NotificationPoster @Inject constructor(@ApplicationContext private val context: Context) {

    private val manager = context.getSystemService(NotificationManager::class.java)

    /** 알림 권한이 없으면 아무것도 띄우지 않는다. 이미 떠 있는 알림의 갱신은 시스템이 버릴 수 있다. */
    fun postIfPermitted(tag: String?, id: Int, notification: Notification) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(context).notify(tag, id, notification)
    }

    /** 떠 있는 알림의 잠금화면 표시가 [notification]과 같아질 때까지 다시 띄운다. 알림이 떠 있지 않거나 권한이 없으면 끝낸다. */
    suspend fun repostUntilVisibilityApplied(tag: String?, id: Int, notification: Notification) {
        delay(REPOST_INTERVAL_MILLIS)
        while (isPermitted() && isShownWithOtherVisibility(tag, id, notification.visibility)) {
            postIfPermitted(tag, id, notification)
            delay(REPOST_INTERVAL_MILLIS)
        }
    }

    private fun isShownWithOtherVisibility(tag: String?, id: Int, visibility: Int): Boolean =
        manager.activeNotifications.any { it.tag == tag && it.id == id && it.notification.visibility != visibility }

    private fun isPermitted(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private companion object {
        const val REPOST_INTERVAL_MILLIS = 1_000L
    }
}
