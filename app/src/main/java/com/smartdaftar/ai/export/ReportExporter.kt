package com.smartdaftar.ai.export

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.smartdaftar.ai.data.db.TransactionType
import com.smartdaftar.ai.data.repository.SmartDaftarRepository
import com.smartdaftar.ai.domain.DateUtils
import com.smartdaftar.ai.domain.MoneyMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Generates real shareable PDF financial reports (RTL Arabic via StaticLayout)
 * and genuine multi-sheet Excel (.xlsx OOXML) workbooks with zero bloated third-party JARs.
 */
object ReportExporter {

    suspend fun exportPdfReport(
        context: Context,
        repository: SmartDaftarRepository,
        titleAr: String = "التقرير المالي الشخصي - المحاسب الذكي"
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val currencies = repository.getCurrencies()
            val categories = repository.getCategories().associateBy { it.id }
            val persons = repository.getPersons().associateBy { it.id }
            val txs = repository.getAllTransactions()
            val dash = repository.computeDashboard(currencies, categories.values.toList(), txs, emptyList())
            val activeDebts = repository.getAllActiveDebts()
            val baseSym = dash.baseCurrency.symbol

            val doc = PdfDocument()
            val pageWidth = 595 // A4 pt
            val pageHeight = 842
            val margin = 36f
            val contentWidth = (pageWidth - margin * 2).toInt()

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            var y = margin

            fun newPageIfNeeded(neededHeight: Float) {
                if (y + neededHeight > pageHeight - margin) {
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                    canvas = page.canvas
                    y = margin
                }
            }

            fun drawRtlBlock(text: String, size: Float, color: Int, bold: Boolean = false, padBottom: Float = 8f) {
                val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    this.color = color
                    isFakeBoldText = bold
                }
                val layout = StaticLayout.Builder.obtain(text, 0, text.length, tp, contentWidth)
                    .setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                    .setLineSpacing(2f, 1.15f)
                    .build()
                newPageIfNeeded(layout.height + padBottom)
                canvas.save()
                canvas.translate(margin, y)
                layout.draw(canvas)
                canvas.restore()
                y += layout.height + padBottom
            }

            // Header Banner
            val headerPaint = Paint().apply { color = Color.parseColor("#0B6E5B") }
            canvas.drawRoundRect(margin, y, pageWidth - margin, y + 64f, 12f, 12f, headerPaint)
            y += 14f
            drawRtlBlock(titleAr, 16f, Color.WHITE, bold = true, padBottom = 4f)
            drawRtlBlock("تاريخ التصدير: ${DateUtils.formatDateTime(DateUtils.now())} | العملة الأساسية: ${dash.baseCurrency.nameAr}", 10f, Color.parseColor("#D9F2EB"), padBottom = 20f)

            // Summary section
            drawRtlBlock("أولاً: الملخص المالي حسب كل عملة (دون دمج غير واضح)", 13f, Color.parseColor("#0B6E5B"), bold = true)
            dash.currencyBalances.forEach { b ->
                val line = "${b.currency.nameAr}: المتاح ${MoneyMath.formatWithCurrency(b.availableBalanceMinor, b.currency.symbol)} | " +
                    "الدخل ${MoneyMath.formatWithCurrency(b.totalIncomeMinor, b.currency.symbol)} | " +
                    "المصاريف ${MoneyMath.formatWithCurrency(b.totalExpenseMinor, b.currency.symbol)} | " +
                    "لك ${MoneyMath.formatWithCurrency(b.receivableRemainingMinor, b.currency.symbol)} | " +
                    "عليك ${MoneyMath.formatWithCurrency(b.payableRemainingMinor, b.currency.symbol)}"
                drawRtlBlock(line, 10f, Color.parseColor("#1B2623"), padBottom = 6f)
            }

            y += 6f
            drawRtlBlock("المعادل الموحد بالعملة الأساسية ($baseSym):", 11f, Color.parseColor("#094B3E"), bold = true, padBottom = 4f)
            drawRtlBlock(
                "صافي التدفق: ${MoneyMath.formatWithCurrency(dash.unifiedNetFlowBaseMinor, baseSym)} | " +
                    "مصاريف الشهر: ${MoneyMath.formatWithCurrency(dash.unifiedMonthlyExpenseBaseMinor, baseSym)} | " +
                    "دخل الشهر: ${MoneyMath.formatWithCurrency(dash.unifiedMonthlyIncomeBaseMinor, baseSym)}",
                10f, Color.parseColor("#2A3A35"), padBottom = 14f
            )

            // Active debts
            drawRtlBlock("ثانياً: الديون النشطة (${activeDebts.size})", 13f, Color.parseColor("#B8442B"), bold = true)
            if (activeDebts.isEmpty()) {
                drawRtlBlock("لا توجد ديون نشطة حالياً.", 10f, Color.DKGRAY)
            } else {
                activeDebts.forEach { d ->
                    val status = if (d.isOverdue) " [متأخر]" else ""
                    val kind = if (d.debt.type == TransactionType.DEBT_LENT.name) "مستحق لي" else "مستحق عليّ"
                    val due = d.debt.dueDate?.let { " | الاستحقاق: ${DateUtils.formatDate(it)}" } ?: ""
                    drawRtlBlock(
                        "• ${d.person?.name ?: "شخص"} ($kind$status) — المتبقي: ${MoneyMath.formatWithCurrency(d.remainingMinor, d.currency.symbol)}$due",
                        10f, Color.parseColor("#1B2623"), padBottom = 4f
                    )
                }
            }

            y += 10f
            // Top categories
            drawRtlBlock("ثالثاً: أكثر التصنيفات إنفاقاً هذا الشهر", 13f, Color.parseColor("#0B6E5B"), bold = true)
            if (dash.monthlyTopCategories.isEmpty()) {
                drawRtlBlock("لا توجد مصاريف هذا الشهر.", 10f, Color.DKGRAY)
            } else {
                dash.monthlyTopCategories.forEach { c ->
                    drawRtlBlock(
                        "• ${c.nameAr}: ${MoneyMath.formatWithCurrency(c.amountBaseMinor, baseSym)} (${c.percentage}% - ${c.transactionCount} عملية)",
                        10f, Color.parseColor("#1B2623"), padBottom = 3f
                    )
                }
            }

            y += 10f
            // Transactions ledger
            drawRtlBlock("رابعاً: سجل المعاملات (${txs.size} معاملة)", 13f, Color.parseColor("#0B6E5B"), bold = true)
            txs.take(150).forEach { tx ->
                val type = runCatching { TransactionType.valueOf(tx.type).labelAr }.getOrDefault(tx.type)
                val curr = currencies.firstOrNull { it.code == tx.currencyCode }?.symbol ?: tx.currencyCode
                val extra = tx.personId?.let { persons[it]?.name } ?: tx.categoryId?.let { categories[it]?.nameAr } ?: ""
                drawRtlBlock(
                    "${DateUtils.formatDate(tx.timestamp)} | $type | ${MoneyMath.formatWithCurrency(tx.amountMinor, curr)} | ${tx.title}${if (extra.isNotBlank()) " ($extra)" else ""}",
                    9.5f, Color.parseColor("#2A3A35"), padBottom = 3f
                )
            }

            doc.finishPage(page)

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, "SmartDaftar_Report_${System.currentTimeMillis()}.pdf")
            FileOutputStream(outFile).use { doc.writeTo(it) }
            doc.close()
            outFile
        }
    }

    /**
     * Produces a real OOXML .xlsx Excel file with 3 Arabic sheets:
     * Sheet1: الملخص المالي
     * Sheet2: المعاملات
     * Sheet3: الديون النشطة
     */
    suspend fun exportExcelXlsx(
        context: Context,
        repository: SmartDaftarRepository
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val currencies = repository.getCurrencies()
            val currMap = currencies.associateBy { it.code }
            val categories = repository.getCategories().associateBy { it.id }
            val persons = repository.getPersons().associateBy { it.id }
            val txs = repository.getAllTransactions()
            val dash = repository.computeDashboard(currencies, categories.values.toList(), txs, emptyList())
            val activeDebts = repository.getAllActiveDebts()

            val summaryRows = mutableListOf<List<Any>>(
                listOf("العملة", "الرمز", "الرصيد المتاح", "إجمالي الدخل", "إجمالي المصاريف", "ديون لي (متبقية)", "ديون عليّ (متبقية)", "صافي التدفق")
            )
            dash.currencyBalances.forEach { b ->
                summaryRows += listOf(
                    b.currency.nameAr,
                    b.currency.code,
                    MoneyMath.minorToBigDecimal(b.availableBalanceMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(b.totalIncomeMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(b.totalExpenseMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(b.receivableRemainingMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(b.payableRemainingMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(b.netCashFlowMinor).toPlainString()
                )
            }

            val txRows = mutableListOf<List<Any>>(
                listOf("الرقم", "التاريخ", "النوع", "المبلغ", "العملة", "سعر الصرف وقت العملية", "الوصف", "التصنيف", "الشخص", "المصدر", "ملاحظات")
            )
            txs.forEach { tx ->
                val type = runCatching { TransactionType.valueOf(tx.type).labelAr }.getOrDefault(tx.type)
                txRows += listOf(
                    tx.id,
                    DateUtils.formatDateTime(tx.timestamp),
                    type,
                    MoneyMath.minorToBigDecimal(tx.amountMinor).toPlainString(),
                    currMap[tx.currencyCode]?.code ?: tx.currencyCode,
                    MoneyMath.formatRate(tx.exchangeRateMicros),
                    tx.title,
                    tx.categoryId?.let { categories[it]?.nameAr }.orEmpty(),
                    tx.personId?.let { persons[it]?.name }.orEmpty(),
                    tx.source,
                    tx.notes
                )
            }

            val debtRows = mutableListOf<List<Any>>(
                listOf("الشخص", "الهاتف", "النوع", "المبلغ الأصلي", "المسدد", "المتبقي", "العملة", "تاريخ الاستحقاق", "الحالة")
            )
            activeDebts.forEach { d ->
                val type = if (d.debt.type == TransactionType.DEBT_LENT.name) "مستحق لي" else "مستحق عليّ"
                val status = when {
                    d.isOverdue -> "متأخر"
                    d.remainingMinor == 0L -> "مسدد"
                    else -> "نشط"
                }
                debtRows += listOf(
                    d.person?.name.orEmpty(),
                    d.person?.phone.orEmpty(),
                    type,
                    MoneyMath.minorToBigDecimal(d.debt.amountMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(d.repaidMinor).toPlainString(),
                    MoneyMath.minorToBigDecimal(d.remainingMinor).toPlainString(),
                    d.currency.code,
                    d.debt.dueDate?.let { DateUtils.formatDate(it) }.orEmpty(),
                    status
                )
            }

            val dir = File(context.cacheDir, "exports").apply { mkdirs() }
            val outFile = File(dir, "SmartDaftar_Export_${System.currentTimeMillis()}.xlsx")
            writeXlsxWorkbook(
                outFile,
                listOf(
                    "الملخص" to summaryRows,
                    "المعاملات" to txRows,
                    "الديون" to debtRows
                )
            )
            outFile
        }
    }

    private fun writeXlsxWorkbook(file: File, sheets: List<Pair<String, List<List<Any>>>>) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            fun putText(path: String, content: String) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }

            val sheetOverrides = sheets.indices.joinToString("\n") { idx ->
                """<Override PartName="/xl/worksheets/sheet${idx + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            putText(
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  $sheetOverrides
</Types>"""
            )

            putText(
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )

            val sheetTags = sheets.mapIndexed { idx, (name, _) ->
                """<sheet name="${xmlEscape(name)}" sheetId="${idx + 1}" r:id="rId${idx + 1}"/>"""
            }.joinToString("\n    ")
            putText(
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    $sheetTags
  </sheets>
</workbook>"""
            )

            val sheetRels = sheets.indices.joinToString("\n  ") { idx ->
                """<Relationship Id="rId${idx + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${idx + 1}.xml"/>"""
            }
            putText(
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  $sheetRels
  <Relationship Id="rId${sheets.size + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )

            putText(
                "xl/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Arial"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0B6E5B"/></patternFill></fill>
  </fills>
  <borders count="1"><border><left/><right/><top/><bottom/><diagonal/></border></borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
  </cellXfs>
</styleSheet>"""
            )

            sheets.forEachIndexed { sIdx, (_, rows) ->
                val rowsXml = rows.mapIndexed { rIdx, row ->
                    val styleAttr = if (rIdx == 0) """ s="1"""" else ""
                    val cellsXml = row.mapIndexed { cIdx, value ->
                        val ref = "${colLetter(cIdx)}${rIdx + 1}"
                        when (value) {
                            is Number -> """<c r="$ref"$styleAttr><v>$value</v></c>"""
                            else -> {
                                val str = value.toString()
                                val num = str.toBigDecimalOrNull()
                                if (rIdx > 0 && num != null && !str.startsWith("0") && str.length <= 15) {
                                    """<c r="$ref"$styleAttr><v>${num.toPlainString()}</v></c>"""
                                } else {
                                    """<c r="$ref" t="inlineStr"$styleAttr><is><t xml:space="preserve">${xmlEscape(str)}</t></is></c>"""
                                }
                            }
                        }
                    }.joinToString("")
                    """<row r="${rIdx + 1}">$cellsXml</row>"""
                }.joinToString("\n    ")

                putText(
                    "xl/worksheets/sheet${sIdx + 1}.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>
  <sheetData>
    $rowsXml
  </sheetData>
</worksheet>"""
                )
            }
        }
    }

    private fun colLetter(index: Int): String {
        var i = index
        val sb = StringBuilder()
        while (i >= 0) {
            sb.append(('A'.code + (i % 26)).toChar())
            i = i / 26 - 1
        }
        return sb.reverse().toString()
    }

    private fun xmlEscape(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    fun shareFile(context: Context, file: File, mimeType: String, chooserTitle: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, chooserTitle))
    }
}
