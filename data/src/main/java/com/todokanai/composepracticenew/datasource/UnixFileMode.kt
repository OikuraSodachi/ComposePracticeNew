package com.todokanai.composepracticenew.datasource

internal fun isSymlinkMode(mode: Int): Boolean = (mode and S_IFMT) == S_IFLNK

private const val S_IFMT = 0xF000

private const val S_IFLNK = 0xA000
