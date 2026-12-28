package com.akash.appkhoji.domain.launcher

import com.akash.appkhoji.data.db.LocationArea

/**
 * Converts between screen pixel bounds and 1-based grid coordinates (row, column).
 * Default geometry uses real HyperOS 3 Redmi Turbo 3 ratios while adapting to any screen size.
 */
object GridMath {

    data class GridCell(
        val row: Int,
        val column: Int,
    )

    data class AreaMetrics(
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val rows: Int,
        val columns: Int,
    ) {
        val cellWidth: Float get() = ((right - left).coerceAtLeast(1)).toFloat() / columns.coerceAtLeast(1)
        val cellHeight: Float get() = ((bottom - top).coerceAtLeast(1)).toFloat() / rows.coerceAtLeast(1)
    }

    fun defaultHomeMetrics(
        screenWidth: Int,
        screenHeight: Int,
        rows: Int,
        columns: Int,
    ): AreaMetrics {
        // Derived from verified Redmi Turbo 3 (1220x2712) dump:
        // cols [38..1182] => ~3.1% side margin; rows [260..2120] => ~9.6% top, ~78.2% bottom.
        return AreaMetrics(
            left = (screenWidth * 0.031f).toInt(),
            top = (screenHeight * 0.096f).toInt(),
            right = (screenWidth * 0.969f).toInt(),
            bottom = (screenHeight * 0.782f).toInt(),
            rows = rows.coerceAtLeast(1),
            columns = columns.coerceAtLeast(1),
        )
    }

    fun defaultDockMetrics(
        screenWidth: Int,
        screenHeight: Int,
        columns: Int,
    ): AreaMetrics {
        // Verified Redmi Turbo 3 dock: [12,2305,1208,2615] => ~85.0%..96.4% height.
        return AreaMetrics(
            left = (screenWidth * 0.01f).toInt(),
            top = (screenHeight * 0.850f).toInt(),
            right = (screenWidth * 0.99f).toInt(),
            bottom = (screenHeight * 0.964f).toInt(),
            rows = 1,
            columns = columns.coerceAtLeast(1),
        )
    }

    fun boundsToCell(bounds: ScreenRect, metrics: AreaMetrics): GridCell {
        val cx = bounds.centerX.coerceIn(metrics.left, metrics.right - 1)
        val cy = bounds.centerY.coerceIn(metrics.top, metrics.bottom - 1)
        val col = (((cx - metrics.left) / metrics.cellWidth).toInt() + 1).coerceIn(1, metrics.columns)
        val row = (((cy - metrics.top) / metrics.cellHeight).toInt() + 1).coerceIn(1, metrics.rows)
        return GridCell(row = row, column = col)
    }

    fun cellToBounds(
        row: Int,
        column: Int,
        area: LocationArea,
        screenWidth: Int,
        screenHeight: Int,
        rows: Int,
        columns: Int,
    ): ScreenRect {
        val metrics = if (area == LocationArea.DOCK) {
            defaultDockMetrics(screenWidth, screenHeight, columns)
        } else {
            defaultHomeMetrics(screenWidth, screenHeight, rows, columns)
        }
        val clampedRow = row.coerceIn(1, metrics.rows)
        val clampedCol = column.coerceIn(1, metrics.columns)
        val l = (metrics.left + (clampedCol - 1) * metrics.cellWidth).toInt()
        val t = (metrics.top + (clampedRow - 1) * metrics.cellHeight).toInt()
        val r = (metrics.left + clampedCol * metrics.cellWidth).toInt()
        val b = (metrics.top + clampedRow * metrics.cellHeight).toInt()
        return ScreenRect(l, t, r, b)
    }

    /**
     * Derives actual row/column from a list of visible icon bounds on the same grid
     * (handles folders with 3 columns, home pages with 4 or 5 columns, and empty cells).
     */
    fun folderBoundsToCell(bounds: ScreenRect, folderGridBounds: ScreenRect, columns: Int = 3): GridCell {
        val cellW = (folderGridBounds.width.coerceAtLeast(1)).toFloat() / columns.coerceAtLeast(1)
        val col = (((bounds.centerX - folderGridBounds.left) / cellW).toInt() + 1).coerceIn(1, columns)
        // Folder rows on Redmi Turbo 3 are nearly square (~1.12x cellW including label gap).
        val approxRowH = (cellW * 1.12f).coerceAtLeast(1f)
        val row = (((bounds.centerY - folderGridBounds.top) / approxRowH).toInt() + 1).coerceAtLeast(1)
        return GridCell(row = row, column = col)
    }
}
