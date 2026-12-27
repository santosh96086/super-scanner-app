package com.example.data.engine

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

object OcrEngine {
    private val recognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    suspend fun recognizeBitmap(bitmap: Bitmap): Result<String> = withContext(Dispatchers.IO) {
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = recognizer.process(image).await()
            Result.success(result.text.trim())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun recognizePdf(file: File, maxPages: Int = 10): Result<String> =
        withContext(Dispatchers.IO) {
            try {
                val count = PdfEngine.getPageCount(file).coerceAtMost(maxPages)
                if (count <= 0) return@withContext Result.failure(IllegalStateException("Could not open PDF for OCR"))
                val sb = StringBuilder()
                for (i in 0 until count) {
                    val bmp = PdfEngine.renderPage(file, i, targetWidth = 1400) ?: continue
                    val pageText = recognizeBitmap(bmp).getOrDefault("")
                    if (pageText.isNotBlank()) {
                        sb.append("--- Page ${i + 1} ---\n").append(pageText).append("\n\n")
                    }
                }
                Result.success(sb.toString().trim())
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
}
