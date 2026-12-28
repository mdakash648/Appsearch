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
import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.LocationArea
import com.akash.appkhoji.data.db.LocationSource
import com.akash.appkhoji.domain.launcher.FindOutcome
import com.akash.appkhoji.domain.launcher.FindProgress
import com.akash.appkhoji.domain.launcher.FindRequest
import com.akash.appkhoji.domain.launcher.NavigatorStateMachine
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
 * Core AccessibilityService for AppKhoji.
 * Hosts Diagnostics capture overlay, Navigator find flow, status pill, and non-blocking highlight ring.
 * Privacy: never logs screen text; ignores windows other than the launcher during find operations.
 */
class AppKhojiAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val uiChangeEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 32)

    private var diagnosticsOverlay: DiagnosticsOverlayController? = null
    private var highlightOverlay: HighlightOverlayController? = null
    private var statusOverlay: StatusOverlayController? = null
    private var activeFindJob: Job? = null

    @Volatile
    private var findCancelled: Boolean = false

    @Volatile
    private var isFinding: Boolean = false

    @Volatile
    private var hasEnteredLauncherDuringFind: Boolean = false

    @Volatile
    private var lastActivePackage: String? = null

    @Volatile
    private var lastActiveClass: String? = null

    @Volatile
    private var currentCaptureTag: String = "home"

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
        highlightOverlay = HighlightOverlayController(this)
        statusOverlay = StatusOverlayController(this)

        val _ = runCatching {
            registerReceiver(screenOffReceiver, IntentFilter(Intent.ACTION_SCREEN_OFF))
        }

        serviceScope.launch {
            container.preferences.state.collectLatest { prefs ->
                currentCaptureTag = prefs.nextCaptureTag
                val overlay = diagnosticsOverlay ?: return@collectLatest
                if (prefs.diagnosticsOverlayEnabled && !isFinding) {
                    overlay.show(currentCaptureTag)
                } else {
                    overlay.hide()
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

                    // Dismiss highlight automatically when user opens another app!
                    if (highlightOverlay?.isShowing == true &&
                        !AppInfoConstants.isSupportedLauncher(pkg) &&
                        pkg != "com.android.systemui"
                    ) {
                        highlightOverlay?.hide()
                    }

                    if (isFinding) {
                        if (AppInfoConstants.isSupportedLauncher(pkg)) {
                            hasEnteredLauncherDuringFind = true
                        } else if (isInCallOrRinging()) {
                            cancelActiveOperation("call")
                        } else if (
                            hasEnteredLauncherDuringFind &&
                            !AppInfoConstants.isAppVaultPackage(pkg) &&
                            pkg != "com.android.systemui" &&
                            pkg != "android" &&
                            isAnotherFullScreenAppActive(pkg)
                        ) {
                            // User switched away from the launcher mid-search — cancel cleanly.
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

        // Single operation at a time: cancel previous find and hide old highlight.
        cancelActiveOperation("replaced")
        highlightOverlay?.hide()
        diagnosticsOverlay?.hide()

        findCancelled = false
        isFinding = true
        hasEnteredLauncherDuringFind = false

        val container = (application as AppKhojiApp).container
        val driver = AccessibilityLauncherDriver(
            service = this,
            uiChangeEvents = uiChangeEvents,
            isCancelledProvider = { findCancelled || isInCallOrRinging() },
        )

        statusOverlay?.showProgress(
            message = getString(R.string.find_progress_home),
            onCancel = { cancelActiveOperation("user") },
        )

        activeFindJob = serviceScope.launch {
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

            isFinding = false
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
                        durationSeconds = AppInfoConstants.DEFAULT_HIGHLIGHT_DURATION_SECONDS,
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

                is FindOutcome.Cancelled -> {
                    statusOverlay?.hide()
                }

                FindOutcome.LauncherUnavailable -> {
                    statusOverlay?.showBriefMessage(getString(R.string.find_launcher_unavailable))
                }
            }
        }
    }

    private suspend fun persistDiscoveredLocation(
        container: com.akash.appkhoji.data.AppContainer,
        location: AppLocationEntity,
    ) = withContext(Dispatchers.IO) {
        val dao = container.database.locationDao()
        val existing = dao.getForApp(location.packageName, location.userSerial)
        // Never silently overwrite MANUAL entries.
        val hasMatchingManual = existing.any { it.source == LocationSource.MANUAL }
        if (hasMatchingManual) return@withContext

        val staleScanIds = existing
            .filter {
                it.source == LocationSource.SCAN &&
                    it.activity == location.activity &&
                    it.area == location.area
            }
            .map { it.id }
        staleScanIds.forEach { dao.deleteById(it) }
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
        findCancelled = true
        isFinding = false
        hasEnteredLauncherDuringFind = false
        activeFindJob?.cancel()
        activeFindJob = null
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

        fun activeInstance(): AppKhojiAccessibilityService? = instanceRef?.get()
    }
}
