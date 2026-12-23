package com.todokanai.composepracticenew.tools

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContextWrapper
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class ActivityStartTest {

    @Test
    fun `시작하면 시작됨을 돌려준다`() {
        assertEquals(ActivityStart.STARTED, contextStarting {}.tryStartActivity(Intent()))
    }

    @Test
    fun `받는 화면이 없으면 화면 없음을 돌려준다`() {
        assertEquals(ActivityStart.NO_ACTIVITY, contextStarting { throw ActivityNotFoundException() }.tryStartActivity(Intent()))
    }

    @Test
    fun `시작이 거부되면 거부됨을 돌려준다`() {
        assertEquals(ActivityStart.REFUSED, contextStarting { throw SecurityException() }.tryStartActivity(Intent()))
    }

    private fun contextStarting(start: () -> Unit) = object : ContextWrapper(null) {
        override fun startActivity(intent: Intent) = start()
    }
}
