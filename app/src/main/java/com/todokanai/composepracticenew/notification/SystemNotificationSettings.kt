package com.todokanai.composepracticenew.notification

import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.todokanai.composepracticenew.model.NotificationKind
import com.todokanai.composepracticenew.tools.ActivityStart
import com.todokanai.composepracticenew.tools.tryStartActivity

internal fun Context.openAppNotificationSettings(): Boolean = openFirst(appSettings())

internal fun Context.openNotificationSettingsOf(kind: NotificationKind): Boolean = openFirst(channelSettings(kind), appSettings())

private fun Context.openFirst(vararg intents: Intent): Boolean = intents.any { tryStartActivity(it) == ActivityStart.STARTED }

private fun Context.appSettings(): Intent =
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)

private fun Context.channelSettings(kind: NotificationKind): Intent =
    Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, channelIdOf(kind))
