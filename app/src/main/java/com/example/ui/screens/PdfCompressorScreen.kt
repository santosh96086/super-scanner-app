package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.engine.CompressionResult
import com.example.data.engine.PdfEngine
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.CompressionLevel
import com.example.data.model.DocCategory
import com.example.data.model.formatFileSize
import com.example.ui.theme.SuccessGreen
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PdfCompressorScreen(
    pdfDocs: List<LocalDocumentEntity>,
    exportsDir: File,
    onSaved: (File, String, DocCategory, Int, String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val scope = rememberCoroutineScope()
    var selectedDoc by remember(pdfDocs) { mutableStateOf(pdfDocs.firstOrNull()) }
    var level by remember { mutableStateOf(CompressionLevel.MEDIUM) }
    var customQuality by remember { mutableFloatStateOf(60f) }
    var customRes by remember { mutableFloatStateOf(1500f) }
    var isBusy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<CompressionResult?>(null) }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("PDF Compressor", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Select PDF to compress (original file stays untouched):", style = MaterialTheme.typography.titleSmall)
            if (pdfDocs.isEmpty()) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text("No PDF documents yet. Scan or import a PDF first.", modifier = Modifier.padding(16.dp))
                }
            } else {
                pdfDocs.take(8).forEach { doc ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { selectedDoc = doc; result = null },
                        colors = CardDefaults.cardColors(
                            containerColor = if (selectedDoc?.id == doc.id) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(doc.title, style = MaterialTheme.typography.titleSmall)
                                Text("${doc.pageCount} pages", style = MaterialTheme.typography.bodySmall)
                            }
                            Text(formatFileSize(doc.sizeBytes), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }

            Text("Compression Level", style = MaterialTheme.typography.titleSmall)
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CompressionLevel.entries.forEach { preset ->
                    FilterChip(
                        selected = level == preset,
                        onClick = {
                            level = preset
                            if (preset != CompressionLevel.CUSTOM) {
                                customQuality = preset.quality.toFloat()
                                customRes = preset.maxDim.toFloat()
                            }
                        },
                        label = { Text(preset.label.split(" ").first()) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Text("Image Quality: ${customQuality.toInt()}%", style = MaterialTheme.typography.bodyMedium)
            Slider(value = customQuality, onValueChange = { customQuality = it; level = CompressionLevel.CUSTOM }, valueRange = 20f..92f)

            Text("Max Resolution: ${customRes.toInt()} px", style = MaterialTheme.typography.bodyMedium)
            Slider(value = customRes, onValueChange = { customRes = it; level = CompressionLevel.CUSTOM }, valueRange = 600f..2200f)

            Button(
                onClick = {
                    val doc = selectedDoc ?: return@Button
                    scope.launch {
                        isBusy = true
                        val outName = "${doc.title}_compressed_${System.currentTimeMillis() / 1000}"
                        val out = File(exportsDir, "$outName.pdf")
                        PdfEngine.compressPdf(File(doc.filePath), out, customQuality.toInt(), customRes.toInt())
                            .onSuccess { res ->
                                result = res
                                onSaved(res.outputFile, outName, DocCategory.PDF, res.pageCount, "")
                                onNotify("Compressed PDF saved as new file")
                            }
                            .onFailure { onNotify(it.localizedMessage ?: "Compression failed") }
                        isBusy = false
                    }
                },
                enabled = selectedDoc != null && !isBusy,
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("compress_run_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (isBusy) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp)
                else {
                    Icon(Icons.Filled.Compress, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Compress & Save Copy")
                }
            }

            result?.let { res ->
                val savedPct = if (res.originalBytes > 0) ((1.0 - res.compressedBytes.toDouble() / res.originalBytes) * 100).toInt() else 0
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Compression Summary", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Before: ${formatFileSize(res.originalBytes)}", style = MaterialTheme.typography.bodyMedium)
                        Text("After: ${formatFileSize(res.compressedBytes)}", style = MaterialTheme.typography.bodyMedium, color = SuccessGreen, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (savedPct > 0) "Reduced by $savedPct% • ${res.pageCount} pages" else "Already optimized • ${res.pageCount} pages",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}
