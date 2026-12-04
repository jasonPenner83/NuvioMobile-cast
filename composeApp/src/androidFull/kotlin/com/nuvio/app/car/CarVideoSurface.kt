package com.nuvio.app.car

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.view.Surface
import androidx.car.app.AppManager
import androidx.car.app.CarContext
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer
import co.touchlab.kermit.Logger

/**
 * Owns the full-screen surface Android Auto gives navigation apps. While a stream plays the
 * surface belongs to ExoPlayer. Otherwise it shows a plain idle card.
 *
 * Taps on the video toggle play/pause, which is the only input the surface reliably gets on
 * head units without a touchpad.
 */
class CarVideoSurface(
    private val carContext: CarContext,
    private val player: CarPlayer,
) : SurfaceCallback {
    private val log = Logger.withTag("NuvioCarSurface")
    private var container: SurfaceContainer? = null
    private var visibleArea: Rect? = null
    var idleMessage: String = "Tap Browse or Search to pick something to watch."
        set(value) {
            field = value
            drawIdleIfNeeded()
        }

    /** Extra line under the idle message, e.g. the passenger page address. */
    var castHint: String? = null
        set(value) {
            field = value
            drawIdleIfNeeded()
        }

    /** Set by the home screen so a tap on the video can also bring the controls back. */
    var onSurfaceTapped: (() -> Unit)? = null

    fun register() {
        player.onActiveChanged = { active ->
            if (active) {
                attachToPlayer()
            } else {
                drawIdleIfNeeded()
            }
        }
        carContext.getCarService(AppManager::class.java).setSurfaceCallback(this)
    }

    fun unregister() {
        player.onActiveChanged = null
        runCatching { carContext.getCarService(AppManager::class.java).setSurfaceCallback(null) }
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        log.d { "Surface available ${surfaceContainer.width}x${surfaceContainer.height} dpi=${surfaceContainer.dpi}" }
        container = surfaceContainer
        if (player.hasActivePlayer) attachToPlayer() else drawIdleIfNeeded()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        player.detachSurface(surfaceContainer.surface)
        if (container === surfaceContainer) container = null
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = visibleArea
        drawIdleIfNeeded()
    }

    override fun onStableAreaChanged(stableArea: Rect) = Unit

    override fun onClick(x: Float, y: Float) {
        if (player.hasActivePlayer) {
            player.togglePlayPause()
        }
        onSurfaceTapped?.invoke()
    }

    private fun attachToPlayer() {
        val c = container ?: return
        player.attachSurface(c.surface, c.width, c.height)
    }

    private fun drawIdleIfNeeded() {
        if (player.hasActivePlayer) return
        val c = container ?: return
        val surface: Surface = c.surface ?: return
        if (!surface.isValid) return
        try {
            val canvas = surface.lockCanvas(null)
            try {
                canvas.drawColor(Color.rgb(2, 4, 4))
                val area = visibleArea?.takeIf { !it.isEmpty } ?: Rect(0, 0, c.width, c.height)
                val scale = (c.dpi / 160f).coerceAtLeast(1f)
                val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 34f * scale
                    typeface = Typeface.DEFAULT_BOLD
                    textAlign = Paint.Align.CENTER
                }
                val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(170, 178, 178)
                    textSize = 16f * scale
                    textAlign = Paint.Align.CENTER
                }
                val cx = area.exactCenterX()
                val cy = area.exactCenterY()
                canvas.drawText("Nuvio", cx, cy - 8f * scale, titlePaint)
                canvas.drawText(idleMessage, cx, cy + 24f * scale, bodyPaint)
                castHint?.let { canvas.drawText(it, cx, cy + 50f * scale, bodyPaint) }
            } finally {
                surface.unlockCanvasAndPost(canvas)
            }
        } catch (error: Exception) {
            // The surface can still be connected to a codec for a moment after playback stops.
            log.d(error) { "Could not draw idle frame" }
        }
    }
}
