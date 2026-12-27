package com.todokanai.composepracticenew.data.ftp

import com.todokanai.composepracticenew.model.TransferRateLimit

internal fun unlimitedThrottle() = TransferThrottle { TransferRateLimit.Unlimited }

internal fun unlimitedThrottles() = TransferThrottles(upload = unlimitedThrottle(), download = unlimitedThrottle())
