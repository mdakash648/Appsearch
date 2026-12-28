package com.akash.appkhoji

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.akash.appkhoji.data.AppContainer
import com.akash.appkhoji.data.prefs.AppPrefsState
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.service.AppKhojiAccessibilityService
import com.akash.appkhoji.ui.diagnostics.DiagnosticsScreen
import com.akash.appkhoji.ui.home.HomeScreen
import com.akash.appkhoji.ui.home.HomeViewModel
import com.akash.appkhoji.ui.navigation.AppRoutes
import com.akash.appkhoji.ui.onboarding.OnboardingScreen
import com.akash.appkhoji.ui.theme.AppKhojiTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as AppKhojiApp).container

        setContent {
            AppKhojiTheme {
                AppKhojiNavHost(container = container)
            }
        }
    }
}

@Composable
private fun AppKhojiNavHost(container: AppContainer) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(container.appRepository),
    )

    val prefs by container.preferences.state.collectAsState(initial = AppPrefsState())
    val health by container.accessibilityStatusMonitor.health.collectAsState()
    val dumps by container.dumpRepository.dumps.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()

    var isIgnoringBattery by remember {
        mutableStateOf(container.accessibilityStatusMonitor.isIgnoringBatteryOptimizations())
    }
    var miuiPopupAllowed by remember {
        mutableStateOf(container.accessibilityStatusMonitor.checkMiuiBackgroundPopupBestEffort())
    }
    var miuiAutostartAllowed by remember {
        mutableStateOf(container.accessibilityStatusMonitor.checkMiuiAutostartBestEffort())
    }

    LaunchedEffect(Unit) {
        container.dumpRepository.refresh()
        homeViewModel.syncApps()
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                container.accessibilityStatusMonitor.refresh()
                isIgnoringBattery = container.accessibilityStatusMonitor.isIgnoringBatteryOptimizations()
                miuiPopupAllowed = container.accessibilityStatusMonitor.checkMiuiBackgroundPopupBestEffort()
                miuiAutostartAllowed = container.accessibilityStatusMonitor.checkMiuiAutostartBestEffort()
                homeViewModel.syncApps()
                scope.launch { container.dumpRepository.refresh() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val restrictedDone = prefs.restrictedSettingsConfirmed || health.isEnabledInSettings
    val popupDone = (miuiPopupAllowed == true) || prefs.backgroundPopupConfirmed
    val autostartDone = (miuiAutostartAllowed == true && isIgnoringBattery) ||
        prefs.autostartBatteryLockConfirmed
    val completedSteps = listOf(
        prefs.consentAccepted,
        restrictedDone,
        health.isFullyActive,
        popupDone,
        autostartDone,
    ).count { it }

    NavHost(
        navController = navController,
        startDestination = AppRoutes.HOME,
    ) {
        composable(AppRoutes.HOME) {
            HomeScreen(
                query = homeViewModel.query,
                uiState = homeState,
                health = health,
                completedSteps = completedSteps,
                totalSteps = 5,
                iconLoader = container.iconLoader,
                onQueryChange = homeViewModel::onQueryChange,
                onClearQuery = homeViewModel::clearQuery,
                onOpenApp = homeViewModel::launchApp,
                onWhereApp = { item ->
                    val service = AppKhojiAccessibilityService.activeInstance()
                    if (service != null) {
                        service.startFind(
                            request = FindRequest(
                                packageName = item.packageName,
                                activity = item.activity,
                                userSerial = item.userSerial,
                                appLabel = item.label,
                                savedLocations = item.locations,
                                gridRows = prefs.gridRows,
                                gridColumns = prefs.gridColumns,
                                drawerEnabled = prefs.drawerEnabled,
                            ),
                            onOpenFallback = {
                                scope.launch { container.appRepository.launchApp(item) }
                            },
                        )
                    } else {
                        navController.navigate(AppRoutes.ONBOARDING)
                    }
                },
                onSaveAliases = homeViewModel::saveAliases,
                onOpenOnboarding = { navController.navigate(AppRoutes.ONBOARDING) },
                onOpenDiagnostics = { navController.navigate(AppRoutes.DIAGNOSTICS) },
            )
        }

        composable(AppRoutes.ONBOARDING) {
            OnboardingScreen(
                prefs = prefs,
                health = health,
                isIgnoringBatteryOptimization = isIgnoringBattery,
                miuiPopupAllowedBestEffort = miuiPopupAllowed,
                miuiAutostartAllowedBestEffort = miuiAutostartAllowed,
                onBack = { navController.popBackStack() },
                onConsentChange = { scope.launch { container.preferences.setConsentAccepted(it) } },
                onRestrictedConfirmedChange = {
                    scope.launch { container.preferences.setRestrictedSettingsConfirmed(it) }
                },
                onBackgroundPopupConfirmedChange = {
                    scope.launch { container.preferences.setBackgroundPopupConfirmed(it) }
                },
                onAutostartConfirmedChange = {
                    scope.launch { container.preferences.setAutostartBatteryLockConfirmed(it) }
                },
                onOpenDiagnostics = {
                    navController.navigate(AppRoutes.DIAGNOSTICS) {
                        popUpTo(AppRoutes.HOME)
                    }
                },
            )
        }

        composable(AppRoutes.DIAGNOSTICS) {
            DiagnosticsScreen(
                health = health,
                overlayEnabled = prefs.diagnosticsOverlayEnabled,
                selectedTag = prefs.nextCaptureTag,
                dumps = dumps,
                dumpRepository = container.dumpRepository,
                onBack = { navController.popBackStack() },
                onOpenOnboarding = { navController.navigate(AppRoutes.ONBOARDING) },
                onOverlayToggle = {
                    scope.launch { container.preferences.setDiagnosticsOverlayEnabled(it) }
                },
                onTagSelected = {
                    scope.launch { container.preferences.setNextCaptureTag(it) }
                },
                onDeleteDump = { name ->
                    scope.launch { container.dumpRepository.deleteDump(name) }
                },
                onClearAll = {
                    scope.launch { container.dumpRepository.clearAll() }
                },
            )
        }
    }
}
