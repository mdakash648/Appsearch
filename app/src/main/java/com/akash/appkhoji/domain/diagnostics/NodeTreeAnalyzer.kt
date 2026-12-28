package com.akash.appkhoji.domain.diagnostics

import com.akash.appkhoji.data.diagnostics.DumpSummary
import com.akash.appkhoji.data.diagnostics.NodeDump
import com.akash.appkhoji.data.diagnostics.WindowDump

/**
 * Computes compact, human-readable diagnostics stats from a captured window list.
 */
object NodeTreeAnalyzer {
    private const val MAX_SAMPLE_LABELS = 24
    private const val MAX_VIEW_IDS = 40

    fun summarize(windows: List<WindowDump>): DumpSummary {
        var totalNodes = 0
        var visibleNodes = 0
        var clickableNodes = 0
        var scrollableNodes = 0
        var nodesWithTextOrDesc = 0
        var nodesWithViewId = 0
        val viewIds = linkedSetOf<String>()
        val sampleLabels = linkedSetOf<String>()

        fun visit(node: NodeDump) {
            totalNodes++
            if (node.isVisibleToUser) visibleNodes++
            if (node.isClickable) clickableNodes++
            if (node.isScrollable) scrollableNodes++

            val viewId = node.viewIdResourceName?.takeIf { it.isNotBlank() }
            if (viewId != null) {
                nodesWithViewId++
                if (viewIds.size < MAX_VIEW_IDS) viewIds.add(viewId)
            }

            val label = node.text?.takeIf { it.isNotBlank() }
                ?: node.contentDescription?.takeIf { it.isNotBlank() }
            if (label != null) {
                nodesWithTextOrDesc++
                if (node.isVisibleToUser && sampleLabels.size < MAX_SAMPLE_LABELS) {
                    sampleLabels.add(label.take(48))
                }
            }

            node.children.forEach(::visit)
        }

        windows.forEach { window ->
            window.root?.let(::visit)
        }

        return DumpSummary(
            totalWindows = windows.size,
            totalNodes = totalNodes,
            visibleNodes = visibleNodes,
            clickableNodes = clickableNodes,
            scrollableNodes = scrollableNodes,
            nodesWithTextOrDesc = nodesWithTextOrDesc,
            nodesWithViewId = nodesWithViewId,
            distinctViewIds = viewIds.toList(),
            sampleLabels = sampleLabels.toList(),
        )
    }
}
