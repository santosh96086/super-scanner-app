package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PointF
import com.example.data.model.ScanFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.hypot

object ScanImageProcessor {

    /**
     * Heuristic edge detection: finds a bounding inset approximating document margins
     * by scanning high-luminance contrast rows/cols on a downscaled copy.
     * Falls back cleanly to a 5% margin so user can always drag all 4 corners manually.
     */
    suspend fun detectDocumentCorners(bitmap: Bitmap): List<PointF> = withContext(Dispatchers.Default) {
        val defaultCorners = listOf(
            PointF(0.06f, 0.06f),
            PointF(0.94f, 0.06f),
            PointF(0.94f, 0.94f),
            PointF(0.06f, 0.94f)
        )
        try {
            val w = 120
            val h = (120f * bitmap.height / bitmap.width.coerceAtLeast(1)).toInt().coerceIn(80, 200)
            val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
            var minX = w
            var minY = h
            var maxX = 0
            var maxY = 0
            var brightCount = 0
            for (y in 4 until h - 4) {
                for (x in 4 until w - 4) {
                    val c = small.getPixel(x, y)
                    val lum = (Color.red(c) * 0.299 + Color.green(c) * 0.587 + Color.blue(c) * 0.114)
                    if (lum > 155) {
                        brightCount++
                        if (x < minX) minX = x
                        if (y < minY) minY = y
                        if (x > maxX) maxX = x
                        if (y > maxY) maxY = y
                    }
                }
            }
            val ratio = brightCount.toFloat() / (w * h)
            if (ratio in 0.18f..0.92f && maxX - minX > w * 0.35f && maxY - minY > h * 0.35f) {
                val l = (minX.toFloat() / w).coerceIn(0.02f, 0.25f)
                val t = (minY.toFloat() / h).coerceIn(0.02f, 0.25f)
                val r = (maxX.toFloat() / w).coerceIn(0.75f, 0.98f)
                val b = (maxY.toFloat() / h).coerceIn(0.75f, 0.98f)
                listOf(PointF(l, t), PointF(r, t), PointF(r, b), PointF(l, b))
            } else defaultCorners
        } catch (_: Exception) {
            defaultCorners
        }
    }

    /**
     * Warps quadrilateral (normalized 0..1 TL, TR, BR, BL) into a clean upright rectangle
     * using Android's Matrix.setPolyToPoly perspective transformation.
     */
    suspend fun cropPerspective(bitmap: Bitmap, corners: List<PointF>): Bitmap =
        withContext(Dispatchers.IO) {
            if (corners.size != 4) return@withContext bitmap
            val bw = bitmap.width.toFloat()
            val bh = bitmap.height.toFloat()
            val tl = PointF(corners[0].x * bw, corners[0].y * bh)
            val tr = PointF(corners[1].x * bw, corners[1].y * bh)
            val br = PointF(corners[2].x * bw, corners[2].y * bh)
            val bl = PointF(corners[3].x * bw, corners[3].y * bh)

            val outW = maxOf(hypot(tr.x - tl.x, tr.y - tl.y), hypot(br.x - bl.x, br.y - bl.y))
                .toInt().coerceIn(200, bitmap.width.coerceAtLeast(200))
            val outH = maxOf(hypot(bl.x - tl.x, bl.y - tl.y), hypot(br.x - tr.x, br.y - tr.y))
                .toInt().coerceIn(200, bitmap.height.coerceAtLeast(200))

            val src = floatArrayOf(tl.x, tl.y, tr.x, tr.y, br.x, br.y, bl.x, bl.y)
            val dst = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
            val matrix = Matrix()
            val ok = matrix.setPolyToPoly(src, 0, dst, 0, 4)
            if (!ok) return@withContext bitmap

            val out = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(bitmap, matrix, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            out
        }

    suspend fun applyEnhancements(
        source: Bitmap,
        filter: ScanFilter,
        brightness: Float = 0f, // -50..50
        contrast: Float = 1f,   // 0.6..1.8
        sharpness: Float = 0f,  // 0..1
        rotationDeg: Int = 0
    ): Bitmap = withContext(Dispatchers.IO) {
        val base = if (rotationDeg % 360 != 0) PdfEngine.rotateBitmap(source, rotationDeg.toFloat()) else source
        val out = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        val cm = ColorMatrix()
        when (filter) {
            ScanFilter.ORIGINAL -> { /* neutral */ }
            ScanFilter.HD_COLOR -> {
                cm.setSaturation(1.22f)
                val boost = 1.15f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    boost, 0f, 0f, 0f, 6f,
                    0f, boost, 0f, 0f, 6f,
                    0f, 0f, boost, 0f, 6f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            ScanFilter.ENHANCED -> {
                cm.setSaturation(1.05f)
                val c = 1.32f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, -25f,
                    0f, c, 0f, 0f, -25f,
                    0f, 0f, c, 0f, -25f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            ScanFilter.GRAYSCALE -> cm.setSaturation(0f)
            ScanFilter.BLACK_WHITE -> {
                cm.setSaturation(0f)
                val c = 2.6f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, -200f,
                    0f, c, 0f, 0f, -200f,
                    0f, 0f, c, 0f, -200f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
            ScanFilter.SHADOW_REMOVE -> {
                val c = 1.45f
                cm.postConcat(ColorMatrix(floatArrayOf(
                    c, 0f, 0f, 0f, 18f,
                    0f, c, 0f, 0f, 18f,
                    0f, 0f, c, 0f, 18f,
                    0f, 0f, 0f, 1f, 0f
                )))
            }
        }

        // User brightness + contrast + subtle sharpness contrast bump
        val effContrast = (contrast + sharpness * 0.25f).coerceIn(0.5f, 2.5f)
        val effBright = brightness * 1.6f + (1f - effContrast) * 128f
        cm.postConcat(ColorMatrix(floatArrayOf(
            effContrast, 0f, 0f, 0f, effBright,
            0f, effContrast, 0f, 0f, effBright,
            0f, 0f, effContrast, 0f, effBright,
            0f, 0f, 0f, 1f, 0f
        )))

        paint.colorFilter = ColorMatrixColorFilter(cm)
        canvas.drawBitmap(base, 0f, 0f, paint)
        out
    }

    suspend fun saveImage(bitmap: Bitmap, destFile: File, format: Bitmap.CompressFormat, quality: Int = 95): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                destFile.parentFile?.mkdirs()
                FileOutputStream(destFile).use { bitmap.compress(format, quality, it) }
                Result.success(destFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
