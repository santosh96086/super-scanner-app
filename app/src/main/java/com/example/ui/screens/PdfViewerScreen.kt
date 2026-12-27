package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.OcrEngine
import com.example.data.engine.PdfEngine
import com.example.data.engine.PdfOverlayItem
import com.example.data.engine.PdfPageSpec
import com.example.data.engine.SharePrintHelper
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import com.example.data.repository.LocalDocumentRepository
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.TextInputDialog
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    doc: LocalDocumentEntity,
    localRepo: LocalDocumentRepository,
    exportsDir: File,
    onSavedAs: (File, String, DocCategory, Int, String) -> Unit,
    onSaveOcr: (Long, String) -> Unit,
    onOpenPageManager: (LocalDocumentEntity) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val file = remember(doc.filePath) { File(doc.filePath) }

    var pageCount by remember(file) { mutableIntStateOf(PdfEngine.getPageCount(file).coerceAtLeast(1)) }
    var currentPage by remember { mutableIntStateOf(0) }
    var pageBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }

    val bookmarks by localRepo.observeBookmarks(doc.id).collectAsStateWithLifecycle(initialValue = emptyList())
    val isBookmarked = bookmarks.any { it.pageIndex == currentPage }

    // Editing Overlays with Undo/Redo stacks
    val overlays = remember { mutableStateListOf<PdfOverlayItem>() }
    val redoStack = remember { mutableStateListOf<PdfOverlayItem>() }
    var watermarkText by remember { mutableStateOf("") }
    var includePageNums by remember { mutableStateOf(false) }

    var ocrText by remember(doc.id) { mutableStateOf(doc.ocrText) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var showOcrSheet by remember { mutableStateOf(false) }
    var showSignature by remember { mutableStateOf(false) }
    var activeInputType by remember { mutableStateOf<String?>(null) } // TEXT, NOTE, WATERMARK, SAVE_AS

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            scope.launch {
                val bmp = context.contentResolver.openInputStream(it)?.use { st -> BitmapFactory.decodeStream(st) }
                if (bmp != null) {
                    overlays += PdfOverlayItem(currentPage, "IMAGE", xFraction = 0.25f, yFraction = 0.35f, widthFraction = 0.38f, bitmap = bmp)
                    redoStack.clear()
                    onNotify("Image added to page ${currentPage + 1}")
                }
            }
        }
    }

    LaunchedEffect(file, currentPage) {
        isLoading = true
        pageBitmap = PdfEngine.renderPage(file, currentPage, targetWidth = 1200)
        zoom = 1f; panX = 0f; panY = 0f
        isLoading = false
    }

    fun exportEdited(targetFile: File, saveAsNew: Boolean, newTitle: String = doc.title) {
        scope.launch {
            isLoading = true
            val specs = (0 until pageCount).map { PdfPageSpec(file, it) }
            PdfEngine.buildFromPageSpecs(
                specs = specs,
                outputFile = targetFile,
                overlays = overlays.toList(),
                watermark = watermarkText,
                addPageNumbers = includePageNums
            ).onSuccess { out ->
                if (saveAsNew) {
                    onSavedAs(out, newTitle, DocCategory.PDF, pageCount, ocrText)
                } else {
                    localRepo.updateDocumentFile(doc, out.length(), pageCount)
                    pageBitmap = PdfEngine.renderPage(out, currentPage, targetWidth = 1200)
                }
                overlays.clear()
                redoStack.clear()
                onNotify(if (saveAsNew) "Saved as $newTitle.pdf" else "Saved edited PDF")
            }.onFailure {
                onNotify(it.localizedMessage ?: "Save failed")
            }
            isLoading = false
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // Top Toolbar
        Surface(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(doc.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Page ${currentPage + 1} / $pageCount", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.78f))
                }
                IconButton(onClick = { showSearchDialog = true }) {
                    Icon(Icons.Filled.Search, contentDescription = "Search PDF", tint = Color.White)
                }
                IconButton(onClick = {
                    scope.launch {
                        val existing = bookmarks.firstOrNull { it.pageIndex == currentPage }
                        if (existing != null) localRepo.removeBookmark(existing.id)
                        else localRepo.addBookmark(doc.id, currentPage, "Page ${currentPage + 1}")
                    }
                }) {
                    Icon(if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder, contentDescription = "Bookmark", tint = Color.White)
                }
                IconButton(onClick = { onOpenPageManager(doc) }) {
                    Icon(Icons.Filled.Layers, contentDescription = "Manage Pages", tint = Color.White)
                }
                IconButton(onClick = { SharePrintHelper.printPdfFile(context, file) }) {
                    Icon(Icons.Filled.Print, contentDescription = "Print", tint = Color.White)
                }
                IconButton(onClick = { SharePrintHelper.shareFile(context, file) }) {
                    Icon(Icons.Filled.Share, contentDescription = "Share", tint = Color.White)
                }
            }
        }

        // PDF Canvas Area with Pinch Zoom & Pan
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(Color(0xFF1E293B))
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, gestureZoom, _ ->
                        zoom = (zoom * gestureZoom).coerceIn(1f, 4f)
                        if (zoom > 1f) {
                            panX += pan.x
                            panY += pan.y
                        } else {
                            panX = 0f; panY = 0f
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = Color.White)
            } else if (pageBitmap != null) {
                Image(
                    bitmap = pageBitmap!!.asImageBitmap(),
                    contentDescription = "PDF page ${currentPage + 1}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(10.dp)
                        .graphicsLayer(
                            scaleX = zoom,
                            scaleY = zoom,
                            translationX = panX,
                            translationY = panY
                        )
                )
            } else {
                Text("Unable to render PDF page", color = Color.White)
            }
            if (overlays.any { it.pageIndex == currentPage } || watermarkText.isNotBlank() || includePageNums) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp)
                ) {
                    Text(
                        text = "${overlays.count { it.pageIndex == currentPage }} edits pending • Tap Save",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
        }

        // Editing Tools Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = { if (overlays.isNotEmpty()) redoStack += overlays.removeAt(overlays.lastIndex) },
                enabled = overlays.isNotEmpty()
            ) { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo") }
            IconButton(
                onClick = { if (redoStack.isNotEmpty()) overlays += redoStack.removeAt(redoStack.lastIndex) },
                enabled = redoStack.isNotEmpty()
            ) { Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo") }
            AssistChip(onClick = { activeInputType = "TEXT" }, leadingIcon = { Icon(Icons.Filled.TextFields, null, Modifier.size(16.dp)) }, label = { Text("Text") })
            AssistChip(onClick = {
                overlays += PdfOverlayItem(currentPage, "HIGHLIGHT", xFraction = 0.1f, yFraction = 0.3f, widthFraction = 0.7f)
                onNotify("Highlight added")
            }, leadingIcon = { Icon(Icons.Filled.Highlight, null, Modifier.size(16.dp)) }, label = { Text("Highlight") })
            AssistChip(onClick = {
                overlays += PdfOverlayItem(currentPage, "UNDERLINE", xFraction = 0.1f, yFraction = 0.35f, widthFraction = 0.7f)
                onNotify("Underline added")
            }, leadingIcon = { Icon(Icons.Filled.FormatUnderlined, null, Modifier.size(16.dp)) }, label = { Text("Underline") })
            AssistChip(onClick = {
                overlays += PdfOverlayItem(currentPage, "STRIKETHROUGH", xFraction = 0.1f, yFraction = 0.4f, widthFraction = 0.7f)
                onNotify("Strikethrough added")
            }, leadingIcon = { Icon(Icons.Filled.FormatStrikethrough, null, Modifier.size(16.dp)) }, label = { Text("Strike") })
            AssistChip(onClick = { activeInputType = "NOTE" }, leadingIcon = { Icon(Icons.Filled.NoteAdd, null, Modifier.size(16.dp)) }, label = { Text("Note") })
            AssistChip(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, leadingIcon = { Icon(Icons.Filled.Image, null, Modifier.size(16.dp)) }, label = { Text("Image") })
            AssistChip(onClick = { showSignature = true }, leadingIcon = { Icon(Icons.Filled.Draw, null, Modifier.size(16.dp)) }, label = { Text("Sign") })
            AssistChip(onClick = { activeInputType = "WATERMARK" }, leadingIcon = { Icon(Icons.Filled.WaterDrop, null, Modifier.size(16.dp)) }, label = { Text("Watermark") })
            AssistChip(onClick = { includePageNums = !includePageNums; onNotify(if (includePageNums) "Page numbers enabled" else "Page numbers disabled") }, leadingIcon = { Icon(Icons.Filled.Numbers, null, Modifier.size(16.dp)) }, label = { Text("Page #") })
            AssistChip(onClick = {
                scope.launch {
                    isLoading = true
                    OcrEngine.recognizePdf(file).onSuccess {
                        ocrText = it
                        onSaveOcr(doc.id, it)
                        showOcrSheet = true
                    }.onFailure { onNotify("OCR failed: ${it.localizedMessage}") }
                    isLoading = false
                }
            }, leadingIcon = { Icon(Icons.Filled.TextSnippet, null, Modifier.size(16.dp)) }, label = { Text("OCR") })
        }

        // Bottom Navigation & Save Strip
        Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = { if (currentPage > 0) currentPage-- }, enabled = currentPage > 0) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "Previous page")
                }
                TextButton(onClick = { activeInputType = "SAVE_AS" }) { Text("Save As") }
                IconButton(
                    onClick = { exportEdited(file, saveAsNew = false) },
                    modifier = Modifier.testTag("pdf_save_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = "Save PDF", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { if (currentPage < pageCount - 1) currentPage++ }, enabled = currentPage < pageCount - 1) {
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "Next page")
                }
            }
        }
    }

    if (showSignature) {
        SignaturePadDialog(
            onDismiss = { showSignature = false },
            onSigned = { bmp ->
                overlays += PdfOverlayItem(currentPage, "SIGNATURE", xFraction = 0.55f, yFraction = 0.78f, widthFraction = 0.34f, bitmap = bmp)
                onNotify("Signature placed on page ${currentPage + 1}")
            }
        )
    }

    activeInputType?.let { type ->
        val (title, label, init) = when (type) {
            "TEXT" -> Triple("Add Text to PDF", "Text content", "")
            "NOTE" -> Triple("Add Comment / Note", "Sticky note text", "")
            "WATERMARK" -> Triple("Set Watermark", "Watermark text", watermarkText)
            else -> Triple("Save As New PDF", "File name", "${doc.title}_edited")
        }
        TextInputDialog(
            title = title,
            label = label,
            initialValue = init,
            confirmLabel = if (type == "SAVE_AS") "Save As" else "Apply",
            onDismiss = { activeInputType = null },
            onConfirm = { value ->
                when (type) {
                    "TEXT" -> overlays += PdfOverlayItem(currentPage, "TEXT", value, xFraction = 0.12f, yFraction = 0.22f, colorInt = AndroidColor.parseColor("#0A1E39"))
                    "NOTE" -> overlays += PdfOverlayItem(currentPage, "NOTE", value, xFraction = 0.15f, yFraction = 0.5f)
                    "WATERMARK" -> watermarkText = value
                    "SAVE_AS" -> exportEdited(File(exportsDir, "$value.pdf"), saveAsNew = true, newTitle = value)
                }
            }
        )
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Search PDF Text (OCR)") },
            text = {
                Column {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Keyword") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    if (ocrText.isBlank()) {
                        Text("Tap OCR on the toolbar first to index scanned PDF text.", style = MaterialTheme.typography.bodySmall)
                    } else if (searchQuery.isNotBlank()) {
                        val matches = ocrText.lines().filter { it.contains(searchQuery, ignoreCase = true) }
                        Text("${matches.size} matching lines found:", style = MaterialTheme.typography.labelMedium)
                        matches.take(5).forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, maxLines = 2) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSearchDialog = false }) { Text("Done") } }
        )
    }

    if (showOcrSheet) {
        AlertDialog(
            onDismissRequest = { showOcrSheet = false },
            title = { Text("Recognized OCR Text") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(
                        value = ocrText,
                        onValueChange = { ocrText = it },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        label = { Text("Edit recognized text") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(ocrText))
                    onSaveOcr(doc.id, ocrText)
                    onNotify("Copied OCR text")
                    showOcrSheet = false
                }) {
                    Icon(Icons.Filled.ContentCopy, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save & Copy")
                }
            },
            dismissButton = { TextButton(onClick = { showOcrSheet = false }) { Text("Close") } }
        )
    }
}
