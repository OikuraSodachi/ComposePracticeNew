package com.todokanai.composepracticenew.datasource

import com.todokanai.composepracticenew.model.ConflictChoice
import com.todokanai.composepracticenew.model.WriteConflict
import com.todokanai.composepracticenew.repository.ArchivePasswordProvider
import com.todokanai.composepracticenew.repository.WriteConflictResolver

internal val UnexpectedConflictResolver = WriteConflictResolver { throw AssertionError("예상하지 못한 충돌: $it") }

internal val UnexpectedConflictAsk: (WriteConflict) -> ConflictChoice = { throw AssertionError("예상하지 못한 충돌: $it") }

internal fun unexpectedPasswordSession() = ArchivePasswordSession(ask = { throw AssertionError("예상하지 못한 비밀번호 질문") }, reportChecking = {})

internal val UnexpectedPasswordProvider = ArchivePasswordProvider { name, _ -> throw AssertionError("예상하지 못한 비밀번호 질문: $name") }
