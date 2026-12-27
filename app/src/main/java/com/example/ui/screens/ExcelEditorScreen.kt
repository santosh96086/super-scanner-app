package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.engine.ExcelSheet
import com.example.data.engine.ExcelWorkbookState
import com.example.data.engine.OfficeEngine
import com.example.data.engine.SharePrintHelper
import com.example.data.local.LocalDocumentEntity
import com.example.data.model.DocCategory
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.RoyalBlue
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun ExcelEditorScreen(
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

    var workbook by remember { mutableStateOf(ExcelWorkbookState()) }
    var activeSheetIdx by remember { mutableIntStateOf(0) }
    var selectedRow by remember { mutableIntStateOf(0) }
    var selectedCol by remember { mutableIntStateOf(0) }
    var showChart by remember { mutableStateOf(false) }

    LaunchedEffect(existingDoc?.filePath) {
        if (existingDoc != null) {
            workbook = OfficeEngine.readSpreadsheet(File(existingDoc.filePath))
            activeSheetIdx = 0
        }
    }

    val sheet = workbook.sheets.getOrElse(activeSheetIdx) { workbook.sheets.first() }
    val selectedRawValue = sheet.rows.getOrNull(selectedRow)?.getOrNull(selectedCol).orEmpty()

    fun updateSheet(transform: (ExcelSheet) -> ExcelSheet) {
        val next = workbook.sheets.toMutableList()
        next[activeSheetIdx] = transform(sheet)
        workbook = workbook.copy(sheets = next)
    }

    fun updateCell(r: Int, c: Int, value: String) {
        updateSheet { sh ->
            val newRows = sh.rows.mapIndexed { ri, row ->
                if (ri != r) row else row.mapIndexed { ci, old -> if (ci == c) value else old }
            }
            sh.copy(rows = newRows)
        }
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
                Text("Excel (XLSX / CSV)", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                IconButton(onClick = { showChart = !showChart }) {
                    Icon(Icons.Filled.BarChart, contentDescription = "Toggle Chart", tint = Color.White)
                }
                IconButton(onClick = {
                    scope.launch {
                        val out = File(exportsDir, "${workbook.title}.pdf")
                        OfficeEngine.exportExcelToPdf(workbook, out).onSuccess {
                            SharePrintHelper.printPdfFile(context, it)
                        }
                    }
                }) { Icon(Icons.Filled.Print, contentDescription = "Print", tint = Color.White) }
                IconButton(onClick = {
                    scope.launch {
                        val out = File(exportsDir, "${workbook.title}.pdf")
                        OfficeEngine.exportExcelToPdf(workbook, out).onSuccess {
                            onSaved(it, workbook.title, DocCategory.PDF, workbook.sheets.size, "")
                            onNotify("Exported ${workbook.title}.pdf")
                        }
                    }
                }) { Icon(Icons.Filled.PictureAsPdf, contentDescription = "Export PDF", tint = Color.White) }
                IconButton(
                    onClick = {
                        scope.launch {
                            val out = File(docsDir, "${workbook.title.ifBlank { "Spreadsheet" }}.xlsx")
                            OfficeEngine.saveXlsx(workbook, out).onSuccess {
                                onSaved(it, workbook.title, DocCategory.EXCEL, workbook.sheets.size, "")
                                onNotify("Saved ${out.name}")
                            }.onFailure { onNotify(it.localizedMessage ?: "Save failed") }
                        }
                    },
                    modifier = Modifier.testTag("excel_save_button")
                ) { Icon(Icons.Filled.Save, contentDescription = "Save XLSX", tint = Color.White) }
            }
        }

        // Formula Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                Text(
                    "${OfficeEngine.columnLabel(selectedCol)}${selectedRow + 1}",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }
            OutlinedTextField(
                value = selectedRawValue,
                onValueChange = { updateCell(selectedRow, selectedCol, it) },
                placeholder = { Text("Value or =SUM(B2:B4)") },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("excel_formula_input")
            )
        }

        // Tools Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            AssistChip(onClick = {
                val cols = sheet.rows.firstOrNull()?.size ?: 3
                updateSheet { it.copy(rows = it.rows + listOf(List(cols) { "" })) }
            }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) }, label = { Text("Row") })
            AssistChip(onClick = {
                updateSheet { it.copy(rows = it.rows.map { r -> r + "" }) }
            }, leadingIcon = { Icon(Icons.Filled.Add, null, Modifier.size(16.dp)) }, label = { Text("Column") })
            AssistChip(onClick = {
                if (sheet.rows.size > 1) updateSheet { it.copy(rows = it.rows.dropLast(1)) }
            }, label = { Text("- Row") })
            AssistChip(onClick = {
                if ((sheet.rows.firstOrNull()?.size ?: 1) > 1) updateSheet { it.copy(rows = it.rows.map { r -> r.dropLast(1) }) }
            }, label = { Text("- Col") })
            AssistChip(onClick = {
                if (sheet.rows.size > 1) {
                    val header = sheet.rows.first()
                    val body = sheet.rows.drop(1).sortedBy { it.getOrNull(selectedCol).orEmpty().lowercase() }
                    updateSheet { it.copy(rows = listOf(header) + body) }
                    onNotify("Sorted by column ${OfficeEngine.columnLabel(selectedCol)}")
                }
            }, leadingIcon = { Icon(Icons.Filled.SortByAlpha, null, Modifier.size(16.dp)) }, label = { Text("Sort") })
            listOf("SUM", "AVERAGE", "MIN", "MAX", "COUNT").forEach { fn ->
                AssistChip(
                    onClick = { updateCell(selectedRow, selectedCol, "=$fn(B2:B${sheet.rows.size})") },
                    label = { Text(fn) }
                )
            }
            AssistChip(onClick = {
                val key = "$selectedRow,$selectedCol"
                val cur = sheet.bgColors[key]
                val nextHex = when (cur) {
                    null -> "#DBEAFE"
                    "#DBEAFE" -> "#D1FAE5"
                    "#D1FAE5" -> "#FEF3C7"
                    else -> null
                }
                val newMap = sheet.bgColors.toMutableMap()
                if (nextHex == null) newMap.remove(key) else newMap[key] = nextHex
                updateSheet { it.copy(bgColors = newMap) }
            }, label = { Text("Fill") })
        }

        // Optional Live Bar Chart
        if (showChart) {
            val chartValues = sheet.rows.drop(1).mapNotNull { row ->
                val lbl = row.firstOrNull().orEmpty().take(8)
                val raw = row.lastOrNull().orEmpty()
                val num = OfficeEngine.evaluateCell(raw, sheet.rows).toFloatOrNull()
                if (num != null && num > 0f) lbl to num else null
            }
            if (chartValues.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Quick Bar Chart", style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.height(8.dp))
                        val maxVal = chartValues.maxOf { it.second }.coerceAtLeast(1f)
                        Canvas(modifier = Modifier.fillMaxWidth().height(110.dp)) {
                            val slotW = size.width / chartValues.size
                            chartValues.forEachIndexed { idx, (_, v) ->
                                val barH = (v / maxVal) * (size.height - 16f)
                                drawRect(
                                    color = if (idx % 2 == 0) RoyalBlue else ExcelGreen,
                                    topLeft = Offset(idx * slotW + 10f, size.height - barH),
                                    size = Size((slotW - 20f).coerceAtLeast(12f), barH)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Scrollable Spreadsheet Grid
        val colCount = sheet.rows.maxOfOrNull { it.size } ?: 4
        Box(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .horizontalScroll(rememberScrollState())
                .padding(10.dp)
        ) {
            Column {
                // Header Column Letters
                Row {
                    Box(Modifier.size(38.dp, 36.dp).background(MaterialTheme.colorScheme.surfaceVariant).border(0.5.dp, MaterialTheme.colorScheme.outline))
                    for (c in 0 until colCount) {
                        Box(
                            Modifier.size(104.dp, 36.dp).background(MaterialTheme.colorScheme.surfaceVariant).border(0.5.dp, MaterialTheme.colorScheme.outline),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(OfficeEngine.columnLabel(c), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                sheet.rows.forEachIndexed { rIdx, row ->
                    Row {
                        Box(
                            Modifier.size(38.dp, 42.dp).background(MaterialTheme.colorScheme.surfaceVariant).border(0.5.dp, MaterialTheme.colorScheme.outline),
                            contentAlignment = Alignment.Center
                        ) { Text("${rIdx + 1}", style = MaterialTheme.typography.labelSmall) }
                        for (cIdx in 0 until colCount) {
                            val raw = row.getOrNull(cIdx).orEmpty()
                            val display = OfficeEngine.evaluateCell(raw, sheet.rows)
                            val isSel = rIdx == selectedRow && cIdx == selectedCol
                            val bgColor = sheet.bgColors["$rIdx,$cIdx"]?.let {
                                try { Color(android.graphics.Color.parseColor(it)) } catch (_: Exception) { Color.White }
                            } ?: if (rIdx == 0) Color(0xFFE0ECFF) else Color.White
                            Box(
                                modifier = Modifier
                                    .size(104.dp, 42.dp)
                                    .background(bgColor)
                                    .border(if (isSel) 2.dp else 0.5.dp, if (isSel) RoyalBlue else Color(0xFFCBD5E1))
                                    .clickable { selectedRow = rIdx; selectedCol = cIdx }
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    text = display,
                                    color = Color(0xFF0F172A),
                                    fontWeight = if (rIdx == 0 || raw.startsWith("=")) FontWeight.SemiBold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Multiple Worksheet Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .navigationBarsPadding()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            workbook.sheets.forEachIndexed { idx, s ->
                FilterChip(
                    selected = idx == activeSheetIdx,
                    onClick = { activeSheetIdx = idx; selectedRow = 0; selectedCol = 0 },
                    label = { Text(s.name) }
                )
            }
            AssistChip(onClick = {
                val n = workbook.sheets.size + 1
                workbook = workbook.copy(sheets = workbook.sheets + ExcelSheet("Sheet$n", listOf(listOf("A", "B", "C"), listOf("", "", ""))))
                activeSheetIdx = workbook.sheets.lastIndex
            }, label = { Text("+ Sheet") })
        }
    }
}
