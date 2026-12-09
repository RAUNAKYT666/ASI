
package com.example.ui.navigation

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DeveloperBoard
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.AsiApplication
import com.example.apple.AppleAccountScreen
import com.example.app_library.AppLibraryScreen
import com.example.app_library.AppLibraryViewModel
import com.example.app_library.AppReportDetailScreen
import com.example.dashboard.DashboardScreen
import com.example.dashboard.DashboardViewModel
import com.example.data.AnalyzedAppRecord
import com.example.installer.IpaImportViewModel
import com.example.installer.IpaImporterScreen
import com.example.runtime.NativeRuntimeScreen
import com.example.runtime.NativeRuntimeViewModel
import com.example.settings.SettingsScreen
import com.example.settings.SettingsViewModel
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.ElectricBlueContainer
import com.example.ui.theme.GraphiteBase
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.TextSecondary

object AsiRoutes {
    const val DASHBOARD = "dashboard"
    const val IMPORTER = "importer"
    const val LIBRARY = "library"
    const val RUNTIME = "runtime"
    const val APPLE = "apple"
    const val SETTINGS = "settings"
    const val REPORT_DETAIL = "report_detail/{recordId}"

    fun reportDetail(recordId: Long): String = "report_detail/$recordId"
}

private enum class TopLevelTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD(
        route = AsiRoutes.DASHBOARD,
        label = "Dashboard",
        selectedIcon = Icons.Filled.Dashboard,
        unselectedIcon = Icons.Outlined.Dashboard,
        testTag = "nav_dashboard"
    ),
    IMPORTER(
        route = AsiRoutes.IMPORTER,
        label = "Inspector",
        selectedIcon = Icons.Filled.FileOpen,
        unselectedIcon = Icons.Outlined.FileOpen,
        testTag = "nav_inspector"
    ),
    LIBRARY(
        route = AsiRoutes.LIBRARY,
        label = "Library",
        selectedIcon = Icons.Filled.Layers,
        unselectedIcon = Icons.Outlined.Layers,
        testTag = "nav_library"
    ),
    RUNTIME(
        route = AsiRoutes.RUNTIME,
        label = "Runtime",
        selectedIcon = Icons.Filled.DeveloperBoard,
        unselectedIcon = Icons.Outlined.DeveloperBoard,
        testTag = "nav_runtime"
    ),
    APPLE(
        route = AsiRoutes.APPLE,
        label = "Apple",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_apple"
    ),
    SETTINGS(
        route = AsiRoutes.SETTINGS,
        label = "Settings",
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_settings"
    )
}

@Composable
fun AsiAppRoot(app: AsiApplication) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isDetailRoute =
        currentDestination?.route?.startsWith("report_detail") == true

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(
            app.telemetryProvider,
            app.repository
        )
    )

    val importViewModel: IpaImportViewModel = viewModel(
        factory = IpaImportViewModel.Factory(
            app.importManager,
            app.repository,
            app.settingsPreferences
        )
    )

    val libraryViewModel: AppLibraryViewModel = viewModel(
        factory = AppLibraryViewModel.Factory(app.repository)
    )

    val runtimeViewModel: NativeRuntimeViewModel = viewModel()

    val settingsViewModel: SettingsViewModel = viewModel(
        factory = SettingsViewModel.Factory(
            app.settingsPreferences,
            app.repository
        )
    )

    val navigateTab: (String) -> Unit = { targetRoute ->
        navController.navigate(targetRoute) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavigationRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBlack,
            contentWindowInsets = WindowInsets.safeDrawing,
            bottomBar = {
                if (!useNavigationRail && !isDetailRoute) {
                    NavigationBar(containerColor = GraphiteBase) {
                        TopLevelTab.entries.forEach { tab ->
                            val selected =
                                currentDestination?.hierarchy?.any {
                                    it.route == tab.route
                                } == true

                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) {
                                            tab.selectedIcon
                                        } else {
                                            tab.unselectedIcon
                                        },
                                        contentDescription = tab.label
                                    )
                                },
                                label = {
                                    Text(
                                        text = tab.label,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->

            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {

                if (useNavigationRail && !isDetailRoute) {
                    NavigationRail(containerColor = GraphiteBase) {
                        TopLevelTab.entries.forEach { tab ->
                            val selected =
                                currentDestination?.hierarchy?.any {
                                    it.route == tab.route
                                } == true

                            NavigationRailItem(
                                selected = selected,
                                onClick = { navigateTab(tab.route) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) {
                                            tab.selectedIcon
                                        } else {
                                            tab.unselectedIcon
                                        },
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricBlueBright,
                                    selectedTextColor = ElectricBlueBright,
                                    indicatorColor = ElectricBlueContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                NavHost(
                    navController = navController,
                    startDestination = AsiRoutes.DASHBOARD,
                    modifier = Modifier.weight(1f)
                ) {

                    composable(AsiRoutes.DASHBOARD) {
                        val state by dashboardViewModel.uiState
                            .collectAsStateWithLifecycle()

                        DashboardScreen(
                            uiState = state,
                            onNavigateToImporter = {
                                navigateTab(AsiRoutes.IMPORTER)
                            },
                            onNavigateToRuntime = {
                                navigateTab(AsiRoutes.RUNTIME)
                            },
                            onNavigateToLibrary = {
                                navigateTab(AsiRoutes.LIBRARY)
                            },
                            onOpenRecord = { id ->
                                navController.navigate(
                                    AsiRoutes.reportDetail(id)
                                )
                            },
                            onRefreshTelemetry =
                                dashboardViewModel::refreshTelemetry
                        )
                    }

                    composable(AsiRoutes.IMPORTER) {
                        val state by importViewModel.uiState
                            .collectAsStateWithLifecycle()

                        IpaImporterScreen(
                            uiState = state,
                            onSelectUri =
                                importViewModel::handleSelectedUri,
                            onSaveToLibrary =
                                importViewModel::saveCurrentReportToLibrary,
                            onOpenSavedReport = { id ->
                                navController.navigate(
                                    AsiRoutes.reportDetail(id)
                                )
                            },
                            onReset = importViewModel::reset
                        )
                    }

                    composable(AsiRoutes.LIBRARY) {
                        val state by libraryViewModel.uiState
                            .collectAsStateWithLifecycle()

                        AppLibraryScreen(
                            uiState = state,
                            onSearchChanged =
                                libraryViewModel::onSearchQueryChanged,
                            onFilterSelected =
                                libraryViewModel::onFilterSelected,
                            onOpenRecord = { id ->
                                navController.navigate(
                                    AsiRoutes.reportDetail(id)
                                )
                            },
                            onDeleteRecord =
                                libraryViewModel::deleteRecord,
                            onNavigateToImporter = {
                                navigateTab(AsiRoutes.IMPORTER)
                            }
                        )
                    }

                    composable(AsiRoutes.RUNTIME) {
                        val state by runtimeViewModel.runtimeState
                            .collectAsStateWithLifecycle()

                        NativeRuntimeScreen(
                            runtimeState = state,
                            onRecheckBridge =
                                runtimeViewModel::recheckBridge
                        )
                    }

                    composable(AsiRoutes.APPLE) {
                        AppleAccountScreen()
                    }

                    composable(AsiRoutes.SETTINGS) {
                        val state by settingsViewModel.settingsState
                            .collectAsStateWithLifecycle()

                        SettingsScreen(
                            settingsState = state,
                            onToggleAutoSave =
                                settingsViewModel::setAutoSave,
                            onToggleStrictZip =
                                settingsViewModel::setStrictZipValidation,
                            onToggleExtractIcons =
                                settingsViewModel::setExtractIcons,
                            onSelectMaxBufferMb =
                                settingsViewModel::setMaxBinaryReadMb,
                            onClearLibrary =
                                settingsViewModel::clearAllRecords
                        )
                    }

                    composable(
                        route = AsiRoutes.REPORT_DETAIL,
                        arguments = listOf(
                            navArgument("recordId") {
                                type = NavType.LongType
                            }
                        )
                    ) { entry ->

                        val recordId =
                            entry.arguments?.getLong("recordId") ?: -1L

                        var record by remember(recordId) {
                            mutableStateOf<AnalyzedAppRecord?>(null)
                        }

                        var recordLoaded by remember(recordId) {
                            mutableStateOf(false)
                        }

                        LaunchedEffect(recordId) {
                            libraryViewModel
                                .observeRecord(recordId)
                                .collect { loadedRecord ->
                                    record = loadedRecord
                                    recordLoaded = true
                                }
                        }

                        AppReportDetailScreen(
                            record = record,
                            isLoading = !recordLoaded,
                            onBack = {
                                navController.popBackStack()
                            },
                            onDelete = libraryViewModel::deleteRecord
                        )
                    }
                }
            }
        }
    }
}
