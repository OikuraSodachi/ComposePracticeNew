package com.todokanai.composepracticenew.datasource

import android.system.ErrnoException
import android.system.Os
import com.todokanai.composepracticenew.model.FailureReason
import java.io.File
import java.io.IOException

internal object LocalFileChecks {

    fun isSamePartition(a: File, b: File): Boolean =
        try {
            Os.stat(a.canonicalPath).st_dev == Os.stat(b.canonicalPath).st_dev
        } catch (e: ErrnoException) {
            false
        } catch (e: IOException) {
            false
        }

    fun checkDiskSpace(needed: Long, free: Long): FailureReason? =
        if (free < needed) FailureReason.NotEnoughSpace(needed, free) else null
}
