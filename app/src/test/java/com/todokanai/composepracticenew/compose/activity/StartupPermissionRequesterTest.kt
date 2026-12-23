package com.todokanai.composepracticenew.compose.activity

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowEnvironment

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class, shadows = [AllFilesAccessShadow::class])
class StartupPermissionRequesterTest {

    private val application: Application = RuntimeEnvironment.getApplication()
    private var unavailableCount = 0

    @Before
    fun setUp() {
        AllFilesAccessShadow.granted = false
        shadowOf(application).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        shadowOf(application).checkActivities(true)
    }

    @Test
    fun `앱별 설정 화면이 있으면 그 화면을 연다`() {
        addSettingsScreen(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, scheme = "package")
        addSettingsScreen(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

        assertEquals(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, requestedSettingsAction())
        assertEquals(0, unavailableCount)
    }

    @Test
    fun `앱별 설정 화면이 없으면 전체 목록 설정 화면을 연다`() {
        addSettingsScreen(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

        assertEquals(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, requestedSettingsAction())
        assertEquals(0, unavailableCount)
    }

    @Test
    fun `앱별 설정 화면이 시작을 거부하면 전체 목록 설정 화면을 연다`() {
        addSettingsScreen(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, scheme = "package")
        addSettingsScreen(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)

        assertEquals(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION, requestedSettingsAction(AppSettingsRefusedActivity::class.java))
        assertEquals(0, unavailableCount)
    }

    @Test
    fun `설정 화면이 하나도 없으면 크래시하지 않고 열 수 없음을 한 번 알린다`() {
        assertNull(requestedSettingsAction())
        assertEquals(1, unavailableCount)
    }

    @Test
    fun `권한이 이미 있으면 설정 화면을 열지도 알리지도 않는다`() {
        AllFilesAccessShadow.granted = true

        assertNull(requestedSettingsAction())
        assertEquals(0, unavailableCount)
    }

    private fun requestedSettingsAction(activityClass: Class<out ComponentActivity> = ComponentActivity::class.java): String? {
        val activity = Robolectric.buildActivity(activityClass).get()
        StartupPermissionRequester(activity) { unavailableCount++ }.requestMissing()
        return shadowOf(application).nextStartedActivity?.action
    }

    private fun addSettingsScreen(action: String, scheme: String? = null) {
        val screen = ComponentName("com.android.settings", action)
        val filter = IntentFilter(action).apply {
            addCategory(Intent.CATEGORY_DEFAULT)
            scheme?.let(::addDataScheme)
        }
        shadowOf(application.packageManager).run {
            addActivityIfNotPresent(screen)
            addIntentFilterForActivity(screen, filter)
        }
    }
}

class AppSettingsRefusedActivity : ComponentActivity() {
    override fun startActivity(intent: Intent) {
        if (intent.action == Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION) throw SecurityException("거부")
        super.startActivity(intent)
    }
}

@Implements(Environment::class)
class AllFilesAccessShadow : ShadowEnvironment() {
    companion object {
        var granted = false

        @JvmStatic
        @Implementation
        fun isExternalStorageManager(): Boolean = granted
    }
}
