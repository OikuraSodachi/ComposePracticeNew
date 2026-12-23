package com.todokanai.composepracticenew.tools

import android.content.Context
import android.content.Intent
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.todokanai.composepracticenew.model.FileLaunchResult
import com.todokanai.composepracticenew.repository.FileLauncher
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidFileLauncher @Inject constructor(
    @ApplicationContext private val context: Context
) : FileLauncher {

    override fun launch(path: String): FileLaunchResult {
        val file = File(path)
        val mimeType = mimeTypeOf(file) ?: return FileLaunchResult.UnknownType
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(FileProvider.getUriForFile(context, "${context.packageName}.provider", file), mimeType)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        return when (context.tryStartActivity(intent)) {
            ActivityStart.STARTED -> FileLaunchResult.Launched
            ActivityStart.NO_ACTIVITY -> FileLaunchResult.NoHandler
            ActivityStart.REFUSED -> FileLaunchResult.Refused
        }
    }

    private fun mimeTypeOf(file: File): String? =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
}
