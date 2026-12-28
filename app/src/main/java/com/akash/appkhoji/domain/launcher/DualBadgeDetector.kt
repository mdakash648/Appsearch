package com.akash.appkhoji.domain.launcher

/**
 * Pure Kotlin badge detector interface & Xiaomi HyperOS/MIUI yellow Dual-App badge scorer.
 * Runs 100% locally in memory — screenshots are never saved to disk or logged.
 */
interface DualBadgeDetector {
    /**
     * Checks whether the icon inside [bounds] shows Xiaomi's Dual App badge (yellow/amber corner badge).
     * Returns true = Dual badge detected, false = normal icon, null = unavailable (e.g. API < 30).
     */
    suspend fun isDualBadged(bounds: ScreenRect, isMiniIcon: Boolean = false): Boolean?
}

object DualBadgeScorer {

    /**
     * Computes the corner patch region where Xiaomi HyperOS / MIUI draws the Dual App badge.
     */
    fun badgeCornerRect(bounds: ScreenRect, isMiniIcon: Boolean, rightCorner: Boolean = false): ScreenRect {
        val w = bounds.width
        val h = bounds.height
        return if (isMiniIcon) {
            val top = bounds.top + (h * 0.52f).toInt()
            val bottom = bounds.bottom
            if (rightCorner) {
                ScreenRect(bounds.left + (w * 0.52f).toInt(), top, bounds.right, bottom)
            } else {
                ScreenRect(bounds.left, top, bounds.left + (w * 0.48f).toInt(), bottom)
            }
        } else {
            // Verified on Redmi Turbo 3 (1220x2712): icon occupies x:[15%..85%], y:[9%..72%] of the cell.
            val top = bounds.top + (h * 0.44f).toInt()
            val bottom = bounds.top + (h * 0.75f).toInt()
            if (rightCorner) {
                ScreenRect(bounds.left + (w * 0.56f).toInt(), top, bounds.left + (w * 0.90f).toInt(), bottom)
            } else {
                ScreenRect(bounds.left + (w * 0.10f).toInt(), top, bounds.left + (w * 0.44f).toInt(), bottom)
            }
        }
    }

    /**
     * Returns the fraction [0f..1f] of pixels inside [argbPixels] matching Xiaomi's
     * yellow/amber Dual-App badge color range (H in 18°..62°, S >= 0.48, V >= 0.65).
     */
    fun yellowBadgeRatio(argbPixels: IntArray): Float {
        if (argbPixels.isEmpty()) return 0f
        var hit = 0
        for (pixel in argbPixels) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            if (isXiaomiDualBadgeColor(r, g, b)) {
                hit++
            }
        }
        return hit.toFloat() / argbPixels.size
    }

    /**
     * Threshold above which a single icon corner is classified as carrying the Dual App badge.
     */
    const val DUAL_BADGE_THRESHOLD = 0.08f

    fun isDualBadgeScore(leftScore: Float, rightScore: Float): Boolean {
        return maxOf(leftScore, rightScore) >= DUAL_BADGE_THRESHOLD
    }

    private fun isXiaomiDualBadgeColor(r: Int, g: Int, b: Int): Boolean {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val delta = max - min
        if (max < 0.65f || delta <= 0.001f) return false
        val sat = delta / max
        if (sat < 0.48f) return false

        val hue = when (max) {
            rf -> 60f * (((gf - bf) / delta) % 6f)
            gf -> 60f * (((bf - rf) / delta) + 2f)
            else -> 60f * (((rf - gf) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        // Xiaomi HyperOS / MIUI Dual App badge is warm amber-yellow (~20°..60°)
        return hue in 18f..62f
    }
}
