package com.todokanai.composepracticenew.repository

import com.todokanai.composepracticenew.data.FileEntry
import com.todokanai.composepracticenew.model.FailureReason

data class ListedDirectory(val entries: List<FileEntry>, val unreadable: List<FailureReason>)
