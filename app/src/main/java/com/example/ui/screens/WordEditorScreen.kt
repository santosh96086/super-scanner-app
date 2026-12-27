package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.engine.OfficeEngine
import com.example.data.engine.PdfEngine
import com.example.data.engine.SharePrintHelper
import com.example.data.engine.WordDocState
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun WordEditorScreen(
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
    var state by remember { mutableStateOf(WordDocState()) }
    var showMeta by remember { mutableStateOf(false) }

    LaunchedEffect(existingDoc?.filePath) {
        if (existingDoc != null) {
            state = OfficeEngine.readDocx(File(existingDoc.filePath))
        }
    }

    val textAlign = when (state.alignment) {
        "CENTER" -> TextAlign.Center
        "RIGHT" -> TextAlign.End
        else -> TextAlign.Start
    }
    val textColor = remember(state.textColorHex) {
        try { Color(android.graphics.Color.parseColor(state.textColorHex)) } catch (_: Exception) { Color.Black }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Surface(color = MaterialTheme.colorScheme.secondary, modifier = Modifier.fillMaxWidth().statusBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text("Word Editor (DOCX)", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = {
                    scope.launch {
                        val out = File(exportsDir, "${state.title.ifBlank { "Document" }}.pdf")
                        OfficeEngine.exportWordToPdf(state, out).onSuccess {
                            onSaved(it, state.title, DocCategory.PDF, PdfEngine.getPageCount(it), state.body.take(400))
                            SharePrintHelper.printPdfFile(context, it)
                        }
                    }
                }) {
                    Icon(Icons.Filled.Print, contentDescription = "Print", tint = Color.White)
                }
                IconButton(onClick = {
                    scope.launch {
                        val name = state.title.ifBlank { "Document" }
                        val out = File(exportsDir, "$name.pdf")
                        OfficeEngine.exportWordToPdf(state, out).onSuccess {
                            onSaved(it, name, DocCategory.PDF, PdfEngine.getPageCount(it), state.body.take(400))
                            onNotify("Exported $name.pdf")
                        }.onFailure { onNotify(it.localizedMessage ?: "Export failed") }
                    }
                }) {
                    Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export PDF", tint = Color.White)
                }
                IconButton(
                    onClick = {
                        scope.launch {
                            val name = state.title.ifBlank { "Document" }
                            val out = File(docsDir, "$name.docx")
                            OfficeEngine.saveDocx(state, out).onSuccess {
                                onSaved(it, name, DocCategory.WORD, 1, state.body.take(400))
                                onNotify("Saved $name.docx")
                            }.onFailure { onNotify(it.localizedMessage ?: "Save failed") }
                        }
                    },
                    modifier = Modifier.testTag("word_save_button")
                ) {
                    Icon(Icons.Filled.Save, contentDescription = "Save DOCX", tint = Color.White)
                }
            }
        }

        // Formatting Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(selected = state.bold, onClick = { state = state.copy(bold = !state.bold) }, label = { Icon(Icons.Filled.FormatBold, "Bold", Modifier.size(18.dp)) })
            FilterChip(selected = state.italic, onClick = { state = state.copy(italic = !state.italic) }, label = { Icon(Icons.Filled.FormatItalic, "Italic", Modifier.size(18.dp)) })
            FilterChip(selected = state.underline, onClick = { state = state.copy(underline = !state.underline) }, label = { Icon(Icons.Filled.FormatUnderlined, "Underline", Modifier.size(18.dp)) })
            FilterChip(selected = state.alignment == "LEFT", onClick = { state = state.copy(alignment = "LEFT") }, label = { Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, "Left", Modifier.size(18.dp)) })
            FilterChip(selected = state.alignment == "CENTER", onClick = { state = state.copy(alignment = "CENTER") }, label = { Icon(Icons.Filled.FormatAlignCenter, "Center", Modifier.size(18.dp)) })
            FilterChip(selected = state.alignment == "RIGHT", onClick = { state = state.copy(alignment = "RIGHT") }, label = { Icon(Icons.AutoMirrored.Filled.FormatAlignRight, "Right", Modifier.size(18.dp)) })
            FilterChip(selected = state.listStyle == "BULLET", onClick = { state = state.copy(listStyle = if (state.listStyle == "BULLET") "NONE" else "BULLET") }, label = { Icon(Icons.AutoMirrored.Filled.FormatListBulleted, "Bullets", Modifier.size(18.dp)) })
            FilterChip(selected = state.listStyle == "NUMBER", onClick = { state = state.copy(listStyle = if (state.listStyle == "NUMBER") "NONE" else "NUMBER") }, label = { Icon(Icons.Filled.FormatListNumbered, "Numbering", Modifier.size(18.dp)) })
            AssistChip(onClick = { state = state.copy(fontSizeSp = if (state.fontSizeSp >= 22f) 12f else state.fontSizeSp + 2f) }, label = { Text("${state.fontSizeSp.toInt()}pt") })
            AssistChip(onClick = {
                val colors = listOf("#0F172A", "#1D4ED8", "#DC2626", "#059669", "#7C3AED")
                val next = colors[(colors.indexOf(state.textColorHex) + 1) % colors.size]
                state = state.copy(textColorHex = next)
            }, label = { Text("Color") })
            AssistChip(onClick = {
                val rows = state.tableRows.toMutableList()
                if (rows.isEmpty()) {
                    rows += listOf("Column 1", "Column 2", "Column 3")
                    rows += listOf("Value 1", "Value 2", "Value 3")
                } else {
                    rows += listOf("Row ${rows.size}", "", "")
                }
                state = state.copy(tableRows = rows)
            }, leadingIcon = { Icon(Icons.Filled.TableChart, null, Modifier.size(16.dp)) }, label = { Text("+ Table") })
            AssistChip(onClick = { showMeta = !showMeta }, label = { Text("Header/Footer") })
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(
                value = state.title,
                onValueChange = { state = state.copy(title = it) },
                label = { Text("Document Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (showMeta) {
                OutlinedTextField(
                    value = state.header,
                    onValueChange = { state = state.copy(header = it) },
                    label = { Text("Header") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.footer,
                    onValueChange = { state = state.copy(footer = it) },
                    label = { Text("Footer") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Include Page Numbers")
                    Switch(checked = state.includePageNumbers, onCheckedChange = { state = state.copy(includePageNumbers = it) })
                }
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color.White,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedTextField(
                    value = state.body,
                    onValueChange = { state = state.copy(body = it) },
                    placeholder = { Text("Start typing your Word document...") },
                    textStyle = TextStyle(
                        fontSize = state.fontSizeSp.sp,
                        fontWeight = if (state.bold) FontWeight.Bold else FontWeight.Normal,
                        fontStyle = if (state.italic) FontStyle.Italic else FontStyle.Normal,
                        textDecoration = if (state.underline) TextDecoration.Underline else TextDecoration.None,
                        textAlign = textAlign,
                        color = textColor
                    ),
                    modifier = Modifier.fillMaxWidth().height(360.dp).padding(4.dp)
                )
            }

            if (state.tableRows.isNotEmpty()) {
                Text("Embedded Table", style = MaterialTheme.typography.titleSmall)
                state.tableRows.forEachIndexed { rIdx, row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        row.forEachIndexed { cIdx, cell ->
                            OutlinedTextField(
                                value = cell,
                                onValueChange = { v ->
                                    val updated = state.tableRows.mapIndexed { ri, r ->
                                        if (ri != rIdx) r else r.mapIndexed { ci, c -> if (ci == cIdx) v else c }
                                    }
                                    state = state.copy(tableRows = updated)
                                },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                AssistChip(
                    onClick = { state = state.copy(tableRows = state.tableRows + listOf(List(state.tableRows.first().size) { "" })) },
                    leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) },
                    label = { Text("Add Table Row") }
                )
            }
        }
    }
}
