package com.todokanai.composepracticenew.datasource

internal fun isSymlinkMode(mode: Int): Boolean = (mode and S_IFMT) == S_IFLNK

internal fun isDirectoryMode(mode: Int): Boolean = (mode and S_IFMT) == S_IFDIR

private const val S_IFMT = 0xF000

private const val S_IFLNK = 0xA000

private const val S_IFDIR = 0x4000
