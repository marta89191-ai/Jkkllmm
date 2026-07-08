package com.autoplayer.fnf

import android.content.Context

/**
 * Persists the 4 receptor calibration points (screen coordinates of the player's
 * static arrows) plus detection tuning parameters.
 */
object Prefs {
    private const val FILE = "fnf_autoplayer_prefs"

    private const val KEY_CALIBRATED = "calibrated"
    private const val KEY_PREFIX_X = "lane_x_"
    private const val KEY_PREFIX_Y = "lane_y_"

    private const val KEY_SENSITIVITY = "sensitivity"
    private const val KEY_MIN_SAT = "min_sat"
    private const val KEY_DEBOUNCE = "debounce_ms"

    const val LANES = 4

    fun isCalibrated(ctx: Context): Boolean =
        prefs(ctx).getBoolean(KEY_CALIBRATED, false)

    fun saveLanes(ctx: Context, points: List<IntArray>) {
        val e = prefs(ctx).edit()
        points.forEachIndexed { i, p ->
            e.putInt(KEY_PREFIX_X + i, p[0])
            e.putInt(KEY_PREFIX_Y + i, p[1])
        }
        e.putBoolean(KEY_CALIBRATED, true)
        e.apply()
    }

    /** Returns the 4 lane points, or a sensible default spread if not calibrated. */
    fun loadLanes(ctx: Context, screenW: Int, screenH: Int): List<IntArray> {
        if (!isCalibrated(ctx)) return defaultLanes(screenW, screenH)
        return (0 until LANES).map {
            intArrayOf(
                prefs(ctx).getInt(KEY_PREFIX_X + it, 0),
                prefs(ctx).getInt(KEY_PREFIX_Y + it, 0)
            )
        }
    }

    /**
     * Default layout: player receptors on the RIGHT half near the top,
     * which matches base Friday Night Funkin' landscape layout.
     */
    fun defaultLanes(screenW: Int, screenH: Int): List<IntArray> {
        val y = (screenH * 0.14f).toInt()
        val startX = screenW * 0.55f
        val gap = screenW * 0.10f
        return (0 until LANES).map {
            intArrayOf((startX + gap * it).toInt(), y)
        }
    }

    fun sensitivity(ctx: Context): Float =
        prefs(ctx).getFloat(KEY_SENSITIVITY, 1.35f)

    fun setSensitivity(ctx: Context, v: Float) =
        prefs(ctx).edit().putFloat(KEY_SENSITIVITY, v).apply()

    fun minSaturation(ctx: Context): Float =
        prefs(ctx).getFloat(KEY_MIN_SAT, 0.35f)

    fun debounceMs(ctx: Context): Long =
        prefs(ctx).getLong(KEY_DEBOUNCE, 80L)

    private fun prefs(ctx: Context) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
