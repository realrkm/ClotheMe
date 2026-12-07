package com.clotheme.core.ml

import android.graphics.Bitmap
import android.graphics.Color
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Offline on-device garment background removal, cropping, and dominant color extraction.
 * Allows users to import and prepare wardrobe items even without internet connectivity.
 */
object OfflineGarmentProcessor {

    data class OfflineCutoutResult(
        val cutoutBitmap: Bitmap,
        val dominantColors: List<String>,
    )

    fun extractForegroundCutout(source: Bitmap, colorThreshold: Float = 32f): OfflineCutoutResult {
        val scaled = scaleDown(source, 768)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        // Estimate background RGB from corners
        val corners = intArrayOf(
            pixels[0],
            pixels[w - 1],
            pixels[(h - 1) * w],
            pixels[h * w - 1],
        )
        var bgR = 0f
        var bgG = 0f
        var bgB = 0f
        for (c in corners) {
            bgR += Color.red(c)
            bgG += Color.green(c)
            bgB += Color.blue(c)
        }
        bgR /= 4f
        bgG /= 4f
        bgB /= 4f

        val isBg = BooleanArray(w * h)
        val visited = BooleanArray(w * h)
        val queue = ArrayDeque<Int>()

        fun colorDist(pixel: Int): Float {
            val dr = Color.red(pixel) - bgR
            val dg = Color.green(pixel) - bgG
            val db = Color.blue(pixel) - bgB
            return sqrt(dr * dr + dg * dg + db * db)
        }

        fun trySeed(idx: Int) {
            if (!visited[idx] && colorDist(pixels[idx]) <= colorThreshold) {
                visited[idx] = true
                isBg[idx] = true
                queue.add(idx)
            }
        }

        for (x in 0 until w) {
            trySeed(x)
            trySeed((h - 1) * w + x)
        }
        for (y in 0 until h) {
            trySeed(y * w)
            trySeed(y * w + (w - 1))
        }

        val expandedThreshold = colorThreshold * 1.15f
        while (queue.isNotEmpty()) {
            val idx = queue.removeFirst()
            val x = idx % w
            val y = idx / w
            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x < w - 1) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y < h - 1) idx + w else -1,
            )
            for (n in neighbors) {
                if (n >= 0 && !visited[n] && colorDist(pixels[n]) <= expandedThreshold) {
                    visited[n] = true
                    isBg[n] = true
                    queue.add(n)
                }
            }
        }

        var minX = w
        var minY = h
        var maxX = 0
        var maxY = 0
        val outPixels = IntArray(w * h)
        for (i in pixels.indices) {
            if (isBg[i]) {
                outPixels[i] = Color.TRANSPARENT
            } else {
                outPixels[i] = pixels[i]
                val x = i % w
                val y = i / w
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }

        val fullOut = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        fullOut.setPixels(outPixels, 0, w, 0, 0, w, h)

        val cropped = if (maxX > minX + 16 && maxY > minY + 16) {
            val pad = 8
            val cx = max(0, minX - pad)
            val cy = max(0, minY - pad)
            val cw = min(w - cx, (maxX - minX + 1) + pad * 2)
            val ch = min(h - cy, (maxY - minY + 1) + pad * 2)
            Bitmap.createBitmap(fullOut, cx, cy, cw, ch)
        } else {
            fullOut
        }

        val colors = extractDominantHexColors(cropped)
        return OfflineCutoutResult(cutoutBitmap = cropped, dominantColors = colors)
    }

    fun extractDominantHexColors(bitmap: Bitmap, topK: Int = 3): List<String> {
        val sample = scaleDown(bitmap, 72)
        val counts = HashMap<Int, Int>()
        for (y in 0 until sample.height) {
            for (x in 0 until sample.width) {
                val p = sample.getPixel(x, y)
                if (Color.alpha(p) < 128) continue
                val qr = ((Color.red(p) / 24) * 24 + 12).coerceIn(0, 255)
                val qg = ((Color.green(p) / 24) * 24 + 12).coerceIn(0, 255)
                val qb = ((Color.blue(p) / 24) * 24 + 12).coerceIn(0, 255)
                val bucket = Color.rgb(qr, qg, qb)
                counts[bucket] = (counts[bucket] ?: 0) + 1
            }
        }
        val sorted = counts.entries.sortedByDescending { it.value }
        val chosen = mutableListOf<Int>()
        for ((color, _) in sorted) {
            val distinct = chosen.all { existing ->
                val dr = Color.red(color) - Color.red(existing)
                val dg = Color.green(color) - Color.green(existing)
                val db = Color.blue(color) - Color.blue(existing)
                dr * dr + dg * dg + db * db >= 40 * 40
            }
            if (distinct) {
                chosen.add(color)
            }
            if (chosen.size >= topK) break
        }
        return chosen.map { String.format("#%02X%02X%02X", Color.red(it), Color.green(it), Color.blue(it)) }
    }

    fun scaleDown(bitmap: Bitmap, maxSide: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        val nw = max(1, (bitmap.width * ratio).roundToInt())
        val nh = max(1, (bitmap.height * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }
}
