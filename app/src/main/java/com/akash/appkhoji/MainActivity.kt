package com.akash.appkhoji

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.akash.appkhoji.data.AppContainer
import com.akash.appkhoji.data.prefs.AppPrefsState
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.service.AppKhojiAccessibilityService
import com.akash.appkhoji.ui.apps.AllAppsScreen
import com.akash.appkhoji.ui.diagnostics.DiagnosticsScreen
import com.akash.appkhoji.ui.editor.LocationEditorScreen
import com.akash.appkhoji.ui.home.HomeScreen
import com.akash.appkhoji.ui.home.HomeViewModel
import com.akash.appkhoji.ui.importexport.ImportExportScreen
import com.akash.appkhoji.ui.navigation.AppRoutes
import com.akash.appkhoji.ui.onboarding.OnboardingScreen
import com.akash.appkhoji.ui.scan.ScanReviewScreen
import com.akash.appkhoji.ui.settings.SettingsScreen
import com.akash.appkhoji.ui.theme.AppKhojiTheme
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as AppKhojiApp).container

        setContent {
            val prefs by container.preferences.state.collectAsState(initial = AppPrefsState())
            val localizedContext = rememberLocalizedContext(this, prefs.languageTag)
            CompositionLocalProvider(LocalContext provides localizedContext) {
                AppKhojiTheme {
                    AppKhojiNavHost(container = container, prefs = prefs)
                }
            }
        }
    }
}

@Composable
private fun rememberLocalizedContext(base: Context, languageTag: String): Context {
    return remember(base, languageTag) {
        if (languageTag == "system") {
            base
        } else {
            val locale = Locale.forLanguageTag(languageTag)
            val config = Configuration(base.resources.configuration)
            config.setLocale(locale)
            base.createConfigurationContext(config)
        }
    }
}

@Composable
private fun AppKhojiNavHost(container: AppContainer, prefs: AppPrefsState) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current

    val homeViewModel: HomeViewModel = viewModel(
        factory = HomeViewModel.Factory(container.appRepository),
    )

    val health by container.accessibilityStatusMonitor.health.collectAsState()
    val dumps by container.dumpRepository.dumps.collectAsState()
    val homeState by homeViewModel.uiState.collectAsState()
    val allItems by container.appRepository.searchItems.collectAsState(initial = emptyList())
    val allLocations by container.appRepository.locations.collectAsState(initial = emptyList())
    val isScanning by AppKhojiAccessibilityService.isScanning.collectAsState()
    val scanReview by AppKhojiAccessibilityService.lastScanReview.collectAsState()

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
                        val twins = allItems.filter {
                            it.packageName == item.packageName && it.userSerial != item.userSerial
                        }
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
                                isDualApp = item.isDualApp,
                                hasDualTwin = twins.isNotEmpty(),
                                twinLocations = twins.flatMap { it.locations },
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
                onOpenScan = { navController.navigate(AppRoutes.SCAN) },
                onOpenAllApps = { navController.navigate(AppRoutes.ALL_APPS) },
                onOpenEditor = { navController.navigate("${AppRoutes.EDITOR}?appKey=") },
                onOpenImportExport = { navController.navigate(AppRoutes.IMPORT_EXPORT) },
                onOpenSettings = { navController.navigate(AppRoutes.SETTINGS) },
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
                    navController.navigate(AppRoutes.DIAGNOSTICS) { popUpTo(AppRoutes.HOME) }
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
                onOverlayToggle = { scope.launch { container.preferences.setDiagnosticsOverlayEnabled(it) } },
                onTagSelected = { scope.launch { container.preferences.setNextCaptureTag(it) } },
                onDeleteDump = { name -> scope.launch { container.dumpRepository.deleteDump(name) } },
                onClearAll = { scope.launch { container.dumpRepository.clearAll() } },
            )
        }

        composable(AppRoutes.SCAN) {
            ScanReviewScreen(
                health = health,
                isScanning = isScanning,
                reviewResult = scanReview,
                onBack = { navController.popBackStack() },
                onOpenOnboarding = { navController.navigate(AppRoutes.ONBOARDING) },
                onStartScan = {
                    val service = AppKhojiAccessibilityService.activeInstance()
                    if (service != null) {
                        service.startAutoScan(
                            gridRows = prefs.gridRows,
                            gridColumns = prefs.gridColumns,
                            onComplete = { review ->
                                if (!review.cancelled && review.found.isNotEmpty()) {
                                    Toast.makeText(context, R.string.scan_saved_toast, Toast.LENGTH_SHORT).show()
                                }
                                val backIntent = Intent(context, MainActivity::class.java).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                }
                                val _ = runCatching { context.startActivity(backIntent) }
                            },
                        )
                    } else {
                        navController.navigate(AppRoutes.ONBOARDING)
                    }
                },
                onCancelScan = {
                    AppKhojiAccessibilityService.activeInstance()?.cancelActiveOperation("user_ui")
                },
                onApplyScan = { review ->
                    scope.launch {
                        container.appRepository.applyScanReview(review)
                        Toast.makeText(context, R.string.scan_saved_toast, Toast.LENGTH_SHORT).show()
                    }
                },
            )
        }

        composable(AppRoutes.ALL_APPS) {
            AllAppsScreen(
                apps = allItems,
                iconLoader = container.iconLoader,
                onBack = { navController.popBackStack() },
                onEditApp = { item ->
                    val encoded = URLEncoder.encode(item.uniqueKey, "UTF-8")
                    navController.navigate("${AppRoutes.EDITOR}?appKey=$encoded")
                },
            )
        }

        composable(
            route = "${AppRoutes.EDITOR}?appKey={appKey}",
            arguments = listOf(navArgument("appKey") { type = NavType.StringType; defaultValue = "" }),
        ) { entry ->
            val rawKey = entry.arguments?.getString("appKey").orEmpty()
            val decodedKey = runCatching { URLDecoder.decode(rawKey, "UTF-8") }.getOrDefault(rawKey)
                .takeIf { it.isNotBlank() }
            LocationEditorScreen(
                apps = allItems,
                initialAppKey = decodedKey,
                gridRows = prefs.gridRows,
                gridColumns = prefs.gridColumns,
                onBack = { navController.popBackStack() },
                onSave = { loc ->
                    scope.launch {
                        container.appRepository.saveManualLocation(loc)
                        Toast.makeText(context, R.string.editor_saved_toast, Toast.LENGTH_SHORT).show()
                    }
                },
                onDelete = { id -> scope.launch { container.appRepository.deleteLocation(id) } },
            )
        }

        composable(AppRoutes.IMPORT_EXPORT) {
            var entities by remember { mutableStateOf(emptyList<com.akash.appkhoji.data.db.InstalledAppEntity>()) }
            LaunchedEffect(allItems) { entities = container.appRepository.getAllEntities() }
            ImportExportScreen(
                apps = entities,
                locations = allLocations,
                gridRows = prefs.gridRows,
                gridColumns = prefs.gridColumns,
                onBack = { navController.popBackStack() },
                onCommitImport = { locs, mode ->
                    scope.launch { container.appRepository.commitImport(locs, mode) }
                },
            )
        }

        composable(AppRoutes.SETTINGS) {
            SettingsScreen(
                versionName = BuildConfig.VERSION_NAME,
                prefs = prefs,
                onBack = { navController.popBackStack() },
                onBubbleToggle = { scope.launch { container.preferences.setBubbleEnabled(it) } },
                onSwipeSpeedChange = { scope.launch { container.preferences.setSwipeSpeedMs(it) } },
                onHighlightDurationChange = {
                    scope.launch { container.preferences.setHighlightDurationSeconds(it) }
                },
                onGridChange = { r, c, d ->
                    scope.launch { container.preferences.setGridSettings(r, c, d) }
                },
                onLanguageChange = { scope.launch { container.preferences.setLanguageTag(it) } },
                onClearLocations = {
                    scope.launch {
                        container.appRepository.clearLocations()
                        Toast.makeText(context, R.string.settings_cleared_toast, Toast.LENGTH_SHORT).show()
                    }
                },
                onClearAllData = {
                    scope.launch {
                        container.appRepository.clearAllLocationsAndReset()
                        container.preferences.clearAll()
                        Toast.makeText(context, R.string.settings_cleared_toast, Toast.LENGTH_SHORT).show()
                    }
                },
                onOpenOnboarding = { navController.navigate(AppRoutes.ONBOARDING) },
                onOpenDiagnostics = { navController.navigate(AppRoutes.DIAGNOSTICS) },
            )
        }
    }
}
