package com.todokanai.composepracticenew.viewmodel

import com.todokanai.composepracticenew.ui.model.FileHolderItem

interface SelectionEditor {
    fun startMultiSelect(first: FileHolderItem)

    fun add(item: FileHolderItem)

    fun remove(item: FileHolderItem)

    fun replaceSelection(items: List<FileHolderItem>)

    fun submit(): SubmittedSelection?

    fun submitSingle(): SubmittedItem?

    fun reset()
}
