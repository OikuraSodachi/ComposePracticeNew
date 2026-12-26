package com.todokanai.composepracticenew.notification

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

class NotificationPoster @Inject constructor(@ApplicationContext private val context: Context) {

    /** 알림 권한이 없으면 아무것도 띄우지 않는다. */
    fun postIfPermitted(tag: String?, id: Int, notification: Notification) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        NotificationManagerCompat.from(context).notify(tag, id, notification)
    }
}
