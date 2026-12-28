package com.akash.appkhoji.domain.launcher

import com.akash.appkhoji.data.db.AppLocationEntity
import com.akash.appkhoji.data.db.InstalledAppEntity

data class RawScannedEntry(
    val label: String,
    val area: com.akash.appkhoji.data.db.LocationArea,
    val page: Int,
    val row: Int,
    val column: Int,
    val folderName: String? = null,
    val folderPage: Int? = null,
    val isLargeFolderMiniIcon: Boolean = false,
    val detectedDualBadge: Boolean? = null,
)

data class MatchedScanItem(
    val raw: RawScannedEntry,
    val app: InstalledAppEntity,
    val location: AppLocationEntity,
    val skippedDueToManual: Boolean = false,
)

data class ScanReviewResult(
    val scannedAtMillis: Long,
    val pagesScanned: Int,
    val foldersScanned: Int,
    val found: List<MatchedScanItem>,
    val unmatchedLabels: List<RawScannedEntry>,
    val missingApps: List<InstalledAppEntity>,
    val cancelled: Boolean = false,
)

sealed interface ScanProgress {
    data object Starting : ScanProgress
    data class ScanningPage(val current: Int, val total: Int?, val foundSoFar: Int) : ScanProgress
    data class ScanningFolder(
        val folderName: String,
        val page: Int,
        val foundSoFar: Int,
        val scrollStep: Int = 1,
    ) : ScanProgress
}
