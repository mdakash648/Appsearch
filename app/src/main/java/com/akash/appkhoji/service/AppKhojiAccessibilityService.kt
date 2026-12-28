package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.akash.appkhoji.AppKhojiApp
import com.akash.appkhoji.BuildConfig
import com.akash.appkhoji.R
import com.akash.appkhoji.data.AppContainer
import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.AutoScannerStateMachine
import com.akash.appkhoji.domain.launcher.FindOutcome
import com.akash.appkhoji.domain.launcher.FindProgress
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.domain.launcher.NavigatorStateMachine
import com.akash.appkhoji.domain.launcher.ScanProgress
import com.akash.appkhoji.domain.launcher.ScanReviewResult
import com.akash.appkhoji.domain.model.AppInfoConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.lang.ref.WeakReference

/**
 * Core AccessibilityService for Appsearch.
 * Hosts Diagnostics capture overlay, Floating search bubble, Auto Scanner,
 * Navigator find flow, status pill, and non-blocking pulsing highlight overlay.
 */
class AppKhojiAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val uiChangeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 32)

    private var diagnosticsOverlay: DiagnosticsOverlayController? = null
    private var floatingBubble: FloatingBubbleController? = null
    private var highlightOverlay: HighlightOverlayController? = null
    private var statusOverlay: StatusOverlayController? = null
    private var dualBadgeDetector: AndroidDualBadgeDetector? = null
    private var activeJob: Job? = null

    @Volatile
    private var operationCancelled: Boolean = false

    @Volatile
    private var isOperating: Boolean = false

    @Volatile
    private var hasEnteredLauncherDuringOp: Boolean = false

    @Volatile
    private var lastActivePackage: String? = null

    @Volatile
    private var lastActiveClass: String? = null

    @Volatile
    private var currentCaptureTag: String = "home"

    @Volatile
    private var currentSwipeSpeedMs: Long = 260L

    @Volatile
    private var currentHighlightSeconds: Int = AppInfoConstants.DEFAULT_HIGHLIGHT_DURATION_SECONDS

    private val screenOffReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                cancelActiveOperation("screen_off")
                highlightOverlay?.hide()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instanceRef = WeakReference(this)
        _isConnected.value = true

        val container = (application as AppKhojiApp).container
        container.accessibilityStatusMonitor.onServiceConnectionChanged(true)

        diagnosticsOverlay = DiagnosticsOverlayController(
            service = this,
            onCaptureRequested = { performDiagnosticsCapture() },
        )
        floatingBubble = FloatingBubbleController(
            service = this,
            onPositionChanged = { onRight, yFrac ->
                serviceScope.launch { container.preferences.setBubblePosition(onRight, yFrac) }
            },
        )
        highlightOverlay = HighlightOverlayController(this)
        statusOverlay = StatusOverlayController(this)
        dualBadgeDetector = AndroidDualBadgeDetector(this)

        val _ = runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }

        serviceScope.launch {
            container.preferences.state.collectLatest { prefs ->
                currentCaptureTag = prefs.nextCaptureTag
                currentSwipeSpeedMs = prefs.swipeSpeedMs
                currentHighlightSeconds = prefs.highlightDurationSeconds

                diagnosticsOverlay?.let { overlay ->
                    if (prefs.diagnosticsOverlayEnabled && !isOperating) {
                        overlay.show(currentCaptureTag)
                    } else {
                        overlay.hide()
                    }
                }
                floatingBubble?.let { bubble ->
                    if (prefs.bubbleEnabled && !isOperating) {
                        bubble.show(prefs.bubbleOnRightEdge, prefs.bubbleYFraction)
                    } else {
                        bubble.hide()
                    }
                }
            }
        }

        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Accessibility service connected")
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString()

        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (!pkg.isNullOrBlank() && pkg != packageName) {
                    lastActivePackage = pkg
                    lastActiveClass = event.className?.toString()

                    if (highlightOverlay?.isShowing == true &&
                        !AppInfoConstants.isSupportedLauncher(pkg) &&
                        pkg != "com.android.systemui"
                    ) {
                        highlightOverlay?.hide()
                    }

                    if (isOperating) {
                        if (AppInfoConstants.isSupportedLauncher(pkg)) {
                            hasEnteredLauncherDuringOp = true
                        } else if (isInCallOrRinging()) {
                            cancelActiveOperation("call")
                        } else if (
                            hasEnteredLauncherDuringOp &&
                            !AppInfoConstants.isAppVaultPackage(pkg) &&
                            pkg != "com.android.systemui" &&
                            pkg != "android" &&
                            isAnotherFullScreenAppActive(pkg)
                        ) {
                            cancelActiveOperation("left_launcher")
                        }
                    }
                }
                uiChangeEvents.tryEmit(Unit)
            }

            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED,
            AccessibilityEvent.TYPE_VIEW_SCROLLED,
            -> {
                if (pkg == null || AppInfoConstants.isSupportedLauncher(pkg) || AppInfoConstants.isAppVaultPackage(pkg)) {
                    uiChangeEvents.tryEmit(Unit)
                }
            }

            else -> Unit
        }
    }

    override fun onInterrupt() {
        cancelActiveOperation("interrupt")
        highlightOverlay?.hide()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
    }

    fun startFind(request: FindRequest, onOpenFallback: () -> Unit) {
        if (isInCallOrRinging()) {
            statusOverlay?.showBriefMessage(getString(R.string.find_cancelled_call))
            return
        }

        cancelActiveOperation("replaced")
        highlightOverlay?.hide()
        diagnosticsOverlay?.hide()
        floatingBubble?.hide()

        operationCancelled = false
        isOperating = true
        hasEnteredLauncherDuringOp = false

        val container = (application as AppKhojiApp).container
        val driver = AccessibilityLauncherDriver(
            service = this,
            uiChangeEvents = uiChangeEvents,
            isCancelledProvider = { operationCancelled || isInCallOrRinging() },
            swipeDurationMs = currentSwipeSpeedMs,
            dualBadgeDetector = dualBadgeDetector,
        )

        statusOverlay?.showProgress(
            message = getString(R.string.find_progress_home),
            onCancel = { cancelActiveOperation("user") },
        )

        activeJob = serviceScope.launch {
            val machine = NavigatorStateMachine(
                driver = driver,
                onProgress = { progress ->
                    val text = when (progress) {
                        FindProgress.GoingHome -> getString(R.string.find_progress_home)
                        is FindProgress.CheckingPage -> {
                            if (progress.total != null) {
                                getString(R.string.find_progress_page_of, progress.current, progress.total)
                            } else {
                                getString(R.string.find_progress_page, progress.current)
                            }
                        }
                        is FindProgress.OpeningFolder -> getString(R.string.find_progress_folder, progress.folderName)
                        is FindProgress.ScrollingFolder -> getString(
                            R.string.find_progress_scroll_folder,
                            progress.folderName,
                            progress.step,
                        )
                    }
                    statusOverlay?.showProgress(text) { cancelActiveOperation("user") }
                },
            )

            val outcome = try {
                machine.find(request)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "Find failed: ${t.javaClass.simpleName}")
                }
                FindOutcome.LauncherUnavailable
            }

            isOperating = false
            _isScanning.value = false
            if (BuildConfig.DEBUG) {
                Log.d(TAG, "Find outcome: ${outcome.javaClass.simpleName}")
            }

            when (outcome) {
                is FindOutcome.Found -> {
                    statusOverlay?.hide()
                    if (outcome.locationUpdated && !outcome.isApproximate) {
                        persistDiscoveredLocation(container, outcome.location)
                    }
                    val label = formatHighlightLabel(outcome.location, outcome.isApproximate)
                    highlightOverlay?.show(
                        targetBounds = outcome.highlightBounds,
                        labelText = label,
                        durationSeconds = currentHighlightSeconds,
                        isApproximate = outcome.isApproximate,
                    )
                }

                is FindOutcome.NotFound -> {
                    statusOverlay?.showNotFound(
                        appLabel = outcome.appLabel,
                        onOpenApp = onOpenFallback,
                        onRescan = {
                            startFind(
                                request = request.copy(savedLocations = emptyList()),
                                onOpenFallback = onOpenFallback,
                            )
                        },
                    )
                }

                is FindOutcome.Cancelled -> statusOverlay?.hide()
                FindOutcome.LauncherUnavailable -> {
                    statusOverlay?.showBriefMessage(getString(R.string.find_launcher_unavailable))
                }
            }
        }
    }

    fun startAutoScan(
        gridRows: Int,
        gridColumns: Int,
        onComplete: (ScanReviewResult) -> Unit = {},
    ) {
        if (isInCallOrRinging()) {
            statusOverlay?.showBriefMessage(getString(R.string.find_cancelled_call))
            return
        }

        cancelActiveOperation("replaced_scan")
        highlightOverlay?.hide()
        diagnosticsOverlay?.hide()
        floatingBubble?.hide()

        operationCancelled = false
        isOperating = true
        _isScanning.value = true
        hasEnteredLauncherDuringOp = false

        val container = (application as AppKhojiApp).container
        val driver = AccessibilityLauncherDriver(
            service = this,
            uiChangeEvents = uiChangeEvents,
            isCancelledProvider = { operationCancelled || isInCallOrRinging() },
            swipeDurationMs = currentSwipeSpeedMs,
            dualBadgeDetector = dualBadgeDetector,
        )

        statusOverlay?.showProgress(getString(R.string.scan_progress_start)) {
            cancelActiveOperation("user_scan")
        }

        activeJob = serviceScope.launch {
            val apps = container.appRepository.getAllEntities()
            val existing = container.appRepository.getAllLocations()
            val scanner = AutoScannerStateMachine(
                driver = driver,
                installedApps = apps,
                existingLocations = existing,
                gridRows = gridRows,
                gridColumns = gridColumns,
                onProgress = { progress ->
                    val text = when (progress) {
                        ScanProgress.Starting -> getString(R.string.scan_progress_start)
                        is ScanProgress.ScanningPage -> getString(
                            R.string.scan_progress_page,
                            progress.current,
                            progress.total?.toString() ?: "?",
                            progress.foundSoFar,
                        )
                        is ScanProgress.ScanningFolder -> getString(
                            R.string.scan_progress_folder,
                            progress.folderName,
                            progress.page,
                            progress.scrollStep,
                        )
                    }
                    statusOverlay?.showProgress(text) { cancelActiveOperation("user_scan") }
                },
            )

            val review = try {
                scanner.scan()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                ScanReviewResult(System.currentTimeMillis(), 0, 0, emptyList(), emptyList(), apps, cancelled = true)
            }

            isOperating = false
            _isScanning.value = false
            if (!review.cancelled && review.found.any { !it.skippedDueToManual }) {
                // Auto-save scanned map immediately so subsequent "Where?" jumps directly to the mapped page/folder!
                val _ = runCatching { container.appRepository.applyScanReview(review) }
            }
            _lastScanReview.value = review
            statusOverlay?.hide()
            onComplete(review)
        }
    }

    private suspend fun persistDiscoveredLocation(
        container: AppContainer,
        location: AppLocationEntity,
    ) = withContext(Dispatchers.IO) {
        val dao = container.database.locationDao()
        val existing = dao.getForApp(location.packageName, location.userSerial)
        // Never silently overwrite MANUAL entries.
        if (existing.any { it.source == LocationSource.MANUAL }) return@withContext

        // Replace ALL stale SCAN/JSON locations for this app/activity (even if area changed, e.g., DOCK <-> HOME <-> FOLDER)
        // so the newly discovered position becomes the single active target for instant direct jumps!
        val staleIds = existing
            .filter {
                it.source != LocationSource.MANUAL &&
                    (it.activity == null || it.activity == location.activity)
            }
            .map { it.id }
        staleIds.forEach { dao.deleteById(it) }
        dao.upsertAll(listOf(location))
    }

    private fun formatHighlightLabel(location: AppLocationEntity, isApproximate: Boolean): String {
        val base = when {
            location.area == LocationArea.DOCK -> getString(R.string.highlight_dock_label, location.column)
            !location.folderName.isNullOrBlank() -> getString(
                R.string.highlight_folder_label,
                location.page,
                location.folderName,
                location.row,
                location.column,
            )
            else -> getString(R.string.highlight_home_label, location.page, location.row, location.column)
        }
        return if (isApproximate) getString(R.string.highlight_approx_suffix, base) else base
    }

    fun cancelActiveOperation(reason: String) {
        operationCancelled = true
        isOperating = false
        _isScanning.value = false
        hasEnteredLauncherDuringOp = false
        activeJob?.cancel()
        activeJob = null
        statusOverlay?.hide()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Cancelled active op: $reason")
        }
    }

    private fun isAnotherFullScreenAppActive(eventPkg: String): Boolean {
        val ownPkg = packageName
        return runCatching {
            windows.any { w ->
                w.type == AccessibilityWindowInfo.TYPE_APPLICATION &&
                    w.isActive &&
                    runCatching { w.root?.packageName?.toString() }.getOrNull().let { activePkg ->
                        activePkg != null &&
                            activePkg == eventPkg &&
                            activePkg != ownPkg &&
                            !AppInfoConstants.isSupportedLauncher(activePkg) &&
                            !AppInfoConstants.isAppVaultPackage(activePkg)
                    }
            }
        }.getOrDefault(false)
    }

    private fun isInCallOrRinging(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
        return am.mode == AudioManager.MODE_RINGTONE ||
            am.mode == AudioManager.MODE_IN_CALL
    }

    private fun performDiagnosticsCapture() {
        val container = (application as AppKhojiApp).container
        val tag = currentCaptureTag
        val pkgHint = lastActivePackage
        val clsHint = lastActiveClass

        serviceScope.launch {
            val result = runCatching {
                val dump = withContext(Dispatchers.IO) {
                    NodeTreeDumper.capture(
                        service = this@AppKhojiAccessibilityService,
                        captureTag = tag,
                        activePackageHint = pkgHint,
                        activeClassHint = clsHint,
                    )
                }
                container.dumpRepository.saveDump(dump)
                dump.summary.totalNodes
            }

            result.onSuccess { count ->
                diagnosticsOverlay?.showSavedFeedback(count, currentCaptureTag)
            }.onFailure {
                if (BuildConfig.DEBUG) {
                    Log.w(TAG, "Diagnostics capture failed: ${it.javaClass.simpleName}")
                }
                diagnosticsOverlay?.showErrorFeedback(currentCaptureTag)
            }
        }
    }

    private fun teardown() {
        cancelActiveOperation("teardown")
        highlightOverlay?.hide()
        highlightOverlay = null
        statusOverlay?.hide()
        statusOverlay = null
        diagnosticsOverlay?.hide()
        diagnosticsOverlay = null
        floatingBubble?.hide()
        floatingBubble = null
        dualBadgeDetector?.shutdown()
        dualBadgeDetector = null
        val _ = runCatching { unregisterReceiver(screenOffReceiver) }
        _isConnected.value = false
        instanceRef = null
        (application as? AppKhojiApp)?.container?.accessibilityStatusMonitor?.onServiceConnectionChanged(false)
        serviceScope.cancel()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Accessibility service disconnected")
        }
    }

    companion object {
        private const val TAG = "AppKhojiA11y"

        @Volatile
        private var instanceRef: WeakReference<AppKhojiAccessibilityService>? = null

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _isScanning = MutableStateFlow(false)
        val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

        private val _lastScanReview = MutableStateFlow<ScanReviewResult?>(null)
        val lastScanReview: StateFlow<ScanReviewResult?> = _lastScanReview.asStateFlow()

        fun activeInstance(): AppKhojiAccessibilityService? = instanceRef?.get()
    }
}
