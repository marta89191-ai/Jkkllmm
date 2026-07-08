package com.autoplayer.fnf.detect

import android.graphics.Color
import java.nio.ByteBuffer

/**
 * Detects, per lane, when a note has reached the receptor by watching for a
 * bright/saturated flash at the receptor position.
 *
 * The algorithm keeps an adaptive per-lane baseline of brightness. When the
 * current brightness rises well above that baseline AND the patch is colorful
 * enough (high saturation), the lane is considered "hittable". A baseline is
 * used instead of a fixed threshold so it adapts to any FNF skin/mod.
 */
class NoteDetector(
    private val lanes: List<IntArray>,
    private val sensitivity: Float,
    private val minSaturation: Float,
    private val patchRadius: Int = 3,
) {
    private val baseline = FloatArray(lanes.size) { -1f }
    private val hsv = FloatArray(3)

    /**
     * @return a BooleanArray of size [lanes], true where the lane should be tapped.
     */
    fun detect(
        buffer: ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        width: Int,
        height: Int,
    ): BooleanArray {
        val result = BooleanArray(lanes.size)
        for (i in lanes.indices) {
            val cx = lanes[i][0]
            val cy = lanes[i][1]
            if (cx !in 0 until width || cy !in 0 until height) continue

            val (value, sat) = samplePatch(buffer, rowStride, pixelStride, width, height, cx, cy)

            val base = baseline[i]
            if (base < 0f) {
                baseline[i] = value
                continue
            }

            val lit = value > base * sensitivity && sat >= minSaturation
            result[i] = lit

            // Adapt the baseline slowly, but only while the lane is idle so a
            // sustained flash does not raise the baseline and cause misses.
            baseline[i] = if (lit) base else base * 0.9f + value * 0.1f
        }
        return result
    }

    private fun samplePatch(
        buffer: ByteBuffer,
        rowStride: Int,
        pixelStride: Int,
        width: Int,
        height: Int,
        cx: Int,
        cy: Int,
    ): Pair<Float, Float> {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0

        val xStart = (cx - patchRadius).coerceAtLeast(0)
        val xEnd = (cx + patchRadius).coerceAtMost(width - 1)
        val yStart = (cy - patchRadius).coerceAtLeast(0)
        val yEnd = (cy + patchRadius).coerceAtMost(height - 1)

        for (y in yStart..yEnd) {
            for (x in xStart..xEnd) {
                val offset = y * rowStride + x * pixelStride
                val r = buffer.get(offset).toInt() and 0xFF
                val g = buffer.get(offset + 1).toInt() and 0xFF
                val b = buffer.get(offset + 2).toInt() and 0xFF
                rSum += r
                gSum += g
                bSum += b
                count++
            }
        }
        if (count == 0) return 0f to 0f

        val r = (rSum / count).toInt()
        val g = (gSum / count).toInt()
        val b = (bSum / count).toInt()
        Color.RGBToHSV(r, g, b, hsv)
        val value = hsv[2]         // brightness 0..1
        val sat = hsv[1]           // saturation 0..1
        return value to sat
    }
}
