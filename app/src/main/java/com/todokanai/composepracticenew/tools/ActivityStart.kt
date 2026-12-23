package com.todokanai.composepracticenew.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent

internal enum class ActivityStart {
    STARTED,
    NO_ACTIVITY,
    REFUSED,
}

internal fun Context.tryStartActivity(intent: Intent): ActivityStart = try {
    startActivity(intent)
    ActivityStart.STARTED
} catch (_: ActivityNotFoundException) {
    ActivityStart.NO_ACTIVITY
} catch (_: SecurityException) {
    ActivityStart.REFUSED
}
