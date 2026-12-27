package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.engine.OfficeEngine
import com.example.data.engine.PptSlide
import com.example.data.engine.SharePrintHelper
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import com.example.ui.theme.RoyalBlue
import com.example.ui.theme.SkyAccent
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun PptEditorScreen(
    existingDoc: LocalDocumentEntity?,
    docsDir: File,
    exportsDir: File,
    onSaved: (File, String, DocCategory, Int, String) -> Unit,
    onNotify: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var deckTitle by remember { mutableStateOf(existingDoc?.title ?: "Presentation") }
    val slides = remember {
        mutableStateListOf(
            PptSlide(title = "SUPER SCANNER", body = "Executive Overview\nPrepared on Android", bgHex = "#0A1E39", textHex = "#FFFFFF", shapeLabel = "2026 Deck"),
            PptSlide(title = "Key Highlights", body = "• HD Document Scanning & OCR\n• PDF Editor & Compression\n• Google Drive Cloud Sync", bgHex = "#FFFFFF", textHex = "#0A1E39")
        )
    }
    var activeIdx by remember { mutableIntStateOf(0) }
    var slideshowMode by remember { mutableStateOf(false) }

    LaunchedEffect(existingDoc?.filePath) {
        if (existingDoc != null) {
            val loaded = OfficeEngine.readPptx(File(existingDoc.filePath))
            if (loaded.isNotEmpty()) {
                slides.clear()
                slides.addAll(loaded)
                activeIdx = 0
            }
        }
    }

    val slide = slides.getOrElse(activeIdx) { slides.first() }
    val slideBg = try { Color(android.graphics.Color.parseColor(slide.bgHex)) } catch (_: Exception) { Color(0xFF0A1E39) }
    val slideFg = try { Color(android.graphics.Color.parseColor(slide.textHex)) } catch (_: Exception) { Color.White }

    if (slideshowMode) {
        BackHandler { slideshowMode = false }
        Box(modifier = Modifier.fillMaxSize().background(slideBg).padding(28.dp)) {
            IconButton(onClick = { slideshowMode = false }, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                Icon(Icons.Filled.Close, "Exit Slideshow", tint = slideFg)
            }
            Column(modifier = Modifier.align(Alignment.CenterStart).fillMaxWidth()) {
                Text(slide.title, style = MaterialTheme.typography.displaySmall, color = slideFg, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(16.dp))
                Text(slide.body, style = MaterialTheme.typography.headlineSmall, color = slideFg.copy(alpha = 0.9f))
                if (slide.shapeLabel.isNotBlank()) {
                    Spacer(Modifier.height(22.dp))
                    Surface(color = RoyalBlue, shape = RoundedCornerShape(10.dp)) {
                        Text(slide.shapeLabel, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
                    }
                }
            }
            Row(modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                IconButton(onClick = { if (activeIdx > 0) activeIdx-- }, enabled = activeIdx > 0) {
                    Icon(Icons.AutoMirrored.Filled.NavigateBefore, "Previous", tint = slideFg)
                }
                Text("${activeIdx + 1} / ${slides.size}", color = slideFg, modifier = Modifier.align(Alignment.CenterVertically))
                IconButton(onClick = { if (activeIdx < slides.lastIndex) activeIdx++ }, enabled = activeIdx < slides.lastIndex) {
                    Icon(Icons.AutoMirrored.Filled.NavigateNext, "Next", tint = slideFg)
                }
            }
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = Color.White) }
                Text("PowerPoint (PPTX)", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = { slideshowMode = true }) { Icon(Icons.Filled.PlayArrow, "Slideshow", tint = SkyAccent) }
                IconButton(onClick = {
                    scope.launch {
                        val out = File(exportsDir, "$deckTitle.pdf")
                        OfficeEngine.exportSlidesToPdf(slides.toList(), out).onSuccess { SharePrintHelper.printPdfFile(context, it) }
                    }
                }) { Icon(Icons.Filled.Print, "Print", tint = Color.White) }
                IconButton(onClick = {
                    scope.launch {
                        val out = File(exportsDir, "$deckTitle.pdf")
                        OfficeEngine.exportSlidesToPdf(slides.toList(), out).onSuccess {
                            onSaved(it, deckTitle, DocCategory.PDF, slides.size, "")
                            onNotify("Exported $deckTitle.pdf")
                        }
                    }
                }) { Icon(Icons.Filled.PictureAsPdf, "Export PDF", tint = Color.White) }
                IconButton(
                    onClick = {
                        scope.launch {
                            val out = File(docsDir, "${deckTitle.ifBlank { "Presentation" }}.pptx")
                            OfficeEngine.savePptx(slides.toList(), out).onSuccess {
                                onSaved(it, deckTitle, DocCategory.PPT, slides.size, "")
                                onNotify("Saved ${out.name}")
                            }.onFailure { onNotify(it.localizedMessage ?: "Save failed") }
                        }
                    },
                    modifier = Modifier.testTag("ppt_save_button")
                ) { Icon(Icons.Filled.Save, "Save PPTX", tint = Color.White) }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = deckTitle,
                onValueChange = { deckTitle = it },
                label = { Text("Presentation Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // 16:9 Live Slide Preview Card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(slideBg)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                    .padding(18.dp)
            ) {
                Box(modifier = Modifier.width(6.dp).fillMaxSize().background(SkyAccent).align(Alignment.CenterStart))
                Column(modifier = Modifier.padding(start = 16.dp).align(Alignment.CenterStart)) {
                    Text(slide.title, style = MaterialTheme.typography.headlineSmall, color = slideFg, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text(slide.body, style = MaterialTheme.typography.bodyMedium, color = slideFg.copy(alpha = 0.9f))
                    if (slide.shapeLabel.isNotBlank()) {
                        Spacer(Modifier.height(10.dp))
                        Surface(color = RoyalBlue, shape = RoundedCornerShape(8.dp)) {
                            Text(slide.shapeLabel, color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                        }
                    }
                }
                Text("${activeIdx + 1}/${slides.size}", color = slideFg.copy(alpha = 0.6f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.align(Alignment.BottomEnd))
            }

            // Slide Action Chips
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AssistChip(onClick = {
                    slides += PptSlide(title = "New Slide ${slides.size + 1}", body = "• Point one\n• Point two", bgHex = "#FFFFFF", textHex = "#0A1E39")
                    activeIdx = slides.lastIndex
                }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) }, label = { Text("Add") })
                AssistChip(onClick = {
                    slides.add(activeIdx + 1, slide.copy(id = System.nanoTime().toString()))
                    activeIdx++
                }, leadingIcon = { Icon(Icons.Filled.ContentCopy, null, Modifier.size(16.dp)) }, label = { Text("Duplicate") })
                AssistChip(onClick = {
                    if (slides.size > 1) {
                        slides.removeAt(activeIdx)
                        activeIdx = activeIdx.coerceAtMost(slides.lastIndex)
                    }
                }, leadingIcon = { Icon(Icons.Filled.Delete, null, Modifier.size(16.dp)) }, label = { Text("Delete") })
                AssistChip(onClick = {
                    if (activeIdx > 0) {
                        val moved = slides.removeAt(activeIdx)
                        slides.add(activeIdx - 1, moved)
                        activeIdx--
                    }
                }, label = { Text("Move ◀") })
                AssistChip(onClick = {
                    if (activeIdx < slides.lastIndex) {
                        val moved = slides.removeAt(activeIdx)
                        slides.add(activeIdx + 1, moved)
                        activeIdx++
                    }
                }, label = { Text("Move ▶") })
                val themes = listOf("#0A1E39" to "#FFFFFF", "#FFFFFF" to "#0A1E39", "#1D4ED8" to "#FFFFFF", "#0F766E" to "#FFFFFF")
                AssistChip(onClick = {
                    val curIdx = themes.indexOfFirst { it.first == slide.bgHex }
                    val (nb, nf) = themes[(curIdx + 1) % themes.size]
                    slides[activeIdx] = slide.copy(bgHex = nb, textHex = nf)
                }, label = { Text("Theme") })
            }

            OutlinedTextField(
                value = slide.title,
                onValueChange = { slides[activeIdx] = slide.copy(title = it) },
                label = { Text("Slide Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = slide.body,
                onValueChange = { slides[activeIdx] = slide.copy(body = it) },
                label = { Text("Slide Content") },
                modifier = Modifier.fillMaxWidth().height(120.dp)
            )
            OutlinedTextField(
                value = slide.shapeLabel,
                onValueChange = { slides[activeIdx] = slide.copy(shapeLabel = it) },
                label = { Text("Accent Badge / Shape Label (optional)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Slide Thumbnail Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .navigationBarsPadding()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            slides.forEachIndexed { idx, sItem ->
                val bg = try { Color(android.graphics.Color.parseColor(sItem.bgHex)) } catch (_: Exception) { Color(0xFF0A1E39) }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = bg,
                    modifier = Modifier
                        .size(78.dp, 46.dp)
                        .border(if (idx == activeIdx) 2.5.dp else 1.dp, if (idx == activeIdx) RoyalBlue else Color.Gray, RoundedCornerShape(8.dp))
                        .clickable { activeIdx = idx }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text("${idx + 1}", color = if (sItem.textHex == "#FFFFFF") Color.White else Color.Black, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
