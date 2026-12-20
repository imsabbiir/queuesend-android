package com.personal.queuesend.engine.overlay

import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Point
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.os.Build
import android.util.DisplayMetrics
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.domain.usecase.CoordinateMath
import com.personal.queuesend.engine.safety.OverlayBoundsTracker
import com.personal.queuesend.ui.overlay.FloatingOverlayContent
import com.personal.queuesend.ui.theme.QueueSendTheme
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class OverlayWindowManager @Inject constructor(
    @ApplicationContext private val appContext: Context,
    private val overlayController: OverlayController,
    private val preferencesRepository: PreferencesRepository,
    private val boundsTracker: OverlayBoundsTracker
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var windowContext: Context? = null
    private var windowManager: WindowManager? = null
    private var composeView: ComposeView? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var currentMode: OverlayMode = OverlayMode.PILL
    private var savedPillX: Int = 0
    private var savedPillY: Int = 0

    val isShowing: Boolean get() = composeView != null

    fun show() {
        if (composeView != null) {
            overlayController.resetToPill()
            return
        }

        val ctx = buildWindowContext()
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windowContext = ctx
        windowManager = wm

        val displaySize = getPhysicalDisplaySize(wm)
        val marginPx = (12 * ctx.resources.displayMetrics.density).toInt()
        val initialX = (displaySize.x * 0.08f).toInt().coerceAtLeast(marginPx)
        val initialY = (displaySize.y * 0.18f).toInt().coerceAtLeast(marginPx * 3)
        savedPillX = initialX
        savedPillY = initialY

        val params = buildPillLayoutParams(initialX, initialY)
        layoutParams = params
        currentMode = OverlayMode.PILL

        val owner = OverlayLifecycleOwner()
        owner.onAttachBeforeAddView()
        lifecycleOwner = owner

        val view = ComposeView(ctx).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                updateTrackedBounds(v)
            }
            setContent {
                val uiState by overlayController.uiState.collectAsState()
                val prefs by preferencesRepository.preferences.collectAsState(
                    initial = com.personal.queuesend.domain.model.UserPreferences()
                )
                QueueSendTheme(themeMode = prefs.themeMode) {
                    FloatingOverlayContent(
                        uiState = uiState,
                        displayWidthPx = getPhysicalDisplaySize(wm).x,
                        displayHeightPx = getPhysicalDisplaySize(wm).y,
                        orientation = ctx.resources.configuration.orientation,
                        onCommand = { cmd -> overlayController.dispatch(cmd) },
                        onDragBy = { dx, dy -> dragPillBy(dx, dy) },
                        onDragEnd = { snapAndPersistPillPosition() },
                        isImeVisibleProvider = { overlayController.isImeCurrentlyVisible() }
                    )
                }
            }
        }
        composeView = view

        overlayController.onOverlayModeChanged = { newMode ->
            applyModeLayout(newMode)
        }

        wm.addView(view, params)
        owner.onPostAddView()
        updateTrackedBounds(view)

        scope.launch {
            val prefs = preferencesRepository.preferences.first()
            val sz = getPhysicalDisplaySize(wm)
            val restoredX = (sz.x * prefs.overlaySavedNormX).toInt()
            val restoredY = (sz.y * prefs.overlaySavedNormY).toInt()
            savedPillX = restoredX
            savedPillY = restoredY
            if (currentMode == OverlayMode.PILL || currentMode == OverlayMode.BUBBLE) {
                movePillTo(restoredX, restoredY, snapEdge = false)
            }
        }
    }

    fun hide() {
        val view = composeView ?: return
        val owner = lifecycleOwner
        val wm = windowManager

        overlayController.onOverlayModeChanged = null
        boundsTracker.currentPillBounds = null

        owner?.onPreRemoveView()
        runCatching { view.disposeComposition() }
        if (wm != null) {
            runCatching { wm.removeViewImmediate(view) }
        }
        owner?.onClear()

        composeView = null
        lifecycleOwner = null
        layoutParams = null
        windowManager = null
        windowContext = null
    }

    fun onConfigurationChanged(newConfig: Configuration) {
        val wm = windowManager ?: return
        if (composeView == null) return
        if (currentMode == OverlayMode.PILL || currentMode == OverlayMode.BUBBLE) {
            val sz = getPhysicalDisplaySize(wm)
            val marginPx = (12 * appContext.resources.displayMetrics.density).toInt()
            val (cx, cy) = CoordinateMath.clampOverlayOrigin(
                x = savedPillX,
                y = savedPillY,
                viewWidth = composeView?.width?.coerceAtLeast(1) ?: 100,
                viewHeight = composeView?.height?.coerceAtLeast(1) ?: 60,
                screenWidth = sz.x,
                screenHeight = sz.y,
                topInset = marginPx * 2,
                bottomInset = marginPx * 4,
                marginPx = marginPx
            )
            savedPillX = cx
            savedPillY = cy
            movePillTo(cx, cy, snapEdge = false)
        }
    }

    private fun applyModeLayout(newMode: OverlayMode) {
        val wm = windowManager ?: return
        val view = composeView ?: return
        if (currentMode == newMode) return

        // Remember pill location before expanding for calibration
        if ((currentMode == OverlayMode.PILL || currentMode == OverlayMode.BUBBLE) &&
            (newMode == OverlayMode.CALIBRATING_INPUT || newMode == OverlayMode.CALIBRATING_SEND || newMode == OverlayMode.CALIBRATING_PASSTHROUGH)
        ) {
            layoutParams?.let {
                savedPillX = it.x
                savedPillY = it.y
            }
        }

        currentMode = newMode
        val params = when (newMode) {
            OverlayMode.PILL, OverlayMode.BUBBLE -> buildPillLayoutParams(savedPillX, savedPillY)
            OverlayMode.CALIBRATING_INPUT, OverlayMode.CALIBRATING_SEND -> buildCalibrationFullscreenParams()
            // Never use a fullscreen FLAG_NOT_TOUCHABLE scrim (Android 12+ 0.8f untrusted touch block).
            // Shrink to a tiny top WRAP_CONTENT banner so user can freely type in the chat below!
            OverlayMode.CALIBRATING_PASSTHROUGH -> buildPassThroughBannerParams()
        }
        layoutParams = params
        runCatching { wm.updateViewLayout(view, params) }
        updateTrackedBounds(view)
    }

    private fun dragPillBy(dx: Float, dy: Float) {
        val wm = windowManager ?: return
        val view = composeView ?: return
        val lp = layoutParams ?: return
        if (currentMode != OverlayMode.PILL && currentMode != OverlayMode.BUBBLE) return

        val sz = getPhysicalDisplaySize(wm)
        val marginPx = (8 * view.resources.displayMetrics.density).toInt()
        val (nx, ny) = CoordinateMath.clampOverlayOrigin(
            x = lp.x + dx.toInt(),
            y = lp.y + dy.toInt(),
            viewWidth = view.width.coerceAtLeast(1),
            viewHeight = view.height.coerceAtLeast(1),
            screenWidth = sz.x,
            screenHeight = sz.y,
            topInset = (28 * view.resources.displayMetrics.density).toInt(),
            bottomInset = (48 * view.resources.displayMetrics.density).toInt(),
            marginPx = marginPx
        )
        lp.x = nx
        lp.y = ny
        savedPillX = nx
        savedPillY = ny
        runCatching { wm.updateViewLayout(view, lp) }
        updateTrackedBounds(view)
    }

    private fun movePillTo(x: Int, y: Int, snapEdge: Boolean) {
        val wm = windowManager ?: return
        val view = composeView ?: return
        val lp = layoutParams ?: return
        val sz = getPhysicalDisplaySize(wm)
        val marginPx = (8 * view.resources.displayMetrics.density).toInt()
        val targetX = if (snapEdge) {
            val mid = sz.x / 2
            if (x + view.width / 2 < mid) marginPx else (sz.x - view.width - marginPx).coerceAtLeast(marginPx)
        } else x
        val (nx, ny) = CoordinateMath.clampOverlayOrigin(
            x = targetX,
            y = y,
            viewWidth = view.width.coerceAtLeast(1),
            viewHeight = view.height.coerceAtLeast(1),
            screenWidth = sz.x,
            screenHeight = sz.y,
            topInset = (28 * view.resources.displayMetrics.density).toInt(),
            bottomInset = (48 * view.resources.displayMetrics.density).toInt(),
            marginPx = marginPx
        )
        lp.x = nx
        lp.y = ny
        savedPillX = nx
        savedPillY = ny
        runCatching { wm.updateViewLayout(view, lp) }
        updateTrackedBounds(view)
    }

    private fun snapAndPersistPillPosition() {
        val wm = windowManager ?: return
        val lp = layoutParams ?: return
        scope.launch {
            val prefs = preferencesRepository.preferences.first()
            if (prefs.snapOverlayToEdge && (currentMode == OverlayMode.PILL || currentMode == OverlayMode.BUBBLE)) {
                movePillTo(lp.x, lp.y, snapEdge = true)
            }
            val sz = getPhysicalDisplaySize(wm)
            val normX = CoordinateMath.toNormalized(savedPillX.toFloat(), sz.x)
            val normY = CoordinateMath.toNormalized(savedPillY.toFloat(), sz.y)
            preferencesRepository.update {
                it.copy(overlaySavedNormX = normX, overlaySavedNormY = normY)
            }
        }
    }

    private fun updateTrackedBounds(view: View) {
        if (currentMode != OverlayMode.PILL && currentMode != OverlayMode.BUBBLE) {
            boundsTracker.currentPillBounds = null
            return
        }
        val loc = IntArray(2)
        view.getLocationOnScreen(loc)
        boundsTracker.currentPillBounds = Rect(
            loc[0],
            loc[1],
            loc[0] + view.width,
            loc[1] + view.height
        )
    }

    private fun buildPillLayoutParams(x: Int, y: Int): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            this.x = x
            this.y = y
        }
    }

    private fun buildCalibrationFullscreenParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun buildPassThroughBannerParams(): WindowManager.LayoutParams {
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = (44 * appContext.resources.displayMetrics.density).toInt()
        }
    }

    private fun buildWindowContext(): Context {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val dm = appContext.getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
            val display = dm.getDisplay(Display.DEFAULT_DISPLAY)
            if (display != null) {
                appContext.createWindowContext(display, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            } else {
                appContext
            }
        } else {
            appContext
        }
    }

    private fun getPhysicalDisplaySize(wm: WindowManager): Point {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = wm.maximumWindowMetrics.bounds
            Point(b.width(), b.height())
        } else {
            val dm = DisplayMetrics()
            @Suppress("DEPRECATION")
            wm.defaultDisplay.getRealMetrics(dm)
            Point(dm.widthPixels, dm.heightPixels)
        }
    }
}
