package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.model.FileLaunchResult

interface FileLauncher {
    fun launch(path: String): FileLaunchResult
}
