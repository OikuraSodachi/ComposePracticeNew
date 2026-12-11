package com.todokanai.composepracticenew.tools

import android.content.Context
import com.todokanai.composepracticenew.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface NewFolderNameDefaults {
    val defaultNewFolderName: String
}

@Singleton
class ResourceOperationMessages @Inject constructor(
    @ApplicationContext private val context: Context
) : NewFolderNameDefaults {
    override val defaultNewFolderName: String get() = context.getString(R.string.default_new_folder_name)
}
