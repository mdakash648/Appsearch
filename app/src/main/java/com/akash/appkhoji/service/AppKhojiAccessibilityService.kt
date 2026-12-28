package com.akash.appkhoji.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.akash.appkhoji.AppKhojiApp
import com.akash.appkhoji.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Core AccessibilityService for AppKhoji.
 * Phase 1: tracks live connection state and hosts the user-initiated Diagnostics capture overlay.
 * Privacy: never logs screen text and only dumps the node tree when the user taps Capture.
 */
class AppKhojiAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var diagnosticsOverlay: DiagnosticsOverlayController? = null

    @Volatile
    private var lastActivePackage: String? = null

    @Volatile
    private var lastActiveClass: String? = null

    @Volatile
    private var currentCaptureTag: String = "home"

    override fun onServiceConnected() {
        super.onServiceConnected()
        _isConnected.value = true
        val container = (application as AppKhojiApp).container
        container.accessibilityStatusMonitor.onServiceConnectionChanged(true)

        diagnosticsOverlay = DiagnosticsOverlayController(
            service = this,
            onCaptureRequested = { performDiagnosticsCapture() },
        )

        serviceScope.launch {
            container.preferences.state.collectLatest { prefs ->
                currentCaptureTag = prefs.nextCaptureTag
                val overlay = diagnosticsOverlay ?: return@collectLatest
                if (prefs.diagnosticsOverlayEnabled) {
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
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            if (!pkg.isNullOrBlank() && pkg != packageName) {
                lastActivePackage = pkg
                lastActiveClass = event.className?.toString()
            }
        }
    }

    override fun onInterrupt() {
        // Phase 3 navigator will cancel active operations here.
    }

    override fun onUnbind(intent: Intent?): Boolean {
        teardown()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        teardown()
        super.onDestroy()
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
        diagnosticsOverlay?.hide()
        diagnosticsOverlay = null
        _isConnected.value = false
        (application as? AppKhojiApp)?.container?.accessibilityStatusMonitor?.onServiceConnectionChanged(false)
        serviceScope.cancel()
        if (BuildConfig.DEBUG) {
            Log.d(TAG, "Accessibility service disconnected")
        }
    }

    companion object {
        private const val TAG = "AppKhojiA11y"

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()
    }
}
