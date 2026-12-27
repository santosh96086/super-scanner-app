package com.example.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.RotateLeft
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CallSplit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MergeType
import androidx.compose.material.icons.filled.NoteAdd
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.engine.PdfEngine
import com.example.data.engine.PdfPageSpec
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import com.example.ui.components.TextInputDialog
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

private data class ManagedPage(
    val uid: Long,
    val spec: PdfPageSpec,
    val thumb: Bitmap?,
    val label: String
)

@Composable
fun PdfPageManagerScreen(
    sourceDoc: LocalDocumentEntity?,
    allPdfDocs: List<LocalDocumentEntity>,
    exportsDir: File,
    onSaved: (File, String, DocCategory, Int, String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val pages = remember { mutableStateListOf<ManagedPage>() }
    val selected = remember { mutableStateListOf<Long>() }
    var isBusy by remember { mutableStateOf(false) }
    var nextId by remember { mutableStateOf(1L) }
    var showMergePicker by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var saveAsExtract by remember { mutableStateOf(false) }

    LaunchedEffect(sourceDoc?.filePath) {
        val f = sourceDoc?.let { File(it.filePath) } ?: allPdfDocs.firstOrNull()?.let { File(it.filePath) } ?: return@LaunchedEffect
        if (!f.exists()) return@LaunchedEffect
        isBusy = true
        val thumbs = PdfEngine.renderThumbnails(f, maxPages = 40)
        pages.clear()
        thumbs.forEachIndexed { idx, bmp ->
            pages += ManagedPage(nextId++, PdfPageSpec(f, idx), bmp, "P${idx + 1}")
        }
        isBusy = false
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let {
            scope.launch {
                val out = File(context.cacheDir, "pg_img_${System.currentTimeMillis()}.jpg")
                context.contentResolver.openInputStream(it)?.use { inp ->
                    FileOutputStream(out).use { o -> inp.copyTo(o) }
                }
                val bmp = android.graphics.BitmapFactory.decodeFile(out.absolutePath)
                pages += ManagedPage(nextId++, PdfPageSpec(out, -2, imageFile = out), bmp, "IMG")
                onNotify("Inserted image page")
            }
        }
    }

    val pdfImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let {
            scope.launch {
                isBusy = true
                val out = File(context.cacheDir, "merge_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(it)?.use { inp ->
                    FileOutputStream(out).use { o -> inp.copyTo(o) }
                }
                val thumbs = PdfEngine.renderThumbnails(out, maxPages = 30)
                thumbs.forEachIndexed { idx, bmp ->
                    pages += ManagedPage(nextId++, PdfPageSpec(out, idx), bmp, "M${idx + 1}")
                }
                isBusy = false
                onNotify("Added ${thumbs.size} pages from PDF")
            }
        }
    }

    fun rotateSelected(deltaDeg: Int) {
        val targets = if (selected.isEmpty()) pages.map { it.uid }.toSet() else selected.toSet()
        for (i in pages.indices) {
            if (pages[i].uid in targets) {
                val p = pages[i]
                pages[i] = p.copy(spec = p.spec.copy(rotationDeg = (p.spec.rotationDeg + deltaDeg + 360) % 360))
            }
        }
        onNotify("Rotated ${targets.size} page(s) by ${deltaDeg}°")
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("PDF Page Manager", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text("${pages.size} pages • ${selected.size} selected", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f))
                }
                IconButton(
                    onClick = { saveAsExtract = false; showSaveDialog = true },
                    enabled = pages.isNotEmpty(),
                    modifier = Modifier.testTag("page_manager_save")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = "Save PDF", tint = Color.White)
                }
            }
        }

        // Action Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AssistChip(onClick = { showMergePicker = true }, leadingIcon = { Icon(Icons.Filled.MergeType, null, Modifier.size(16.dp)) }, label = { Text("Merge PDF") })
            AssistChip(onClick = { if (selected.isNotEmpty()) { saveAsExtract = true; showSaveDialog = true } else onNotify("Select pages first") }, leadingIcon = { Icon(Icons.Filled.CallSplit, null, Modifier.size(16.dp)) }, label = { Text("Split/Extract") })
            AssistChip(onClick = { rotateSelected(90) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateRight, null, Modifier.size(16.dp)) }, label = { Text("+90°") })
            AssistChip(onClick = { rotateSelected(-90) }, leadingIcon = { Icon(Icons.AutoMirrored.Filled.RotateLeft, null, Modifier.size(16.dp)) }, label = { Text("-90°") })
            AssistChip(onClick = { rotateSelected(180) }, label = { Text("180°") })
            AssistChip(onClick = {
                val refFile = pages.firstOrNull()?.spec?.sourceFile ?: File(context.cacheDir, "blank.pdf")
                pages += ManagedPage(nextId++, PdfPageSpec(refFile, -1), null, "BLANK")
                onNotify("Blank page inserted")
            }, leadingIcon = { Icon(Icons.Filled.NoteAdd, null, Modifier.size(16.dp)) }, label = { Text("Blank") })
            AssistChip(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, leadingIcon = { Icon(Icons.Filled.AddPhotoAlternate, null, Modifier.size(16.dp)) }, label = { Text("Add Image") })
            AssistChip(onClick = {
                if (selected.isNotEmpty()) {
                    val clones = pages.filter { it.uid in selected }.map { it.copy(uid = nextId++) }
                    pages.addAll(clones)
                    onNotify("Duplicated ${clones.size} page(s)")
                } else onNotify("Select page(s) to duplicate")
            }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(16.dp)) }, label = { Text("Duplicate") })
            AssistChip(onClick = {
                if (selected.isNotEmpty()) showDeleteConfirm = true else onNotify("Select page(s) to delete")
            }, leadingIcon = { Icon(Icons.Filled.Delete, null, Modifier.size(16.dp)) }, label = { Text("Delete") })
        }

        if (isBusy) {
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (pages.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                TextButton(onClick = { pdfImport.launch(arrayOf("application/pdf")) }) {
                    Text("Import a PDF to manage, merge, rotate & split pages")
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(112.dp),
                modifier = Modifier.weight(1f).navigationBarsPadding(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(pages, key = { _, item -> item.uid }) { idx, page ->
                    val isSel = page.uid in selected
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        tonalElevation = 2.dp,
                        modifier = Modifier
                            .aspectRatio(0.75f)
                            .border(
                                if (isSel) 2.5.dp else 1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(12.dp)
                            )
                            .clickable {
                                if (isSel) selected.remove(page.uid) else selected.add(page.uid)
                            }
                    ) {
                        Box(Modifier.fillMaxSize().background(Color.White)) {
                            if (page.thumb != null) {
                                Image(
                                    bitmap = page.thumb.asImageBitmap(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(4.dp)
                                        .graphicsLayer { rotationZ = page.spec.rotationDeg.toFloat() }
                                )
                            } else {
                                Text("Blank", modifier = Modifier.align(Alignment.Center), color = Color.Gray)
                            }
                            if (isSel) {
                                Icon(
                                    Icons.Filled.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                                )
                            }
                            Surface(
                                color = Color.Black.copy(alpha = 0.65f),
                                shape = RoundedCornerShape(6.dp),
                                modifier = Modifier.align(Alignment.BottomStart).padding(6.dp)
                            ) {
                                Text(
                                    "${idx + 1} (${page.spec.rotationDeg}°)",
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            // Reorder left/right buttons
                            Row(modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp)) {
                                if (idx > 0) {
                                    Text(
                                        "◀",
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable {
                                                val item = pages.removeAt(idx)
                                                pages.add(idx - 1, item)
                                            }
                                            .padding(6.dp)
                                    )
                                }
                                if (idx < pages.lastIndex) {
                                    Text(
                                        "▶",
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .clickable {
                                                val item = pages.removeAt(idx)
                                                pages.add(idx + 1, item)
                                            }
                                            .padding(6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete ${selected.size} page(s)?") },
            text = { Text("These pages will be removed from the working layout before saving.") },
            confirmButton = {
                TextButton(onClick = {
                    pages.removeAll { it.uid in selected }
                    selected.clear()
                    showDeleteConfirm = false
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") } }
        )
    }

    if (showMergePicker) {
        AlertDialog(
            onDismissRequest = { showMergePicker = false },
            title = { Text("Add PDF to Merge") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = {
                        showMergePicker = false
                        pdfImport.launch(arrayOf("application/pdf"))
                    }) { Text("+ Pick PDF from phone storage") }
                    allPdfDocs.take(6).forEach { doc ->
                        TextButton(onClick = {
                            showMergePicker = false
                            scope.launch {
                                val f = File(doc.filePath)
                                val thumbs = PdfEngine.renderThumbnails(f, maxPages = 20)
                                thumbs.forEachIndexed { i, bmp ->
                                    pages += ManagedPage(nextId++, PdfPageSpec(f, i), bmp, "M${i + 1}")
                                }
                                onNotify("Merged ${doc.title} (${thumbs.size}p)")
                            }
                        }) { Text("• ${doc.title} (${doc.pageCount}p)") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showMergePicker = false }) { Text("Close") } }
        )
    }

    if (showSaveDialog) {
        val defaultName = if (saveAsExtract) "Extracted_${System.currentTimeMillis() / 1000}" else "Merged_${System.currentTimeMillis() / 1000}"
        TextInputDialog(
            title = if (saveAsExtract) "Extract Selected Pages" else "Save Modified PDF",
            label = "File name",
            initialValue = defaultName,
            confirmLabel = "Save PDF",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                scope.launch {
                    isBusy = true
                    val target = if (saveAsExtract) pages.filter { it.uid in selected } else pages.toList()
                    val out = File(exportsDir, "$name.pdf")
                    PdfEngine.buildFromPageSpecs(target.map { it.spec }, out)
                        .onSuccess {
                            onSaved(it, name, DocCategory.PDF, target.size, "")
                            onNotify("Saved $name.pdf (${target.size}p)")
                        }
                        .onFailure { onNotify(it.localizedMessage ?: "Failed to save") }
                    isBusy = false
                }
            }
        )
    }
}
