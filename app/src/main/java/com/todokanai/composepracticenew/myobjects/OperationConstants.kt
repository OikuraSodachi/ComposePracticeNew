package com.todokanai.composepracticenew.myobjects

import android.content.Intent

object OperationConstants {

    const val CHANNEL_ID: String = "Todokanai_FileManager"

    const val EXTRA_ACTION_KEY: String = "com.todokanai.composepracticenew.EXTRA_ACTION_KEY"

    const val EXTRA_INSTANCE_ID: String = "com.todokanai.composepracticenew.EXTRA_INSTANCE_ID"

    const val EXTRA_PROCESS_TOKEN: String = "com.todokanai.composepracticenew.EXTRA_PROCESS_TOKEN"

    const val NOTIFICATION_LAUNCH_FLAGS: Int = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
}
