package com.todokanai.composepracticenew.data.datastore

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement

class StoreScopeRule : TestRule {
    private val scopes = mutableListOf<CoroutineScope>()
    private val uncaught = mutableListOf<Throwable>()

    fun scopeFor(test: TestScope): CoroutineScope =
        CoroutineScope(SupervisorJob() + StandardTestDispatcher(test.testScheduler) + CoroutineExceptionHandler { _, e -> uncaught += e })
            .also { scopes += it }

    fun takeUncaught(): List<Throwable> = uncaught.toList().also { uncaught.clear() }

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            try {
                base.evaluate()
            } finally {
                scopes.forEach { it.cancel() }
            }
            uncaught.firstOrNull()?.let { throw AssertionError("소비자 코루틴에서 잡히지 않은 예외가 발생했습니다", it) }
        }
    }
}
