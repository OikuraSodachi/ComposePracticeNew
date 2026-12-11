package com.todokanai.composepracticenew.usecase

import com.todokanai.composepracticenew.model.ConflictAnswer
import com.todokanai.composepracticenew.model.OperationQuestion
import com.todokanai.composepracticenew.model.PasswordAnswer
import com.todokanai.composepracticenew.repository.OperationQuestionRepository
import kotlinx.coroutines.flow.StateFlow

class OperationQuestionUseCase(private val questions: OperationQuestionRepository) {

    val current: StateFlow<OperationQuestion?> get() = questions.current

    fun answerConflict(questionId: Long, answer: ConflictAnswer) = questions.answerConflict(questionId, answer)

    fun answerPassword(questionId: Long, answer: PasswordAnswer) = questions.answerPassword(questionId, answer)
}
