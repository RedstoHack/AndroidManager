@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.androidmanager.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.androidmanager.R
import com.androidmanager.data.DeviceType
import com.androidmanager.data.Prefs
import com.androidmanager.data.SystemInfo
import com.androidmanager.service.ForceStopController
import com.androidmanager.ui.components.focusRing
import com.androidmanager.ui.icon.GearLogo
import com.androidmanager.ui.icon.LogoShape
import com.androidmanager.ui.screens.AnalysisScreen
import com.androidmanager.ui.screens.AppDetailsScreen
import com.androidmanager.ui.screens.AppsScreen
import com.androidmanager.ui.screens.CleanerScreen
import com.androidmanager.ui.screens.DashboardScreen
import com.androidmanager.ui.screens.IconStudioScreen
import com.androidmanager.ui.screens.SettingsScreen
import com.androidmanager.ui.screens.TasksScreen
import kotlinx.coroutines.launch

enum class Dest(val route: String, val label: Int, val icon: ImageVector) {
    HOME("home", R.string.nav_home, Icons.Filled.Home),
    TASKS("tasks", R.string.nav_tasks, Icons.Filled.Memory),
    CLEANER("cleaner", R.string.nav_cleaner, Icons.Filled.CleaningServices),
    APPS("apps", R.string.nav_apps, Icons.Filled.Apps),
    ANALYSIS("analysis", R.string.nav_analysis, Icons.Filled.Insights),
    SETTINGS("settings", R.string.nav_settings, Icons.Filled.Settings),
}

/** Show a short message from anywhere in the UI. */
val LocalSnackbar = staticCompositionLocalOf<(String) -> Unit> { {} }

/** True on tablets / TV (wide layouts, navigation rail). */
val LocalWide = staticCompositionLocalOf { false }

fun NavHostController.navigateTop(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    val nav = rememberNavController()
    val config = LocalConfiguration.current
    val deviceType = remember { SystemInfo.deviceType(context) }
    val wide = deviceType == DeviceType.TV || config.screenWidthDp >= 600
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val show: (String) -> Unit = remember { { msg -> scope.launch { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(msg) } } }
    val logo by Prefs.logo.collectAsStateWithLifecycle()

    // Result of a force-stop batch (accessibility automation)
    val fsResult by ForceStopController.result.collectAsStateWithLifecycle()
    val fsMsg = fsResult?.let { stringResource(R.string.force_stop_result, it.stopped, it.total) }
    LaunchedEffect(fsResult) {
        if (fsMsg != null) { show(fsMsg); ForceStopController.consumeResult() }
    }

    CompositionLocalProvider(LocalSnackbar provides show, LocalWide provides wide) {
        Row(Modifier.fillMaxSize()) {
            if (wide) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    header = {
                        Spacer(Modifier.height(8.dp))
                        GearLogo(logo, Modifier.size(48.dp), LogoShape.SQUIRCLE)
                        Spacer(Modifier.height(8.dp))
                    }
                ) {
                    Dest.entries.forEach { d ->
                        NavigationRailItem(
                            selected = route == d.route,
                            onClick = { nav.navigateTop(d.route) },
                            icon = { Icon(d.icon, null) },
                            label = { Text(stringResource(d.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.padding(vertical = 2.dp).focusRing(RoundedCornerShape(16.dp)),
                        )
                    }
                }
            }
            Scaffold(
                modifier = Modifier.weight(1f),
                snackbarHost = { SnackbarHost(snackbar) },
                bottomBar = {
                    if (!wide && route in Dest.entries.filter { it != Dest.SETTINGS }.map { it.route }) {
                        NavigationBar {
                            Dest.entries.filter { it != Dest.SETTINGS }.forEach { d ->
                                NavigationBarItem(
                                    selected = route == d.route,
                                    onClick = { nav.navigateTop(d.route) },
                                    icon = { Icon(d.icon, null) },
                                    label = { Text(stringResource(d.label), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Box(Modifier.padding(padding).fillMaxSize()) {
                    NavHost(nav, startDestination = Dest.HOME.route) {
                        composable(Dest.HOME.route) { DashboardScreen(nav) }
                        composable(Dest.TASKS.route) { TasksScreen(nav) }
                        composable(Dest.CLEANER.route) { CleanerScreen() }
                        composable(Dest.APPS.route) { AppsScreen(nav) }
                        composable(Dest.ANALYSIS.route) { AnalysisScreen() }
                        composable(Dest.SETTINGS.route) { SettingsScreen(nav) }
                        composable("icon_studio") { IconStudioScreen(nav) }
                        composable(
                            "app/{pkg}",
                            arguments = listOf(navArgument("pkg") { type = NavType.StringType })
                        ) { entry ->
                            AppDetailsScreen(entry.arguments?.getString("pkg").orEmpty(), nav)
                        }
                    }
                }
            }
        }
    }
}
