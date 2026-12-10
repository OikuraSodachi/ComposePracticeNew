package com.todokanai.composepracticenew.di

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/** 앱 생명주기 동안 유지되는 CoroutineScope과 ViewModel이 메인 스레드 밖에서 일할 디스패처를 제공한다. */
@Module
@InstallIn(SingletonComponent::class)
object CoroutineModule {

    /**
     * 앱 수명 동안의 scope. 자식이 실패해도 형제는 계속 돈다.
     * 잡히지 않은 예외를 받는 CoroutineExceptionHandler는 두지 않는다 — 작업 경계 밖에서 여기까지 온 예외는 구현 오류이고,
     * 어떤 상태를 건드리다 실패했는지 모르는 채 계속 실행하면 이후 결과가 틀어지므로 프로세스를 끝내 상태를 새로 만든다.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(): CoroutineScope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO
}
