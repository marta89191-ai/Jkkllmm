package com.autoplayer.fnf.service

import android.annotation.SuppressLint
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.autoplayer.fnf.Prefs

/**
 * Shows a floating overlay with 4 draggable dots so the user can position them
 * exactly over the player's static arrows while the game is open, then save.
 */
class CalibrationOverlayService : Service() {

    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private val dots = mutableListOf<DotView>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        buildOverlay()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun buildOverlay() {
        val metrics = wm.currentWindowMetricsCompat()
        val w = metrics[0]
        val h = metrics[1]

        root = FrameLayout(this)

        val existing = Prefs.loadLanes(this, w, h)
        val labels = listOf("◄", "▼", "▲", "►")
        existing.forEachIndexed { i, p ->
            val dot = DotView(this, labels[i])
            val lp = FrameLayout.LayoutParams(DOT, DOT)
            lp.leftMargin = (p[0] - DOT / 2).coerceIn(0, w - DOT)
            lp.topMargin = (p[1] - DOT / 2).coerceIn(0, h - DOT)
            root.addView(dot, lp)
            dots.add(dot)
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.argb(200, 0, 0, 0))
            setPadding(24, 24, 24, 24)
        }
        panel.addView(TextView(this).apply {
            text = getString(com.autoplayer.fnf.R.string.calibrate_hint)
            setTextColor(Color.WHITE)
        })
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        row.addView(Button(this).apply {
            text = getString(com.autoplayer.fnf.R.string.save)
            setOnClickListener { save(w, h) }
        })
        row.addView(Button(this).apply {
            text = getString(com.autoplayer.fnf.R.string.cancel)
            setOnClickListener { stopSelf() }
        })
        panel.addView(row)

        val panelLp = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.BOTTOM }
        root.addView(panel, panelLp)

        wm.addView(root, overlayParams())
    }

    private fun save(w: Int, h: Int) {
        val points = dots.map { dot ->
            val lp = dot.layoutParams as FrameLayout.LayoutParams
            intArrayOf(
                (lp.leftMargin + DOT / 2).coerceIn(0, w - 1),
                (lp.topMargin + DOT / 2).coerceIn(0, h - 1),
            )
        }
        Prefs.saveLanes(this, points)
        Toast.makeText(this, "Calibración guardada", Toast.LENGTH_SHORT).show()
        stopSelf()
    }

    override fun onDestroy() {
        try {
            wm.removeView(root)
        } catch (_: Throwable) {
        }
        super.onDestroy()
    }

    private fun overlayParams(): WindowManager.LayoutParams {
        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        )
    }

    private fun WindowManager.currentWindowMetricsCompat(): IntArray {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = currentWindowMetrics.bounds
            intArrayOf(b.width(), b.height())
        } else {
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            defaultDisplay.getRealMetrics(m)
            intArrayOf(m.widthPixels, m.heightPixels)
        }
    }

    /** A draggable circular marker. */
    @SuppressLint("ViewConstructor", "ClickableViewAccessibility")
    private class DotView(context: Context, label: String) : TextView(context) {
        private var downX = 0f
        private var downY = 0f
        private var startLeft = 0
        private var startTop = 0

        init {
            text = label
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setBackgroundColor(Color.argb(180, 220, 30, 120))
            setOnTouchListener { v, e ->
                val lp = v.layoutParams as FrameLayout.LayoutParams
                when (e.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downX = e.rawX
                        downY = e.rawY
                        startLeft = lp.leftMargin
                        startTop = lp.topMargin
                    }
                    MotionEvent.ACTION_MOVE -> {
                        lp.leftMargin = (startLeft + (e.rawX - downX)).toInt()
                        lp.topMargin = (startTop + (e.rawY - downY)).toInt()
                        v.layoutParams = lp
                    }
                }
                true
            }
        }
    }

    companion object {
        private const val DOT = 120
    }
}
