package com.todokanai.composepracticenew.navigation

import android.app.Application
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OpenSettingsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var navController: NavHostController

    @Before
    fun setUp() {
        composeRule.setContent {
            navController = rememberNavController()
            NavHost(navController = navController, startDestination = NavDestinations.STORAGE) {
                composable(NavDestinations.STORAGE) {}
                navigation(startDestination = NavDestinations.FILE_LIST, route = NavDestinations.FILE_BROWSER_GRAPH) {
                    composable(NavDestinations.FILE_LIST) {}
                    composable(NavDestinations.SETTINGS) {}
                }
            }
        }
        composeRule.runOnIdle { navController.navigate(NavDestinations.FILE_LIST) }
        composeRule.waitForIdle()
    }

    @Test
    fun `설정에서 돌아오면 같은 목록 화면과 같은 그래프 상태가 남는다`() {
        val list = checkNotNull(navController.currentBackStackEntry)
        val graph = navController.getBackStackEntry(NavDestinations.FILE_BROWSER_GRAPH)

        composeRule.runOnIdle { navController.openSettings(list) }
        composeRule.waitForIdle()
        assertEquals(NavDestinations.SETTINGS, navController.currentDestination?.route)
        composeRule.runOnIdle { navController.popBackStack(NavDestinations.SETTINGS, true) }
        composeRule.waitForIdle()

        assertEquals(list.id, navController.currentBackStackEntry?.id)
        assertEquals(graph.id, navController.getBackStackEntry(NavDestinations.FILE_BROWSER_GRAPH).id)
    }

    @Test
    fun `연달아 눌러도 설정 화면은 하나만 쌓인다`() {
        val list = checkNotNull(navController.currentBackStackEntry)

        composeRule.runOnIdle {
            navController.openSettings(list)
            navController.openSettings(list)
        }
        composeRule.waitForIdle()
        composeRule.runOnIdle { navController.popBackStack() }

        assertEquals(NavDestinations.FILE_LIST, navController.currentDestination?.route)
    }

    @Test
    fun `원격 알림을 누르면 저장소 화면과 로컬 목록에서만 원격 화면으로 간다`() {
        assertTrue(canNavigateToRemoteFrom(NavDestinations.STORAGE))
        assertTrue(canNavigateToRemoteFrom(NavDestinations.FILE_LIST))
        assertFalse(canNavigateToRemoteFrom(NavDestinations.REMOTE_FILE_LIST))
        assertFalse(canNavigateToRemoteFrom(NavDestinations.ARCHIVE_VIEW))
        assertFalse(canNavigateToRemoteFrom(NavDestinations.SETTINGS))
    }
}
