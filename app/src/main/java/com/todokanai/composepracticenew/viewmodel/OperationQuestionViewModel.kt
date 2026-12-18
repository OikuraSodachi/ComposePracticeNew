package com.todokanai.composepracticenew.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.todokanai.composepracticenew.ui.model.ConflictAnswer
import com.todokanai.composepracticenew.ui.model.ConflictQuestion
import com.todokanai.composepracticenew.ui.model.OperationQuestion
import com.todokanai.composepracticenew.ui.model.PasswordAnswer
import com.todokanai.composepracticenew.ui.model.PasswordQuestion
import com.todokanai.composepracticenew.usecase.OperationQuestionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class OperationQuestionViewModel @Inject constructor(
    private val operationQuestionUseCase: OperationQuestionUseCase,
) : ViewModel() {

    val question: StateFlow<OperationQuestion?> = operationQuestionUseCase.current
        .map { current -> current?.let(OperationQuestion::from) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = operationQuestionUseCase.current.value?.let(OperationQuestion::from)
        )

    fun answerConflict(question: ConflictQuestion, answer: ConflictAnswer) = operationQuestionUseCase.answerConflict(question.id, answer.toDomain())

    fun answerPassword(question: PasswordQuestion, answer: PasswordAnswer) = operationQuestionUseCase.answerPassword(question.id, answer.toDomain())
}
