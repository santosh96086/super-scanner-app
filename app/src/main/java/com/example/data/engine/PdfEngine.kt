package com.example.data.engine

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream

data class PdfPageSpec(
    val sourceFile: File,
    val sourcePageIndex: Int, // -1 means blank page, -2 means imageFile
    val rotationDeg: Int = 0,
    val imageFile: File? = null
)

data class PdfOverlayItem(
    val pageIndex: Int,
    val type: String, // TEXT, WATERMARK, HIGHLIGHT, UNDERLINE, STRIKETHROUGH, NOTE, SIGNATURE, IMAGE
    val content: String = "",
    val xFraction: Float = 0.1f,
    val yFraction: Float = 0.2f,
    val widthFraction: Float = 0.35f,
    val colorInt: Int = Color.parseColor("#1D4ED8"),
    val bitmap: Bitmap? = null,
    val rotationDeg: Float = 0f
)

data class CompressionResult(
    val outputFile: File,
    val originalBytes: Long,
    val compressedBytes: Long,
    val pageCount: Int
)

object PdfEngine {

    fun getPageCount(file: File): Int = try {
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PdfRenderer(pfd).use { it.pageCount }
        }
    } catch (_: Exception) {
        0
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidth: Int = 1080,
        rotationDeg: Int = 0
    ): Bitmap? = withContext(Dispatchers.IO) {
        try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withContext null
                    renderer.openPage(pageIndex).use { page ->
                        val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                        val w = targetWidth.coerceIn(120, 2400)
                        val h = (w * aspect).toInt().coerceIn(120, 3200)
                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        if (rotationDeg % 360 != 0) rotateBitmap(bmp, rotationDeg.toFloat()) else bmp
                    }
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun renderThumbnails(file: File, maxPages: Int = 40, width: Int = 220): List<Bitmap?> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<Bitmap?>()
            try {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val count = renderer.pageCount.coerceAtMost(maxPages)
                        for (i in 0 until count) {
                            renderer.openPage(i).use { page ->
                                val aspect = page.height.toFloat() / page.width.coerceAtLeast(1).toFloat()
                                val h = (width * aspect).toInt().coerceIn(80, 400)
                                val bmp = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888)
                                bmp.eraseColor(Color.WHITE)
                                page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                out += bmp
                            }
                        }
                    }
                }
            } catch (_: Exception) {}
            out
        }

    fun rotateBitmap(source: Bitmap, degrees: Float): Bitmap {
        val m = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(source, 0, 0, source.width, source.height, m, true)
    }

    suspend fun createPdfFromBitmaps(
        bitmaps: List<Bitmap>,
        outputFile: File,
        jpegQuality: Int = 88,
        watermark: String = "",
        addPageNumbers: Boolean = false
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val doc = PdfDocument()
            bitmaps.forEachIndexed { idx, rawBmp ->
                val scaled = compressBitmapInMemory(rawBmp, maxDim = 2200, quality = jpegQuality)
                val pageW = 595 // A4 pt
                val pageH = ((pageW.toFloat() / scaled.width.coerceAtLeast(1)) * scaled.height)
                    .toInt().coerceIn(420, 1200)
                val info = PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create()
                val page = doc.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                canvas.drawBitmap(scaled, null, RectF(0f, 0f, pageW.toFloat(), pageH.toFloat()), null)
                if (watermark.isNotBlank()) drawWatermark(canvas, watermark, pageW, pageH)
                if (addPageNumbers) drawPageNumber(canvas, idx + 1, bitmaps.size, pageW, pageH)
                doc.finishPage(page)
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { doc.writeTo(it) }
            doc.close()
            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun buildFromPageSpecs(
        specs: List<PdfPageSpec>,
        outputFile: File,
        overlays: List<PdfOverlayItem> = emptyList(),
        watermark: String = "",
        addPageNumbers: Boolean = false,
        landscape: Boolean = false,
        jpegQuality: Int = 85,
        maxRenderWidth: Int = 1400
    ): Result<File> = withContext(Dispatchers.IO) {
        if (specs.isEmpty()) return@withContext Result.failure(IllegalArgumentException("No pages selected"))
        try {
            val pdfDoc = PdfDocument()
            specs.forEachIndexed { outIdx, spec ->
                val baseW = if (landscape) 842 else 595
                val baseH = if (landscape) 595 else 842
                val info = PdfDocument.PageInfo.Builder(baseW, baseH, outIdx + 1).create()
                val page = pdfDoc.startPage(info)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                when (spec.sourcePageIndex) {
                    -1 -> { /* blank white page */ }
                    -2 -> {
                        val imgFile = spec.imageFile
                        if (imgFile != null && imgFile.exists()) {
                            val bmp = android.graphics.BitmapFactory.decodeFile(imgFile.absolutePath)
                            if (bmp != null) {
                                val rotated = if (spec.rotationDeg % 360 != 0) rotateBitmap(bmp, spec.rotationDeg.toFloat()) else bmp
                                val compressed = compressBitmapInMemory(rotated, maxRenderWidth, jpegQuality)
                                drawFitBitmap(canvas, compressed, baseW, baseH, margin = 16f)
                            }
                        }
                    }
                    else -> {
                        val rendered = renderPage(spec.sourceFile, spec.sourcePageIndex, maxRenderWidth, spec.rotationDeg)
                        if (rendered != null) {
                            val compressed = compressBitmapInMemory(rendered, maxRenderWidth, jpegQuality)
                            drawFitBitmap(canvas, compressed, baseW, baseH, margin = 0f)
                        }
                    }
                }

                // Draw overlays targeting this page
                overlays.filter { it.pageIndex == outIdx }.forEach { overlay ->
                    drawOverlay(canvas, overlay, baseW, baseH)
                }

                if (watermark.isNotBlank()) drawWatermark(canvas, watermark, baseW, baseH)
                if (addPageNumbers) drawPageNumber(canvas, outIdx + 1, specs.size, baseW, baseH)
                pdfDoc.finishPage(page)
            }
            outputFile.parentFile?.mkdirs()
            FileOutputStream(outputFile).use { pdfDoc.writeTo(it) }
            pdfDoc.close()
            Result.success(outputFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun mergePdfs(files: List<File>, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            val specs = mutableListOf<PdfPageSpec>()
            files.forEach { file ->
                val count = getPageCount(file)
                for (i in 0 until count) {
                    specs += PdfPageSpec(sourceFile = file, sourcePageIndex = i)
                }
            }
            buildFromPageSpecs(specs, outputFile)
        }

    suspend fun splitPdf(
        sourceFile: File,
        selectedIndices: List<Int>,
        outputFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        val specs = selectedIndices.sorted().distinct().map {
            PdfPageSpec(sourceFile = sourceFile, sourcePageIndex = it)
        }
        buildFromPageSpecs(specs, outputFile)
    }

    suspend fun compressPdf(
        sourceFile: File,
        outputFile: File,
        jpegQuality: Int,
        maxDimension: Int
    ): Result<CompressionResult> = withContext(Dispatchers.IO) {
        try {
            val origBytes = sourceFile.length()
            val count = getPageCount(sourceFile)
            if (count <= 0) return@withContext Result.failure(IllegalStateException("Invalid PDF file"))
            val specs = (0 until count).map { PdfPageSpec(sourceFile, it) }
            val buildResult = buildFromPageSpecs(
                specs = specs,
                outputFile = outputFile,
                jpegQuality = jpegQuality.coerceIn(15, 95),
                maxRenderWidth = maxDimension.coerceIn(500, 2400)
            )
            buildResult.fold(
                onSuccess = { out ->
                    Result.success(
                        CompressionResult(
                            outputFile = out,
                            originalBytes = origBytes,
                            compressedBytes = out.length(),
                            pageCount = count
                        )
                    )
                },
                onFailure = { Result.failure(it) }
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun exportPdfToImages(
        sourceFile: File,
        outputDir: File,
        format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG
    ): Result<List<File>> = withContext(Dispatchers.IO) {
        try {
            outputDir.mkdirs()
            val count = getPageCount(sourceFile)
            val ext = if (format == Bitmap.CompressFormat.PNG) "png" else "jpg"
            val files = mutableListOf<File>()
            for (i in 0 until count) {
                val bmp = renderPage(sourceFile, i, targetWidth = 1400) ?: continue
                val f = File(outputDir, "${sourceFile.nameWithoutExtension}_page_${i + 1}.$ext")
                FileOutputStream(f).use { bmp.compress(format, 92, it) }
                files += f
            }
            Result.success(files)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun compressBitmapInMemory(src: Bitmap, maxDim: Int, quality: Int): Bitmap {
        val ratio = maxDim.toFloat() / maxOf(src.width, src.height).coerceAtLeast(1).toFloat()
        val resized = if (ratio < 1f) {
            Bitmap.createScaledBitmap(
                src,
                (src.width * ratio).toInt().coerceAtLeast(1),
                (src.height * ratio).toInt().coerceAtLeast(1),
                true
            )
        } else src
        val baos = ByteArrayOutputStream()
        resized.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(15, 95), baos)
        val bytes = baos.toByteArray()
        return android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: resized
    }

    private fun drawFitBitmap(canvas: Canvas, bmp: Bitmap, pageW: Int, pageH: Int, margin: Float) {
        val availW = pageW - margin * 2
        val availH = pageH - margin * 2
        val scale = minOf(availW / bmp.width.coerceAtLeast(1), availH / bmp.height.coerceAtLeast(1))
        val drawW = bmp.width * scale
        val drawH = bmp.height * scale
        val left = (pageW - drawW) / 2f
        val top = (pageH - drawH) / 2f
        canvas.drawBitmap(bmp, Rect(0, 0, bmp.width, bmp.height), RectF(left, top, left + drawW, top + drawH), null)
    }

    private fun drawOverlay(canvas: Canvas, item: PdfOverlayItem, pageW: Int, pageH: Int) {
        val x = item.xFraction * pageW
        val y = item.yFraction * pageH
        when (item.type) {
            "TEXT" -> {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = item.colorInt
                    textSize = 16f
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                canvas.drawText(item.content, x, y, p)
            }
            "NOTE" -> {
                val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FEF08A") }
                val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#CA8A04")
                    style = Paint.Style.STROKE
                    strokeWidth = 1.5f
                }
                val rect = RectF(x, y, (x + 170f).coerceAtMost(pageW - 12f), (y + 52f).coerceAtMost(pageH - 12f))
                canvas.drawRoundRect(rect, 6f, 6f, bg)
                canvas.drawRoundRect(rect, 6f, 6f, border)
                val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#713F12")
                    textSize = 11f
                }
                canvas.drawText(item.content.take(36), rect.left + 8f, rect.top + 28f, tp)
            }
            "HIGHLIGHT" -> {
                val p = Paint().apply {
                    color = Color.argb(95, 250, 204, 21)
                    style = Paint.Style.FILL
                }
                canvas.drawRect(x, y - 14f, (x + pageW * item.widthFraction).coerceAtMost(pageW - 10f), y + 6f, p)
            }
            "UNDERLINE" -> {
                val p = Paint().apply {
                    color = item.colorInt
                    strokeWidth = 2.2f
                }
                canvas.drawLine(x, y + 3f, (x + pageW * item.widthFraction).coerceAtMost(pageW - 10f), y + 3f, p)
            }
            "STRIKETHROUGH" -> {
                val p = Paint().apply {
                    color = Color.parseColor("#DC2626")
                    strokeWidth = 2.2f
                }
                canvas.drawLine(x, y - 5f, (x + pageW * item.widthFraction).coerceAtMost(pageW - 10f), y - 5f, p)
            }
            "WATERMARK" -> drawWatermark(canvas, item.content, pageW, pageH)
            "SIGNATURE", "IMAGE" -> {
                val bmp = item.bitmap ?: return
                val drawW = pageW * item.widthFraction.coerceIn(0.12f, 0.7f)
                val drawH = drawW * (bmp.height.toFloat() / bmp.width.coerceAtLeast(1))
                canvas.save()
                canvas.rotate(item.rotationDeg, x + drawW / 2f, y + drawH / 2f)
                canvas.drawBitmap(bmp, null, RectF(x, y, x + drawW, y + drawH), null)
                canvas.restore()
            }
        }
    }

    private fun drawWatermark(canvas: Canvas, text: String, pageW: Int, pageH: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(46, 29, 78, 216)
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.save()
        canvas.rotate(-35f, pageW / 2f, pageH / 2f)
        canvas.drawText(text, pageW / 2f, pageH / 2f, paint)
        canvas.restore()
    }

    private fun drawPageNumber(canvas: Canvas, pageNum: Int, total: Int, pageW: Int, pageH: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 11f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText("Page $pageNum of $total", pageW / 2f, pageH - 16f, paint)
    }
}
