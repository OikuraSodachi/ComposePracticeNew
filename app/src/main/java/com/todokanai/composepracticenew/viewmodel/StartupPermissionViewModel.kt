package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import com.todokanai.composepracticenew.usecase.AllFilesAccessUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class StartupPermissionViewModel @Inject constructor(
    private val allFilesAccessUseCase: AllFilesAccessUseCase
) : ViewModel() {

    fun onAllFilesAccessSettingsUnavailable() = allFilesAccessUseCase.reportSettingsUnavailable()
}
