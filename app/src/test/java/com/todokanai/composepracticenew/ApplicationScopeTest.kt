package com.todokanai.composepracticenew

import com.todokanai.composepracticenew.di.CoroutineModule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.cancel
import org.junit.Assert.assertNull
import org.junit.Test

class ApplicationScopeTest {

    @Test
    fun `앱 scope에는 예외 처리기가 없다`() {
        val scope = CoroutineModule.provideApplicationScope()
        try {
            assertNull(scope.coroutineContext[CoroutineExceptionHandler])
        } finally {
            scope.cancel()
        }
    }
}
