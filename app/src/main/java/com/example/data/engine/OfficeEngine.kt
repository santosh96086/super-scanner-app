package com.example.data.engine

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.FileOutputStream
import java.io.StringReader
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

// --- WORD (DOCX) MODEL & ENGINE ---
data class WordDocState(
    val title: String = "Untitled Document",
    val body: String = "",
    val header: String = "",
    val footer: String = "",
    val fontFamily: String = "Sans Serif",
    val fontSizeSp: Float = 14f,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val textColorHex: String = "#0F172A",
    val alignment: String = "LEFT", // LEFT, CENTER, RIGHT
    val listStyle: String = "NONE", // NONE, BULLET, NUMBER
    val marginDp: Int = 24,
    val includePageNumbers: Boolean = true,
    val tableRows: List<List<String>> = emptyList()
)

// --- EXCEL (XLSX / CSV) MODEL & ENGINE ---
data class ExcelSheet(
    val name: String,
    val rows: List<List<String>>,
    val bgColors: Map<String, String> = emptyMap(), // "r,c" -> hex
    val textColors: Map<String, String> = emptyMap(),
    val bordered: Boolean = true,
    val mergedCells: List<String> = emptyList()
)

data class ExcelWorkbookState(
    val title: String = "Spreadsheet",
    val sheets: List<ExcelSheet> = listOf(
        ExcelSheet("Sheet1", listOf(
            listOf("Item", "Qty", "Price", "Total"),
            listOf("Scanner Paper", "5", "120", "=B2*C2"),
            listOf("Ink Cartridge", "2", "450", "=B3*C3"),
            listOf("Summary", "=SUM(B2:B3)", "", "=SUM(D2:D3)")
        ))
    )
)

// --- POWERPOINT (PPTX) MODEL & ENGINE ---
data class PptSlide(
    val id: String = System.nanoTime().toString(),
    val title: String = "Slide Title",
    val body: String = "Tap to edit slide content",
    val bgHex: String = "#0A1E39",
    val textHex: String = "#FFFFFF",
    val shapeLabel: String = ""
)

object OfficeEngine {

    private fun escapeXml(input: String): String =
        input.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    // ===================== DOCX =====================
    suspend fun readDocx(file: File): WordDocState = withContext(Dispatchers.IO) {
        if (file.extension.lowercase() == "txt" || file.extension.lowercase() == "doc") {
            val txt = try { file.readText() } catch (_: Exception) { "" }
            return@withContext WordDocState(title = file.nameWithoutExtension, body = txt)
        }
        try {
            val sb = StringBuilder()
            val tableRows = mutableListOf<List<String>>()
            ZipFile(file).use { zip ->
                val entry = zip.getEntry("word/document.xml") ?: return@withContext WordDocState(title = file.nameWithoutExtension)
                val xml = zip.getInputStream(entry).bufferedReader().readText()
                val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
                parser.setInput(StringReader(xml))
                var inText = false
                var inTable = false
                var inCell = false
                val curRow = mutableListOf<String>()
                val curCell = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    when (event) {
                        XmlPullParser.START_TAG -> when (parser.name.substringAfter(':')) {
                            "tbl" -> inTable = true
                            "tr" -> if (inTable) curRow.clear()
                            "tc" -> if (inTable) { inCell = true; curCell.clear() }
                            "t" -> inText = true
                            "br" -> if (inCell) curCell.append(" ") else sb.append("\n")
                        }
                        XmlPullParser.TEXT -> if (inText) {
                            if (inCell) curCell.append(parser.text) else sb.append(parser.text)
                        }
                        XmlPullParser.END_TAG -> when (parser.name.substringAfter(':')) {
                            "t" -> inText = false
                            "p" -> if (!inTable) sb.append("\n")
                            "tc" -> if (inTable) { curRow += curCell.toString().trim(); inCell = false }
                            "tr" -> if (inTable && curRow.isNotEmpty()) tableRows += curRow.toList()
                            "tbl" -> inTable = false
                        }
                    }
                    event = parser.next()
                }
            }
            WordDocState(
                title = file.nameWithoutExtension,
                body = sb.toString().trim(),
                tableRows = tableRows
            )
        } catch (_: Exception) {
            WordDocState(title = file.nameWithoutExtension, body = "")
        }
    }

    suspend fun saveDocx(state: WordDocState, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                outputFile.parentFile?.mkdirs()
                val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
</Types>"""
                val rels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
                val jc = when (state.alignment) {
                    "CENTER" -> "center"
                    "RIGHT" -> "right"
                    else -> "left"
                }
                val rPr = buildString {
                    if (state.bold) append("<w:b/>")
                    if (state.italic) append("<w:i/>")
                    if (state.underline) append("<w:u w:val=\"single\"/>")
                    append("<w:color w:val=\"${state.textColorHex.removePrefix("#")}\"/>")
                    append("<w:sz w:val=\"${(state.fontSizeSp * 2).toInt()}\"/>")
                }
                val lines = state.body.split("\n")
                val parasXml = lines.mapIndexed { idx, line ->
                    val prefix = when (state.listStyle) {
                        "BULLET" -> "• "
                        "NUMBER" -> "${idx + 1}. "
                        else -> ""
                    }
                    "<w:p><w:pPr><w:jc w:val=\"$jc\"/></w:pPr><w:r><w:rPr>$rPr</w:rPr><w:t xml:space=\"preserve\">${escapeXml(prefix + line)}</w:t></w:r></w:p>"
                }.joinToString("")
                val tableXml = if (state.tableRows.isNotEmpty()) {
                    "<w:tbl>" + state.tableRows.joinToString("") { row ->
                        "<w:tr>" + row.joinToString("") { cell ->
                            "<w:tc><w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(cell)}</w:t></w:r></w:p></w:tc>"
                        } + "</w:tr>"
                    } + "</w:tbl>"
                } else ""
                val documentXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>$parasXml$tableXml<w:sectPr/></w:body>
</w:document>"""

                ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
                    zip.putText("[Content_Types].xml", contentTypes)
                    zip.putText("_rels/.rels", rels)
                    zip.putText("word/document.xml", documentXml)
                }
                Result.success(outputFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportWordToPdf(state: WordDocState, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val doc = PdfDocument()
                val pageW = 595
                val pageH = 842
                val margin = state.marginDp.coerceIn(16, 72).toFloat()
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = try { Color.parseColor(state.textColorHex) } catch (_: Exception) { Color.BLACK }
                    textSize = state.fontSizeSp.coerceIn(10f, 32f)
                    val style = when {
                        state.bold && state.italic -> Typeface.BOLD_ITALIC
                        state.bold -> Typeface.BOLD
                        state.italic -> Typeface.ITALIC
                        else -> Typeface.NORMAL
                    }
                    typeface = Typeface.create(Typeface.DEFAULT, style)
                    isUnderlineText = state.underline
                }
                val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#64748B")
                    textSize = 10f
                }

                var pageNum = 1
                var page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                var canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                var y = margin + 16f
                if (state.header.isNotBlank()) {
                    canvas.drawText(state.header, margin, margin, headerPaint)
                    y += 14f
                }

                val maxLineWidth = pageW - margin * 2
                val rawLines = state.body.split("\n")
                val wrappedLines = mutableListOf<String>()
                rawLines.forEachIndexed { idx, line ->
                    val prefix = when (state.listStyle) {
                        "BULLET" -> "• "
                        "NUMBER" -> "${idx + 1}. "
                        else -> ""
                    }
                    val full = prefix + line
                    if (full.isEmpty()) wrappedLines += ""
                    else {
                        val words = full.split(" ")
                        var cur = ""
                        for (w in words) {
                            val candidate = if (cur.isEmpty()) w else "$cur $w"
                            if (paint.measureText(candidate) <= maxLineWidth) cur = candidate
                            else {
                                wrappedLines += cur
                                cur = w
                            }
                        }
                        if (cur.isNotEmpty()) wrappedLines += cur
                    }
                }

                val lineH = paint.textSize * 1.45f
                wrappedLines.forEach { line ->
                    if (y > pageH - margin - 32f) {
                        if (state.footer.isNotBlank()) canvas.drawText(state.footer, margin, pageH - margin + 6f, headerPaint)
                        if (state.includePageNumbers) canvas.drawText("Page $pageNum", pageW - margin - 40f, pageH - margin + 6f, headerPaint)
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                        canvas = page.canvas
                        canvas.drawColor(Color.WHITE)
                        y = margin + 16f
                        if (state.header.isNotBlank()) {
                            canvas.drawText(state.header, margin, margin, headerPaint)
                            y += 14f
                        }
                    }
                    val x = when (state.alignment) {
                        "CENTER" -> (pageW - paint.measureText(line)) / 2f
                        "RIGHT" -> pageW - margin - paint.measureText(line)
                        else -> margin
                    }
                    canvas.drawText(line, x, y, paint)
                    y += lineH
                }

                // Draw table if present
                if (state.tableRows.isNotEmpty()) {
                    y += 16f
                    val colCount = state.tableRows.maxOfOrNull { it.size } ?: 1
                    val cellW = maxLineWidth / colCount.coerceAtLeast(1)
                    val cellH = 26f
                    val borderPaint = Paint().apply {
                        color = Color.parseColor("#CBD5E1")
                        style = Paint.Style.STROKE
                        strokeWidth = 1f
                    }
                    val cellText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.parseColor("#0F172A")
                        textSize = 11f
                    }
                    state.tableRows.forEach { row ->
                        if (y + cellH > pageH - margin - 32f) {
                            doc.finishPage(page)
                            pageNum++
                            page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNum).create())
                            canvas = page.canvas
                            canvas.drawColor(Color.WHITE)
                            y = margin + 16f
                        }
                        for (c in 0 until colCount) {
                            val rect = RectF(margin + c * cellW, y, margin + (c + 1) * cellW, y + cellH)
                            canvas.drawRect(rect, borderPaint)
                            canvas.drawText(row.getOrNull(c).orEmpty().take(24), rect.left + 6f, rect.top + 17f, cellText)
                        }
                        y += cellH
                    }
                }

                if (state.footer.isNotBlank()) canvas.drawText(state.footer, margin, pageH - margin + 6f, headerPaint)
                if (state.includePageNumbers) canvas.drawText("Page $pageNum", pageW - margin - 40f, pageH - margin + 6f, headerPaint)
                doc.finishPage(page)

                outputFile.parentFile?.mkdirs()
                FileOutputStream(outputFile).use { doc.writeTo(it) }
                doc.close()
                Result.success(outputFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    // ===================== XLSX / CSV =====================
    fun evaluateCell(raw: String, rows: List<List<String>>): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("=")) return raw
        val expr = trimmed.removePrefix("=").trim().uppercase()
        return try {
            val fnRegex = Regex("^(SUM|AVERAGE|AVG|MIN|MAX|COUNT)\\(([^)]+)\\)$")
            val match = fnRegex.matchEntire(expr)
            if (match != null) {
                val fn = match.groupValues[1]
                val args = match.groupValues[2].split(",").flatMap { resolveRangeValues(it.trim(), rows) }
                val nums = args.mapNotNull { it.toDoubleOrNull() }
                when (fn) {
                    "SUM" -> formatNum(nums.sum())
                    "AVERAGE", "AVG" -> if (nums.isEmpty()) "0" else formatNum(nums.average())
                    "MIN" -> formatNum(nums.minOrNull() ?: 0.0)
                    "MAX" -> formatNum(nums.maxOrNull() ?: 0.0)
                    "COUNT" -> args.count { it.isNotBlank() }.toString()
                    else -> raw
                }
            } else {
                // Binary arithmetic like =B2*C2 or =A1+A2
                val bin = Regex("^([A-Z]+[0-9]+|[0-9.]+)\\s*([+\\-*/])\\s*([A-Z]+[0-9]+|[0-9.]+)$").matchEntire(expr)
                if (bin != null) {
                    val a = resolveSingleNumeric(bin.groupValues[1], rows)
                    val op = bin.groupValues[2]
                    val b = resolveSingleNumeric(bin.groupValues[3], rows)
                    val res = when (op) {
                        "+" -> a + b
                        "-" -> a - b
                        "*" -> a * b
                        "/" -> if (b == 0.0) Double.NaN else a / b
                        else -> Double.NaN
                    }
                    if (res.isNaN()) "#DIV/0!" else formatNum(res)
                } else raw
            }
        } catch (_: Exception) {
            "#ERR"
        }
    }

    private fun resolveSingleNumeric(token: String, rows: List<List<String>>): Double {
        token.toDoubleOrNull()?.let { return it }
        val (r, c) = parseCellRef(token) ?: return 0.0
        val raw = rows.getOrNull(r)?.getOrNull(c).orEmpty()
        return evaluateCell(raw, rows).toDoubleOrNull() ?: 0.0
    }

    private fun resolveRangeValues(token: String, rows: List<List<String>>): List<String> {
        if (":" in token) {
            val parts = token.split(":")
            val start = parseCellRef(parts[0]) ?: return emptyList()
            val end = parseCellRef(parts[1]) ?: return emptyList()
            val vals = mutableListOf<String>()
            for (r in minOf(start.first, end.first)..maxOf(start.first, end.first)) {
                for (c in minOf(start.second, end.second)..maxOf(start.second, end.second)) {
                    val raw = rows.getOrNull(r)?.getOrNull(c).orEmpty()
                    vals += if (raw.startsWith("=")) evaluateCell(raw, rows) else raw
                }
            }
            return vals
        }
        val ref = parseCellRef(token) ?: return listOf(token)
        val raw = rows.getOrNull(ref.first)?.getOrNull(ref.second).orEmpty()
        return listOf(if (raw.startsWith("=")) evaluateCell(raw, rows) else raw)
    }

    private fun parseCellRef(ref: String): Pair<Int, Int>? {
        val m = Regex("^([A-Z]+)([0-9]+)$").matchEntire(ref.trim().uppercase()) ?: return null
        val colStr = m.groupValues[1]
        val rowNum = m.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        var col = 0
        for (ch in colStr) col = col * 26 + (ch - 'A' + 1)
        return rowNum to (col - 1)
    }

    fun columnLabel(index: Int): String {
        var i = index
        var s = ""
        do {
            s = ('A' + (i % 26)) + s
            i = (i / 26) - 1
        } while (i >= 0)
        return s
    }

    private fun formatNum(value: Double): String =
        if (value == value.toLong().toDouble()) value.toLong().toString()
        else String.format("%.2f", value)

    suspend fun readSpreadsheet(file: File): ExcelWorkbookState = withContext(Dispatchers.IO) {
        if (file.extension.lowercase() == "csv") {
            val rows = try {
                file.readLines().filter { it.isNotBlank() }.map { line -> line.split(",").map { it.trim() } }
            } catch (_: Exception) { emptyList() }
            return@withContext ExcelWorkbookState(
                title = file.nameWithoutExtension,
                sheets = listOf(ExcelSheet("Sheet1", if (rows.isEmpty()) listOf(listOf("", "", "")) else rows))
            )
        }
        try {
            ZipFile(file).use { zip ->
                val shared = mutableListOf<String>()
                zip.getEntry("xl/sharedStrings.xml")?.let { ss ->
                    val xml = zip.getInputStream(ss).bufferedReader().readText()
                    val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
                    p.setInput(StringReader(xml))
                    var inT = false
                    var buf = StringBuilder()
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        when (ev) {
                            XmlPullParser.START_TAG -> if (p.name.substringAfter(':') == "t") { inT = true; buf.clear() }
                            XmlPullParser.TEXT -> if (inT) buf.append(p.text)
                            XmlPullParser.END_TAG -> if (p.name.substringAfter(':') == "t") { shared += buf.toString(); inT = false }
                        }
                        ev = p.next()
                    }
                }
                val sheets = mutableListOf<ExcelSheet>()
                var sheetIdx = 1
                while (zip.getEntry("xl/worksheets/sheet$sheetIdx.xml") != null) {
                    val xml = zip.getInputStream(zip.getEntry("xl/worksheets/sheet$sheetIdx.xml")).bufferedReader().readText()
                    val parsedRows = parseXlsxSheetXml(xml, shared)
                    sheets += ExcelSheet("Sheet$sheetIdx", if (parsedRows.isEmpty()) listOf(listOf("", "", "")) else parsedRows)
                    sheetIdx++
                }
                if (sheets.isEmpty()) return@withContext ExcelWorkbookState(title = file.nameWithoutExtension)
                ExcelWorkbookState(title = file.nameWithoutExtension, sheets = sheets)
            }
        } catch (_: Exception) {
            ExcelWorkbookState(title = file.nameWithoutExtension)
        }
    }

    private fun parseXlsxSheetXml(xml: String, shared: List<String>): List<List<String>> {
        val rows = mutableListOf<MutableList<String>>()
        val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        p.setInput(StringReader(xml))
        var curRow: MutableList<String>? = null
        var curType = ""
        var inV = false
        var inF = false
        val buf = StringBuilder()
        var formula = ""
        var ev = p.eventType
        while (ev != XmlPullParser.END_DOCUMENT) {
            when (ev) {
                XmlPullParser.START_TAG -> when (p.name.substringAfter(':')) {
                    "row" -> curRow = mutableListOf()
                    "c" -> { curType = p.getAttributeValue(null, "t").orEmpty(); formula = "" }
                    "v", "t" -> { inV = true; buf.clear() }
                    "f" -> { inF = true; buf.clear() }
                }
                XmlPullParser.TEXT -> if (inV || inF) buf.append(p.text)
                XmlPullParser.END_TAG -> when (p.name.substringAfter(':')) {
                    "f" -> { formula = buf.toString(); inF = false }
                    "v", "t" -> {
                        val raw = buf.toString()
                        val value = if (formula.isNotBlank()) "=$formula"
                        else if (curType == "s") shared.getOrNull(raw.toIntOrNull() ?: -1) ?: raw
                        else raw
                        curRow?.add(value)
                        inV = false
                    }
                    "row" -> {
                        if (curRow != null && curRow.isNotEmpty()) rows += curRow
                        curRow = null
                    }
                }
            }
            ev = p.next()
        }
        return rows
    }

    suspend fun saveXlsx(workbook: ExcelWorkbookState, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                outputFile.parentFile?.mkdirs()
                val sheetEntries = workbook.sheets.mapIndexed { i, _ ->
                    """<Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
                }.joinToString("")
                val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  $sheetEntries
</Types>"""
                val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
                val wbRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  ${workbook.sheets.mapIndexed { i, _ -> """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>""" }.joinToString("")}
</Relationships>"""
                val wbXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>${workbook.sheets.mapIndexed { i, s -> """<sheet name="${escapeXml(s.name)}" sheetId="${i + 1}" r:id="rId${i + 1}"/>""" }.joinToString("")}</sheets>
</workbook>"""

                ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
                    zip.putText("[Content_Types].xml", contentTypes)
                    zip.putText("_rels/.rels", rootRels)
                    zip.putText("xl/_rels/workbook.xml.rels", wbRels)
                    zip.putText("xl/workbook.xml", wbXml)
                    workbook.sheets.forEachIndexed { idx, sheet ->
                        val rowsXml = sheet.rows.mapIndexed { rIdx, row ->
                            val cells = row.mapIndexed { cIdx, cell ->
                                val ref = "${columnLabel(cIdx)}${rIdx + 1}"
                                if (cell.startsWith("=")) {
                                    val evaluated = evaluateCell(cell, sheet.rows)
                                    """<c r="$ref"><f>${escapeXml(cell.removePrefix("="))}</f><v>${escapeXml(evaluated)}</v></c>"""
                                } else {
                                    """<c r="$ref" t="inlineStr"><is><t>${escapeXml(cell)}</t></is></c>"""
                                }
                            }.joinToString("")
                            """<row r="${rIdx + 1}">$cells</row>"""
                        }.joinToString("")
                        val sheetXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>$rowsXml</sheetData></worksheet>"""
                        zip.putText("xl/worksheets/sheet${idx + 1}.xml", sheetXml)
                    }
                }
                Result.success(outputFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportExcelToPdf(workbook: ExcelWorkbookState, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val doc = PdfDocument()
                val pageW = 842
                val pageH = 595
                val margin = 28f
                val border = Paint().apply { color = Color.parseColor("#CBD5E1"); style = Paint.Style.STROKE; strokeWidth = 1f }
                val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A"); textSize = 11f }
                val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.parseColor("#0A1E39"); textSize = 15f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                workbook.sheets.forEachIndexed { sIdx, sheet ->
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, sIdx + 1).create())
                    val canvas = page.canvas
                    canvas.drawColor(Color.WHITE)
                    canvas.drawText("${workbook.title} — ${sheet.name}", margin, margin + 8f, titleP)
                    val cols = (sheet.rows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
                    val cellW = (pageW - margin * 2) / cols
                    val cellH = 26f
                    var y = margin + 24f
                    sheet.rows.forEachIndexed { rIdx, row ->
                        if (y + cellH <= pageH - margin) {
                            for (cIdx in 0 until cols) {
                                val raw = row.getOrNull(cIdx).orEmpty()
                                val display = evaluateCell(raw, sheet.rows)
                                val rect = RectF(margin + cIdx * cellW, y, margin + (cIdx + 1) * cellW, y + cellH)
                                val bgHex = sheet.bgColors["$rIdx,$cIdx"] ?: if (rIdx == 0) "#E0ECFF" else "#FFFFFF"
                                val bgPaint = Paint().apply { color = try { Color.parseColor(bgHex) } catch (_: Exception) { Color.WHITE } }
                                canvas.drawRect(rect, bgPaint)
                                canvas.drawRect(rect, border)
                                canvas.drawText(display.take(22), rect.left + 6f, rect.top + 17f, text)
                            }
                            y += cellH
                        }
                    }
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

    // ===================== PPTX =====================
    suspend fun readPptx(file: File): List<PptSlide> = withContext(Dispatchers.IO) {
        try {
            val slides = mutableListOf<PptSlide>()
            ZipFile(file).use { zip ->
                var idx = 1
                while (zip.getEntry("ppt/slides/slide$idx.xml") != null) {
                    val xml = zip.getInputStream(zip.getEntry("ppt/slides/slide$idx.xml")).bufferedReader().readText()
                    val texts = mutableListOf<String>()
                    val p = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
                    p.setInput(StringReader(xml))
                    var inT = false
                    val buf = StringBuilder()
                    var ev = p.eventType
                    while (ev != XmlPullParser.END_DOCUMENT) {
                        when (ev) {
                            XmlPullParser.START_TAG -> if (p.name.substringAfter(':') == "t") { inT = true; buf.clear() }
                            XmlPullParser.TEXT -> if (inT) buf.append(p.text)
                            XmlPullParser.END_TAG -> if (p.name.substringAfter(':') == "t") {
                                val t = buf.toString().trim()
                                if (t.isNotEmpty()) texts += t
                                inT = false
                            }
                        }
                        ev = p.next()
                    }
                    slides += PptSlide(
                        title = texts.firstOrNull() ?: "Slide $idx",
                        body = texts.drop(1).joinToString("\n"),
                        bgHex = if (idx == 1) "#0A1E39" else "#FFFFFF",
                        textHex = if (idx == 1) "#FFFFFF" else "#0F172A"
                    )
                    idx++
                }
            }
            if (slides.isEmpty()) listOf(PptSlide(title = file.nameWithoutExtension, body = "")) else slides
        } catch (_: Exception) {
            listOf(PptSlide(title = file.nameWithoutExtension, body = ""))
        }
    }

    suspend fun savePptx(slides: List<PptSlide>, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                outputFile.parentFile?.mkdirs()
                val ctSlides = slides.mapIndexed { i, _ ->
                    """<Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
                }.joinToString("")
                val contentTypes = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
  $ctSlides
</Types>"""
                val rootRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
                val presRels = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  ${slides.mapIndexed { i, _ -> """<Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>""" }.joinToString("")}
</Relationships>"""
                val presXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <p:sldIdLst>${slides.mapIndexed { i, _ -> """<p:sldId id="${256 + i}" r:id="rId${i + 1}"/>""" }.joinToString("")}</p:sldIdLst>
</p:presentation>"""
                ZipOutputStream(FileOutputStream(outputFile)).use { zip ->
                    zip.putText("[Content_Types].xml", contentTypes)
                    zip.putText("_rels/.rels", rootRels)
                    zip.putText("ppt/_rels/presentation.xml.rels", presRels)
                    zip.putText("ppt/presentation.xml", presXml)
                    slides.forEachIndexed { idx, s ->
                        val xml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main">
  <p:cSld><p:spTree>
    <p:sp><p:txBody><a:p><a:r><a:t>${escapeXml(s.title)}</a:t></a:r></a:p></p:txBody></p:sp>
    <p:sp><p:txBody>${s.body.split("\n").joinToString("") { """<a:p><a:r><a:t>${escapeXml(it)}</a:t></a:r></a:p>""" }}</p:txBody></p:sp>
    ${if (s.shapeLabel.isNotBlank()) """<p:sp><p:txBody><a:p><a:r><a:t>${escapeXml(s.shapeLabel)}</a:t></a:r></a:p></p:txBody></p:sp>""" else ""}
  </p:spTree></p:cSld>
</p:sld>"""
                        zip.putText("ppt/slides/slide${idx + 1}.xml", xml)
                    }
                }
                Result.success(outputFile)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun exportSlidesToPdf(slides: List<PptSlide>, outputFile: File): Result<File> =
        withContext(Dispatchers.IO) {
            try {
                val doc = PdfDocument()
                val pageW = 842
                val pageH = 474 // 16:9 widescreen slide
                slides.forEachIndexed { idx, slide ->
                    val page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, idx + 1).create())
                    val canvas: Canvas = page.canvas
                    canvas.drawColor(try { Color.parseColor(slide.bgHex) } catch (_: Exception) { Color.parseColor("#0A1E39") })
                    val fg = try { Color.parseColor(slide.textHex) } catch (_: Exception) { Color.WHITE }
                    val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#38BDF8") }
                    canvas.drawRect(0f, 0f, 12f, pageH.toFloat(), accent)
                    val titleP = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = fg; textSize = 36f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                    }
                    canvas.drawText(slide.title.take(48), 52f, 110f, titleP)
                    val bodyP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; textSize = 20f }
                    var y = 175f
                    slide.body.split("\n").forEach { line ->
                        canvas.drawText(line.take(78), 52f, y, bodyP)
                        y += 32f
                    }
                    if (slide.shapeLabel.isNotBlank()) {
                        val badge = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#1D4ED8") }
                        val rect = RectF(52f, pageH - 100f, 280f, pageH - 56f)
                        canvas.drawRoundRect(rect, 12f, 12f, badge)
                        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 15f }
                        canvas.drawText(slide.shapeLabel.take(26), rect.left + 16f, rect.top + 28f, bp)
                    }
                    val numP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fg; alpha = 160; textSize = 12f }
                    canvas.drawText("${idx + 1} / ${slides.size}", pageW - 64f, pageH - 22f, numP)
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

    private fun ZipOutputStream.putText(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }
}
