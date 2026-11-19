package com.example.utils

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.domain.models.PaymentMethodType
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object PdfAndExportHelper {

    private fun getBengaliTypeface(context: Context): Typeface {
        return runCatching {
            ResourcesCompat.getFont(context, R.font.hind_siliguri) ?: Typeface.DEFAULT
        }.getOrDefault(Typeface.DEFAULT)
    }

    /**
     * Generates a professional customer-facing PDF invoice.
     * IMPORTANT: Purchase price and gross profit are strictly excluded.
     */
    fun generateInvoicePdf(
        context: Context,
        sale: SaleEntity,
        items: List<SaleItemEntity>,
        settings: ShopSettingsState,
        language: AppLanguage
    ): File {
        val dir = File(context.filesDir, "invoices").apply { mkdirs() }
        val file = File(dir, "${sale.invoiceNumber}.pdf")

        val doc = PdfDocument()
        val pageWidth = 595 // A4 width in points
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = doc.startPage(pageInfo)
        val canvas: Canvas = page.canvas

        val tf = getBengaliTypeface(context)
        val strings = stringsFor(language)

        val headerBg = Paint().apply { color = Color.parseColor("#FFC400") }
        val navyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D2B5C")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 20f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 14f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            typeface = tf
            textSize = 11f
        }
        val boldBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 11.5f
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            typeface = tf
            textSize = 10f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 1f
        }
        val tableHeaderBg = Paint().apply { color = Color.parseColor("#EFF6FF") }

        // Header banner
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), 96f, headerBg)
        canvas.drawText(settings.shopName, 32f, 38f, navyPaint)
        canvas.drawText(settings.shopAddress, 32f, 58f, bodyPaint)
        canvas.drawText("${strings.phoneNumber}: ${settings.shopPhone}", 32f, 76f, bodyPaint)

        // Invoice metadata
        var y = 124f
        canvas.drawText(strings.invoiceTitle, 32f, y, titlePaint)
        val metaRight = "${strings.invoiceNo}: ${sale.invoiceNumber}"
        canvas.drawText(metaRight, 340f, y, boldBodyPaint)
        y += 20f
        canvas.drawText("${strings.customerName}: ${sale.customerName}", 32f, y, bodyPaint)
        canvas.drawText(
            "${strings.dateAndTime}: ${DateTimeUtils.formatDateTime(sale.saleDate, language)}",
            340f,
            y,
            mutedPaint
        )
        y += 16f
        if (sale.customerPhone.isNotBlank()) {
            canvas.drawText("${strings.phoneNumber}: ${sale.customerPhone}", 32f, y, bodyPaint)
        }
        val methodLabel = if (sale.paymentMethod == PaymentMethodType.OTHER.name && sale.customPaymentMethod.isNotBlank()) {
            sale.customPaymentMethod
        } else {
            PaymentMethodType.fromName(sale.paymentMethod).label(language)
        }
        canvas.drawText("${strings.paymentMethod}: $methodLabel", 340f, y, bodyPaint)

        y += 22f
        canvas.drawLine(32f, y, pageWidth - 32f, y, linePaint)
        y += 10f

        // Table Header
        canvas.drawRect(32f, y, pageWidth - 32f, y + 26f, tableHeaderBg)
        canvas.drawText(strings.productName, 40f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.quantity, 285f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.unitPrice, 345f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.discount, 425f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.lineTotal, 495f, y + 17f, boldBodyPaint)
        y += 34f

        // Table Rows (No purchase price or profit!)
        for (item in items) {
            if (y > pageHeight - 160) break
            val displayName = if (item.serialOrImei.isNotBlank()) {
                "${item.productName} (${item.serialOrImei})"
            } else {
                item.productName
            }
            val clipped = if (displayName.length > 38) displayName.take(36) + ".." else displayName
            canvas.drawText(clipped, 40f, y, bodyPaint)
            canvas.drawText("${item.quantity}", 295f, y, bodyPaint)
            canvas.drawText(CurrencyFormatter.formatBdt(item.unitPrice), 345f, y, bodyPaint)
            canvas.drawText(CurrencyFormatter.formatBdt(item.discount), 425f, y, bodyPaint)
            canvas.drawText(CurrencyFormatter.formatBdt(item.lineTotal), 495f, y, boldBodyPaint)
            y += 18f
            if (item.warrantyPeriod.isNotBlank()) {
                canvas.drawText("${strings.warrantyPeriod}: ${item.warrantyPeriod}", 48f, y - 3f, mutedPaint)
                y += 12f
            }
            canvas.drawLine(32f, y - 4f, pageWidth - 32f, y - 4f, linePaint)
            y += 6f
        }

        // Totals Summary Box
        y += 12f
        canvas.drawText("${strings.subtotal}:", 360f, y, bodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.subtotal), 485f, y, bodyPaint)
        y += 18f
        canvas.drawText("${strings.discount}:", 360f, y, bodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.discountAmount), 485f, y, bodyPaint)
        y += 18f
        canvas.drawLine(355f, y - 10f, pageWidth - 32f, y - 10f, linePaint)
        canvas.drawText("${strings.grandTotal}:", 360f, y + 4f, titlePaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.grandTotal), 485f, y + 4f, titlePaint)
        y += 22f
        canvas.drawText("${strings.paidAmount}:", 360f, y, boldBodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.paidAmount), 485f, y, boldBodyPaint)
        y += 18f
        canvas.drawText("${strings.dueAmount}:", 360f, y, boldBodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.dueAmount), 485f, y, boldBodyPaint)

        // Footer
        canvas.drawLine(32f, pageHeight - 64f, pageWidth - 32f, pageHeight - 64f, linePaint)
        canvas.drawText(settings.invoiceFooter, 32f, pageHeight - 42f, mutedPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    fun generateReportPdf(
        context: Context,
        fileName: String,
        reportTitle: String,
        settings: ShopSettingsState,
        headers: List<String>,
        rows: List<List<String>>,
        summaryLines: List<Pair<String, String>>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "$fileName.pdf")
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val tf = getBengaliTypeface(context)

        val headerBg = Paint().apply { color = Color.parseColor("#FFC400") }
        val navyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D2B5C")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 18f
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 11f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            typeface = tf
            textSize = 10f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E5E7EB")
            strokeWidth = 1f
        }

        var pageNum = 1
        var rowIndex = 0
        while (rowIndex < rows.size || pageNum == 1) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            val canvas = page.canvas
            var y = 32f

            if (pageNum == 1) {
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 72f, headerBg)
                canvas.drawText("${settings.shopName} — $reportTitle", 28f, 44f, navyPaint)
                y = 94f
                for ((k, v) in summaryLines) {
                    canvas.drawText("$k: $v", 28f, y, boldPaint)
                    y += 16f
                }
                y += 10f
            }

            if (headers.isNotEmpty()) {
                val colWidth = (pageWidth - 56f) / headers.size.coerceAtLeast(1)
                headers.forEachIndexed { idx, h ->
                    val label = if (h.length > 18) h.take(16) + ".." else h
                    canvas.drawText(label, 28f + idx * colWidth, y, boldPaint)
                }
                y += 8f
                canvas.drawLine(28f, y, pageWidth - 28f, y, linePaint)
                y += 14f

                while (rowIndex < rows.size && y < pageHeight - 40f) {
                    val row = rows[rowIndex]
                    row.forEachIndexed { idx, cell ->
                        val label = if (cell.length > 20) cell.take(18) + ".." else cell
                        canvas.drawText(label, 28f + idx * colWidth, y, bodyPaint)
                    }
                    y += 16f
                    canvas.drawLine(28f, y - 4f, pageWidth - 28f, y - 4f, linePaint)
                    rowIndex++
                }
            } else {
                rowIndex = rows.size
            }

            doc.finishPage(page)
            pageNum++
            if (rowIndex >= rows.size) break
        }

        FileOutputStream(file).use { doc.writeTo(it) }
        doc.close()
        return file
    }

    fun generateCsvFile(
        context: Context,
        fileName: String,
        headers: List<String>,
        rows: List<List<String>>
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val file = File(dir, "$fileName.csv")
        val sb = StringBuilder()
        // UTF-8 BOM for Excel Bangla support
        sb.append('\uFEFF')
        sb.append(headers.joinToString(",") { escapeCsv(it) }).append('\n')
        for (row in rows) {
            sb.append(row.joinToString(",") { escapeCsv(it) }).append('\n')
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    private fun escapeCsv(raw: String): String {
        val escaped = raw.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun shareFile(context: Context, file: File, mimeType: String) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooser = Intent.createChooser(intent, file.name).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun printPdfFile(context: Context, file: File, jobName: String) {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(file.name)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    FileInputStream(file).use { input ->
                        FileOutputStream(destination.fileDescriptor).use { output ->
                            input.copyTo(output)
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message)
                }
            }
        }
        printManager.print(jobName, adapter, PrintAttributes.Builder().build())
    }
}
