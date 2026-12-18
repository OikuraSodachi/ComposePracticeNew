package com.todokanai.composepracticenew.service

import android.app.ForegroundServiceStartNotAllowedException
import android.content.Context
import android.content.Intent
import android.os.Build

internal fun IllegalStateException.isForegroundStartRefusal(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && this is ForegroundServiceStartNotAllowedException

internal fun Context.startForegroundServiceUnlessRefused(intent: Intent): Boolean =
    try {
        startForegroundService(intent)
        true
    } catch (e: IllegalStateException) {
        if (!e.isForegroundStartRefusal()) throw e
        false
    }
