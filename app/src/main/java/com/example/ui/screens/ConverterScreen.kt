package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.engine.OfficeEngine
import com.example.data.engine.PdfEngine
import com.example.data.engine.SharePrintHelper
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ConverterScreen(
    docs: List<LocalDocumentEntity>,
    exportsDir: File,
    onSaved: (File, String, DocCategory, Int, String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isBusy by remember { mutableStateOf(false) }

    val multiImagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isBusy = true
                val bitmaps = uris.mapNotNull { u ->
                    context.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it) }
                }
                if (bitmaps.isNotEmpty()) {
                    val name = "Images_${System.currentTimeMillis() / 1000}"
                    val out = File(exportsDir, "$name.pdf")
                    PdfEngine.createPdfFromBitmaps(bitmaps, out)
                        .onSuccess {
                            onSaved(it, name, DocCategory.PDF, bitmaps.size, "")
                            onNotify("Converted ${bitmaps.size} image(s) to PDF")
                        }
                        .onFailure { onNotify(it.localizedMessage ?: "Conversion failed") }
                }
                isBusy = false
            }
        }
    }

    val pdfToImagesPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                isBusy = true
                val tmp = File(context.cacheDir, "conv_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(it)?.use { inp -> tmp.outputStream().use { o -> inp.copyTo(o) } }
                val outDir = File(exportsDir, "pdf_images_${System.currentTimeMillis() / 1000}")
                PdfEngine.exportPdfToImages(tmp, outDir, Bitmap.CompressFormat.PNG)
                    .onSuccess { files ->
                        files.forEach { img ->
                            onSaved(img, img.nameWithoutExtension, DocCategory.IMAGE, 1, "")
                        }
                        onNotify("Exported ${files.size} PNG page images")
                    }
                    .onFailure { onNotify(it.localizedMessage ?: "Export failed") }
                isBusy = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("File Converter", style = MaterialTheme.typography.titleMedium, color = Color.White)
            }
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (isBusy) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(strokeWidth = 2.dp)
                    Spacer(Modifier.width(12.dp))
                    Text("Converting document...")
                }
            }

            ConvertActionCard(Icons.Filled.Image, "Images / JPG / PNG → PDF", "Combine multiple photos into a single PDF document") {
                multiImagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }

            ConvertActionCard(Icons.Filled.PictureAsPdf, "PDF → PNG Images", "Render every page of a PDF as high-res PNG images") {
                pdfToImagesPicker.launch(arrayOf("application/pdf"))
            }

            ConvertActionCard(Icons.Filled.Description, "Word (DOCX) → PDF", "Convert latest Word file in your library to PDF") {
                val doc = docs.firstOrNull { it.category == DocCategory.WORD.key }
                if (doc == null) onNotify("Create or import a Word file first")
                else scope.launch {
                    isBusy = true
                    val state = OfficeEngine.readDocx(File(doc.filePath))
                    val outName = "${doc.title}_from_word"
                    OfficeEngine.exportWordToPdf(state, File(exportsDir, "$outName.pdf"))
                        .onSuccess {
                            onSaved(it, outName, DocCategory.PDF, PdfEngine.getPageCount(it), "")
                            onNotify("Exported $outName.pdf")
                        }.onFailure { onNotify(it.localizedMessage ?: "Failed") }
                    isBusy = false
                }
            }

            ConvertActionCard(Icons.Filled.TableChart, "Excel (XLSX/CSV) → PDF", "Convert latest spreadsheet to landscape PDF") {
                val doc = docs.firstOrNull { it.category == DocCategory.EXCEL.key }
                if (doc == null) onNotify("Create or import an Excel file first")
                else scope.launch {
                    isBusy = true
                    val wb = OfficeEngine.readSpreadsheet(File(doc.filePath))
                    val outName = "${doc.title}_sheet"
                    OfficeEngine.exportExcelToPdf(wb, File(exportsDir, "$outName.pdf"))
                        .onSuccess {
                            onSaved(it, outName, DocCategory.PDF, wb.sheets.size, "")
                            onNotify("Exported $outName.pdf")
                        }.onFailure { onNotify(it.localizedMessage ?: "Failed") }
                    isBusy = false
                }
            }

            ConvertActionCard(Icons.Filled.Slideshow, "PowerPoint (PPTX) → PDF", "Convert latest presentation slides into 16:9 PDF") {
                val doc = docs.firstOrNull { it.category == DocCategory.PPT.key }
                if (doc == null) onNotify("Create or import a PowerPoint file first")
                else scope.launch {
                    isBusy = true
                    val slides = OfficeEngine.readPptx(File(doc.filePath))
                    val outName = "${doc.title}_slides"
                    OfficeEngine.exportSlidesToPdf(slides, File(exportsDir, "$outName.pdf"))
                        .onSuccess {
                            onSaved(it, outName, DocCategory.PDF, slides.size, "")
                            onNotify("Exported $outName.pdf")
                        }.onFailure { onNotify(it.localizedMessage ?: "Failed") }
                    isBusy = false
                }
            }

            ConvertActionCard(Icons.Filled.Print, "Print as PDF (Android Native)", "Send latest PDF directly to Android Print Framework") {
                val doc = docs.firstOrNull { it.extension.equals("pdf", true) }
                if (doc == null) onNotify("No PDF available to print")
                else SharePrintHelper.printPdfFile(context, File(doc.filePath))
            }
        }
    }
}

@Composable
private fun ConvertActionCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = title, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
