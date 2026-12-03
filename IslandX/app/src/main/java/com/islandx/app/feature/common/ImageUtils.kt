package com.islandx.app.feature.common

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.util.LruCache

object ImageUtils {

    private val appIconCache = object : LruCache<String, Bitmap>(32) {}
    private val appLabelCache = object : LruCache<String, String>(48) {}
    private val appAccentCache = object : LruCache<String, Int>(48) {}

    fun clearCaches() {
        appIconCache.evictAll()
        appLabelCache.evictAll()
        appAccentCache.evictAll()
    }

    fun getAppLabel(context: Context, packageName: String, fallback: String): String {
        if (packageName.isBlank()) return fallback
        appLabelCache.get(packageName)?.let { return it }
        return try {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            val label = pm.getApplicationLabel(info).toString().trim().ifBlank { fallback }
            appLabelCache.put(packageName, label)
            label
        } catch (_: Exception) {
            fallback
        }
    }

    fun getAppAccentArgb(packageName: String, iconBitmap: Bitmap?): Int? {
        if (packageName.isBlank()) return extractVividAccentArgb(iconBitmap)
        appAccentCache.get(packageName)?.let { return it }
        val accent = extractVividAccentArgb(iconBitmap) ?: return null
        appAccentCache.put(packageName, accent)
        return accent
    }

    private fun ensureSoftwareBitmap(source: Bitmap): Pair<Bitmap, Boolean> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            val soft = source.copy(Bitmap.Config.ARGB_8888, false) ?: return source to false
            return soft to true
        }
        return source to false
    }

    fun scaleDownBitmap(source: Bitmap?, maxSizePx: Int = 128): Bitmap? {
        if (source == null || source.isRecycled) return null
        val w = source.width
        val h = source.height
        if (w <= 0 || h <= 0) return null
        val (softSrc, createdSoftCopy) = ensureSoftwareBitmap(source)
        return try {
            if (w <= maxSizePx && h <= maxSizePx) {
                if (createdSoftCopy) {
                    softSrc
                } else {
                    softSrc.copy(Bitmap.Config.ARGB_8888, false)
                }
            } else {
                val ratio = maxSizePx.toFloat() / maxOf(w, h).toFloat()
                val targetW = (w * ratio).toInt().coerceAtLeast(1)
                val targetH = (h * ratio).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(softSrc, targetW, targetH, true)
                if (createdSoftCopy && scaled !== softSrc) softSrc.recycle()
                scaled
            }
        } catch (_: Throwable) {
            if (createdSoftCopy && !softSrc.isRecycled) softSrc.recycle()
            null
        }
    }

    fun decodeBoundedUriBitmap(context: Context, uri: Uri, maxSizePx: Int = 192): Bitmap? {
        return try {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val size = info.size
                val maxDim = maxOf(size.width, size.height)
                if (maxDim > maxSizePx && maxDim > 0) {
                    val ratio = maxSizePx.toFloat() / maxDim.toFloat()
                    val tw = (size.width * ratio).toInt().coerceAtLeast(1)
                    val th = (size.height * ratio).toInt().coerceAtLeast(1)
                    decoder.setTargetSize(tw, th)
                }
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun getAppIconBitmap(context: Context, packageName: String, sizePx: Int = 64): Bitmap? {
        if (packageName.isBlank()) return null
        val cacheKey = "$packageName|$sizePx"
        appIconCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return cached
            appIconCache.remove(cacheKey)
        }
        return try {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            drawableToBitmap(drawable, sizePx)?.also { bmp ->
                appIconCache.put(cacheKey, bmp)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun drawableToBitmap(drawable: Drawable?, sizePx: Int = 72): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return scaleDownBitmap(drawable.bitmap, sizePx)
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: sizePx
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: sizePx
        val target = minOf(maxOf(w, h), sizePx).coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(target, target, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, target, target)
        drawable.draw(canvas)
        return bitmap
    }

    /**
     * Extracts a vivid, readable accent color from a downsampled bitmap
     * for subtle glass-rim glow without adding heavyweight Palette dependencies.
     */
    fun extractVividAccentArgb(bitmap: Bitmap?): Int? {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val (softSrc, createdSoftCopy) = ensureSoftwareBitmap(bitmap)
        val sample = try {
            Bitmap.createScaledBitmap(softSrc, 16, 16, true)
        } catch (_: Throwable) {
            if (createdSoftCopy && !softSrc.isRecycled) softSrc.recycle()
            return null
        }
        if (createdSoftCopy && sample !== softSrc && !softSrc.isRecycled) {
            softSrc.recycle()
        }

        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)
        if (sample !== bitmap) {
            sample.recycle()
        }

        val hsv = FloatArray(3)
        var bestScore = -1f
        var bestColor: Int? = null
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0

        for (pixel in pixels) {
            if (Color.alpha(pixel) < 128) continue
            val r = Color.red(pixel)
            val g = Color.green(pixel)
            val b = Color.blue(pixel)
            rSum += r
            gSum += g
            bSum += b
            count++

            Color.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val valB = hsv[2]
            // Prefer colorful, reasonably bright pixels (avoid pitch black & washed white)
            if (valB in 0.25f..0.95f && sat > 0.2f) {
                val score = sat * 2.2f + (1f - kotlin.math.abs(valB - 0.65f))
                if (score > bestScore) {
                    bestScore = score
                    bestColor = pixel
                }
            }
        }

        if (bestColor != null) return bestColor
        if (count == 0) return null
        val avgR = (rSum / count).toInt().coerceIn(70, 235)
        val avgG = (gSum / count).toInt().coerceIn(70, 235)
        val avgB = (bSum / count).toInt().coerceIn(70, 235)
        return Color.rgb(avgR, avgG, avgB)
    }

    /**
     * Samples a complementary secondary tint from the opposite diagonal quadrant of the artwork
     * so lightweight GRADIENT ambient mode blends two natural cover tones.
     */
    fun extractSecondaryAccentArgb(bitmap: Bitmap?): Int? {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
        val (softSrc, createdSoftCopy) = ensureSoftwareBitmap(bitmap)
        val sample = try {
            Bitmap.createScaledBitmap(softSrc, 12, 12, true)
        } catch (_: Throwable) {
            if (createdSoftCopy && !softSrc.isRecycled) softSrc.recycle()
            return null
        }
        if (createdSoftCopy && sample !== softSrc && !softSrc.isRecycled) {
            softSrc.recycle()
        }

        val w = sample.width
        val h = sample.height
        val pixels = IntArray(w * h)
        sample.getPixels(pixels, 0, w, 0, 0, w, h)
        if (sample !== bitmap) {
            sample.recycle()
        }

        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0
        for (y in 6 until h) {
            val rowOff = y * w
            for (x in 6 until w) {
                val px = pixels[rowOff + x]
                if (Color.alpha(px) < 128) continue
                rSum += Color.red(px)
                gSum += Color.green(px)
                bSum += Color.blue(px)
                count++
            }
        }
        if (count == 0) return null
        return Color.rgb(
            (rSum / count).toInt().coerceIn(48, 220),
            (gSum / count).toInt().coerceIn(48, 220),
            (bSum / count).toInt().coerceIn(48, 220)
        )
    }

    /**
     * Builds an ultra-lightweight pre-blurred 180x110 backdrop bitmap ONCE per track/thumbnail update.
     * Preserves cover art 16:9 geometry and vivid aesthetics with zero per-frame RenderEffect blur shader allocations.
     */
    fun createAmbientBackdrop(
        source: Bitmap?,
        targetWidth: Int = 180,
        targetHeight: Int = 110,
        radius: Int = 8
    ): Bitmap? {
        if (source == null || source.isRecycled || source.width <= 0 || source.height <= 0) return null
        val (softSrc, createdSoftCopy) = ensureSoftwareBitmap(source)
        val w = targetWidth.coerceIn(60, 240)
        val h = targetHeight.coerceIn(40, 160)
        val scaled = try {
            Bitmap.createScaledBitmap(softSrc, w, h, true)
        } catch (_: Throwable) {
            if (createdSoftCopy && !softSrc.isRecycled) softSrc.recycle()
            return null
        }
        if (createdSoftCopy && scaled !== softSrc && !softSrc.isRecycled) {
            softSrc.recycle()
        }
        val n = w * h
        val srcPx = IntArray(n)
        val dstPx = IntArray(n)
        scaled.getPixels(srcPx, 0, w, 0, 0, w, h)
        if (scaled !== source && !scaled.isRecycled) scaled.recycle()

        // Two separable H+V box passes approximate a smooth Gaussian glow
        repeat(2) {
            boxBlurHorizontal(srcPx, dstPx, w, h, radius)
            boxBlurVertical(dstPx, srcPx, w, h, radius)
        }

        return Bitmap.createBitmap(srcPx, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun boxBlurHorizontal(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val diam = r * 2 + 1
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                var rAcc = 0
                var gAcc = 0
                var bAcc = 0
                for (dx in -r..r) {
                    val px = src[rowOff + (x + dx).coerceIn(0, w - 1)]
                    rAcc += (px ushr 16) and 0xFF
                    gAcc += (px ushr 8) and 0xFF
                    bAcc += px and 0xFF
                }
                dst[rowOff + x] = (0xFF shl 24) or ((rAcc / diam) shl 16) or ((gAcc / diam) shl 8) or (bAcc / diam)
            }
        }
    }

    private fun boxBlurVertical(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int) {
        val diam = r * 2 + 1
        for (x in 0 until w) {
            for (y in 0 until h) {
                var rAcc = 0
                var gAcc = 0
                var bAcc = 0
                for (dy in -r..r) {
                    val sy = (y + dy).coerceIn(0, h - 1)
                    val px = src[sy * w + x]
                    rAcc += (px ushr 16) and 0xFF
                    gAcc += (px ushr 8) and 0xFF
                    bAcc += px and 0xFF
                }
                dst[y * w + x] = (0xFF shl 24) or ((rAcc / diam) shl 16) or ((gAcc / diam) shl 8) or (bAcc / diam)
            }
        }
    }
}
