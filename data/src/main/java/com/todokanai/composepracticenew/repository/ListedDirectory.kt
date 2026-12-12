package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.FileEntry

data class ListedDirectory(val entries: List<FileEntry>, val unreadableCount: Int)
