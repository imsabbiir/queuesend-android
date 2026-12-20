package com.personal.queuesend.engine.accessibility

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Context
import android.graphics.Path
import android.graphics.Point
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import com.personal.queuesend.domain.usecase.CoordinateMath
import com.personal.queuesend.domain.usecase.IntBox
import com.personal.queuesend.engine.safety.OverlayBoundsTracker
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.random.Random

sealed class GestureTapResult {
    data object Completed : GestureTapResult()
    data object Cancelled : GestureTapResult()
    data object ImeOccluded : GestureTapResult()
    data object OwnOverlayOccluded : GestureTapResult()
}

@Singleton
class GestureExecutor @Inject constructor(
    private val windowSelector: WindowSelector,
    private val overlayBoundsTracker: OverlayBoundsTracker
) {
    fun getPhysicalDisplaySize(context: Context): Point {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = wm.maximumWindowMetrics.bounds
            Point(bounds.width(), bounds.height())
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Point(dm.widthPixels, dm.heightPixels)
        }
    }

    suspend fun tapNormalized(
        service: AccessibilityService,
        normX: Float,
        normY: Float,
        checkImeOcclusion: Boolean = true
    ): GestureTapResult {
        val size = getPhysicalDisplaySize(service)
        val px = CoordinateMath.toPixel(normX, size.x)
        val py = CoordinateMath.toPixel(normY, size.y)

        if (checkImeOcclusion) {
            val imeRect = windowSelector.getImeBounds(service)
            if (imeRect != null && CoordinateMath.isOccluded(px, py, imeRect.toIntBox())) {
                return GestureTapResult.ImeOccluded
            }
        }

        val pillRect = overlayBoundsTracker.currentPillBounds
        if (pillRect != null && CoordinateMath.isOccluded(px, py, pillRect.toIntBox())) {
            return GestureTapResult.OwnOverlayOccluded
        }

        val jitterX = (px + Random.nextInt(-2, 3)).coerceIn(0f, (size.x - 1).coerceAtLeast(0).toFloat())
        val jitterY = (py + Random.nextInt(-2, 3)).coerceIn(0f, (size.y - 1).coerceAtLeast(0).toFloat())

        return dispatchSingleTap(service, jitterX, jitterY)
    }

    private suspend fun dispatchSingleTap(
        service: AccessibilityService,
        x: Float,
        y: Float
    ): GestureTapResult = suspendCancellableCoroutine { cont ->
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, 50L)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val dispatched = service.dispatchGesture(
            gesture,
            object : AccessibilityService.GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(GestureTapResult.Completed)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    if (cont.isActive) cont.resume(GestureTapResult.Cancelled)
                }
            },
            null
        )
        if (!dispatched && cont.isActive) {
            cont.resume(GestureTapResult.Cancelled)
        }
    }

    private fun Rect.toIntBox(): IntBox = IntBox(left, top, right, bottom)
}
