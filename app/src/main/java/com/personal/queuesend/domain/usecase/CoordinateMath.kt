package com.personal.queuesend.domain.usecase

data class IntBox(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val isEmpty: Boolean get() = right <= left || bottom <= top

    fun contains(x: Float, y: Float): Boolean {
        if (isEmpty) return false
        return x >= left && x <= right && y >= top && y <= bottom
    }

    fun insetBy(px: Int): IntBox {
        return IntBox(left - px, top - px, right + px, bottom + px)
    }
}

object CoordinateMath {

    fun toNormalized(px: Float, displaySizePx: Int): Float {
        if (displaySizePx <= 0) return 0f
        return (px / displaySizePx.toFloat()).coerceIn(0f, 1f)
    }

    fun toPixel(norm: Float, displaySizePx: Int): Float {
        if (displaySizePx <= 0) return 0f
        return (norm.coerceIn(0f, 1f) * displaySizePx.toFloat())
            .coerceIn(0f, (displaySizePx - 1).coerceAtLeast(0).toFloat())
    }

    fun clampOverlayOrigin(
        x: Int,
        y: Int,
        viewWidth: Int,
        viewHeight: Int,
        screenWidth: Int,
        screenHeight: Int,
        topInset: Int,
        bottomInset: Int,
        marginPx: Int
    ): Pair<Int, Int> {
        val minX = marginPx
        val maxX = (screenWidth - viewWidth - marginPx).coerceAtLeast(minX)
        val minY = topInset + marginPx
        val maxY = (screenHeight - bottomInset - viewHeight - marginPx).coerceAtLeast(minY)
        return x.coerceIn(minX, maxX) to y.coerceIn(minY, maxY)
    }

    fun isOccluded(x: Float, y: Float, box: IntBox?, paddingPx: Int = 0): Boolean {
        if (box == null || box.isEmpty) return false
        return box.insetBy(paddingPx).contains(x, y)
    }
}
