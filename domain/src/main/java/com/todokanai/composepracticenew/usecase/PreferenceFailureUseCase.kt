package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.PreferenceFailure
import com.todokanai.composepracticenew.repository.PreferenceFailureRepository

class PreferenceFailureUseCase(private val repo: PreferenceFailureRepository) : NoticeDelivery<PreferenceFailure> {
    override suspend fun deliver(show: suspend (PreferenceFailure) -> Unit): Nothing = repo.deliverOneByOne(show)
}
