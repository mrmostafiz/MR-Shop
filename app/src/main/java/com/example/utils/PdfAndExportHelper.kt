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
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.domain.models.AuditReportData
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

    fun localizeInvoiceCustomerName(rawName: String, language: AppLanguage): String {
        val lower = rawName.trim().lowercase()
        val isWalkIn = lower.isEmpty() ||
            lower == "walk-in" ||
            lower == "walk in" ||
            lower == "walk-in customer" ||
            lower == "general customer" ||
            lower.contains("সাধারণ ক্রেতা") ||
            lower.contains("সাধারন ক্রেতা") ||
            lower.contains("সাধারণ কাষ্টমার") ||
            lower.contains("সাধারন কাষ্টমার") ||
            lower.contains("general customer (")
        return if (isWalkIn) {
            if (language == AppLanguage.BANGLA) "সাধারণ ক্রেতা" else "Walk-in Customer"
        } else {
            rawName
        }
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
        val file = File(dir, "${sale.invoiceNumber}_${language.code}.pdf")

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
            textSize = 18f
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
            textSize = 9.5f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#D1D5DB")
            strokeWidth = 1f
        }
        val tableHeaderBg = Paint().apply { color = Color.argb(175, 239, 246, 255) }

        val logoBitmap = rememberLogoBitmapOrNull(context, settings.shopLogoUri)
        val qrBitmap = ImageCompressionHelper.generateQrBitmap(settings.facebookPageUrl, 240)

        // 3-Column Header: Left = Shop Logo, Center = Shop Info, Right = Facebook Page QR
        val headerHeight = 108f

        // Centered Shop Logo Watermark behind body (clear ~22% opacity in white body space)
        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val wmMax = 300f
            val ratio = minOf(wmMax / logoBitmap.width.toFloat(), wmMax / logoBitmap.height.toFloat())
            val wmW = logoBitmap.width * ratio
            val wmH = logoBitmap.height * ratio
            val bodyTop = headerHeight + 16f
            val bodyBottom = pageHeight - 64f
            val cx = (pageWidth - wmW) / 2f
            val cy = bodyTop + ((bodyBottom - bodyTop) - wmH) / 2f
            val wmPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                alpha = 56
            }
            canvas.drawBitmap(
                logoBitmap,
                null,
                android.graphics.RectF(cx, cy, cx + wmW, cy + wmH),
                wmPaint
            )
        }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerHeight, headerBg)

        if (logoBitmap != null && !logoBitmap.isRecycled) {
            val boxMax = 66f
            val ratio = minOf(boxMax / logoBitmap.width.toFloat(), boxMax / logoBitmap.height.toFloat())
            val drawW = logoBitmap.width * ratio
            val drawH = logoBitmap.height * ratio
            val leftX = 24f + (boxMax - drawW) / 2f
            val topY = 18f + (boxMax - drawH) / 2f
            val bmpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            canvas.drawBitmap(
                logoBitmap,
                null,
                android.graphics.RectF(leftX, topY, leftX + drawW, topY + drawH),
                bmpPaint
            )
        }

        val centerShopPaint = TextPaint(navyPaint).apply { textAlign = Paint.Align.CENTER }
        val centerInfoPaint = TextPaint(bodyPaint).apply {
            textAlign = Paint.Align.CENTER
            color = Color.parseColor("#0D2B5C")
            textSize = 10.5f
        }
        val centerX = pageWidth / 2f
        canvas.drawText(settings.shopName, centerX, 36f, centerShopPaint)
        canvas.drawText(settings.shopAddress, centerX, 56f, centerInfoPaint)
        canvas.drawText("${strings.phoneNumber}: ${settings.shopPhone}", centerX, 74f, centerInfoPaint)

        if (qrBitmap != null && !qrBitmap.isRecycled) {
            val qrSize = 62f
            val qrX = pageWidth - 24f - qrSize
            val qrY = 12f
            val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            canvas.drawRoundRect(
                android.graphics.RectF(qrX - 3f, qrY - 3f, qrX + qrSize + 3f, qrY + qrSize + 3f),
                6f,
                6f,
                cardPaint
            )
            canvas.drawBitmap(
                qrBitmap,
                null,
                android.graphics.RectF(qrX, qrY, qrX + qrSize, qrY + qrSize),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
            val qrCaptionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0D2B5C")
                typeface = Typeface.create(tf, Typeface.BOLD)
                textSize = 8.5f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(strings.facebookPageQrLabel, qrX + qrSize / 2f, qrY + qrSize + 13f, qrCaptionPaint)
        }

        // Invoice metadata
        var y = 136f
        canvas.drawText(strings.invoiceTitle, 32f, y, titlePaint)
        val metaRight = "${strings.invoiceNo}: ${sale.invoiceNumber}"
        canvas.drawText(metaRight, 336f, y, boldBodyPaint)
        y += 20f
        val localizedCustomer = localizeInvoiceCustomerName(sale.customerName, language)
        canvas.drawText("${strings.customerName}: $localizedCustomer", 32f, y, bodyPaint)
        canvas.drawText(
            "${strings.dateAndTime}: ${DateTimeUtils.formatDateTime(sale.saleDate, language)}",
            336f,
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
        canvas.drawText("${strings.paymentMethod}: $methodLabel", 336f, y, bodyPaint)

        y += 22f
        canvas.drawLine(32f, y, pageWidth - 32f, y, linePaint)
        y += 10f

        // Table Header
        canvas.drawRect(32f, y, pageWidth - 32f, y + 26f, tableHeaderBg)
        canvas.drawText(strings.invoiceItemHeader, 40f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.invoiceQtyHeader, 285f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.invoicePriceHeader, 345f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.discount, 420f, y + 17f, boldBodyPaint)
        canvas.drawText(strings.invoiceTotalHeader, 495f, y + 17f, boldBodyPaint)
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
            canvas.drawText(CurrencyFormatter.formatBdt(item.discount), 420f, y, bodyPaint)
            canvas.drawText(CurrencyFormatter.formatBdt(item.lineTotal), 495f, y, boldBodyPaint)
            y += 18f
            if (item.warrantyPeriod.isNotBlank()) {
                canvas.drawText("${strings.warrantyPeriod}: ${item.warrantyPeriod}", 48f, y - 3f, mutedPaint)
                y += 12f
            }
            if (item.returnedQuantity > 0) {
                canvas.drawText("${strings.returnedLabel}: ${item.returnedQuantity}", 48f, y - 3f, mutedPaint)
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
        canvas.drawText("${strings.invoicePaidLabel} ($methodLabel):", 360f, y, boldBodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.paidAmount), 485f, y, boldBodyPaint)
        y += 18f
        canvas.drawText("${strings.dueAmount}:", 360f, y, boldBodyPaint)
        canvas.drawText(CurrencyFormatter.formatBdt(sale.dueAmount), 485f, y, boldBodyPaint)

        // Footer
        canvas.drawLine(32f, pageHeight - 64f, pageWidth - 32f, pageHeight - 64f, linePaint)
        val rawFooter = settings.invoiceFooter.trim()
        val footerText = if (
            rawFooter.isBlank() ||
            rawFooter.contains("ধন্যবাদ! আবার আসবেন। / Thank you", ignoreCase = true)
        ) {
            strings.thankYouInvoiceMsg
        } else {
            rawFooter
        }
        canvas.drawText(footerText, 32f, pageHeight - 42f, mutedPaint)

        doc.finishPage(page)
        FileOutputStream(file).use { out -> doc.writeTo(out) }
        doc.close()
        return file
    }

    private fun rememberLogoBitmapOrNull(context: Context, logoUri: String): android.graphics.Bitmap? =
        ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, logoUri)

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

    fun generateAuditReportPdf(
        context: Context,
        fileName: String,
        settings: ShopSettingsState,
        language: AppLanguage,
        audit: AuditReportData,
        canViewProfit: Boolean = true
    ): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val cleanFileName = if (fileName.endsWith(".pdf", ignoreCase = true)) fileName else "$fileName.pdf"
        val file = File(dir, cleanFileName)
        val doc = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val tf = getBengaliTypeface(context)
        val strings = stringsFor(language)

        val headerBg = Paint().apply { color = Color.parseColor("#FFC400") }
        val tableHeaderBg = Paint().apply { color = Color.parseColor("#EFF6FF") }
        val totalRowBg = Paint().apply { color = Color.parseColor("#FEF3C7") }
        val summaryCardBg = Paint().apply { color = Color.parseColor("#F8FAFC") }
        val navyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D2B5C")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 17f
        }
        val subtitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D2B5C")
            typeface = tf
            textSize = 10.5f
        }
        val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0D2B5C")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 12f
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#111827")
            typeface = Typeface.create(tf, Typeface.BOLD)
            textSize = 10.5f
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1F2937")
            typeface = tf
            textSize = 10f
        }
        val rightBoldPaint = TextPaint(boldPaint).apply { textAlign = Paint.Align.RIGHT }
        val rightBodyPaint = TextPaint(bodyPaint).apply { textAlign = Paint.Align.RIGHT }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6B7280")
            typeface = tf
            textSize = 9f
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#E5E7EB")
            strokeWidth = 1f
        }
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }

        val auditTitle = if (language == AppLanguage.BANGLA) "স্টক ও হিসাব অডিট রিপোর্ট" else "Shop Stock & Financial Audit Report"
        val periodText = "${DateTimeUtils.formatDate(audit.startMs, language)} — ${DateTimeUtils.formatDate(audit.endMs, language)}"
        val col1Header = if (language == AppLanguage.BANGLA) "স্টককৃত পণ্য ও পরিমাণ" else "Stocked Product & Qty"
        val col2Header = if (language == AppLanguage.BANGLA) "ক্রয়মূল্য (একক)" else "Purchase Price"
        val col3Header = if (language == AppLanguage.BANGLA) "মোট মূল্য (সংখ্যা × ক্রয়)" else "Total Value (Qty × Cost)"
        val totalLabel = if (language == AppLanguage.BANGLA) "সর্বমোট (${audit.totalStockUnits} পিস)" else "Grand Total (${audit.totalStockUnits} units)"

        val col1X = 32f
        val col2RightX = 415f
        val col3RightX = pageWidth - 32f

        fun drawTableHeader(canvas: Canvas, topY: Float): Float {
            canvas.drawRect(28f, topY, pageWidth - 28f, topY + 24f, tableHeaderBg)
            canvas.drawText(col1Header, col1X, topY + 16f, boldPaint)
            canvas.drawText(col2Header, col2RightX, topY + 16f, rightBoldPaint)
            canvas.drawText(col3Header, col3RightX, topY + 16f, rightBoldPaint)
            return topY + 32f
        }

        val rows = audit.stockedRows
        var rowIdx = 0
        var pageNum = 1
        var totalsDrawn = false

        while (rowIdx < rows.size || !totalsDrawn || pageNum == 1) {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            val canvas = page.canvas
            var y = 28f

            if (pageNum == 1) {
                canvas.drawRect(0f, 0f, pageWidth.toFloat(), 84f, headerBg)
                canvas.drawText("${settings.shopName} — $auditTitle", 28f, 36f, navyPaint)
                canvas.drawText("${strings.dateAndTime}: $periodText", 28f, 58f, subtitlePaint)
                canvas.drawText("${strings.phoneNumber}: ${settings.shopPhone}", pageWidth - 28f, 58f, TextPaint(subtitlePaint).apply { textAlign = Paint.Align.RIGHT })
                y = 104f
            } else {
                canvas.drawText("$auditTitle ($periodText) — Page $pageNum", 28f, 34f, mutedPaint)
                y = 52f
            }

            if (rowIdx < rows.size || pageNum == 1) {
                if (pageNum == 1) {
                    canvas.drawText(
                        if (language == AppLanguage.BANGLA) "১। বর্তমান স্টক তালিকা (শুধু স্টক আছে)" else "1. Currently Stocked Products",
                        28f,
                        y,
                        sectionPaint
                    )
                    y += 12f
                }
                y = drawTableHeader(canvas, y)

                if (rows.isEmpty() && pageNum == 1) {
                    canvas.drawText(strings.noDataYet, col1X, y + 6f, mutedPaint)
                    y += 24f
                } else {
                    while (rowIdx < rows.size && y < pageHeight - 72f) {
                        val row = rows[rowIdx]
                        val qtyText = if (language == AppLanguage.BANGLA) "${row.stockedQty} পিস" else "${row.stockedQty} pcs"
                        val suffix = " ($qtyText)"
                        val maxCol1Width = (col2RightX - col1X - 96f).coerceAtLeast(140f)
                        val maxNameWidth = (maxCol1Width - bodyPaint.measureText(suffix)).coerceAtLeast(60f)
                        val namePart = TextUtils.ellipsize(
                            row.productName,
                            bodyPaint,
                            maxNameWidth,
                            TextUtils.TruncateAt.END
                        ).toString()
                        canvas.drawText("$namePart$suffix", col1X, y, bodyPaint)
                        canvas.drawText(CurrencyFormatter.formatBdt(row.purchasePrice), col2RightX, y, rightBodyPaint)
                        canvas.drawText(CurrencyFormatter.formatBdt(row.linePurchaseTotal), col3RightX, y, rightBoldPaint)
                        y += 14f
                        canvas.drawLine(28f, y - 4f, pageWidth - 28f, y - 4f, linePaint)
                        y += 6f
                        rowIdx++
                    }
                }
            }

            val neededFooterSpace = if (canViewProfit) 210f else 168f
            if (rowIdx >= rows.size && !totalsDrawn && y <= pageHeight - neededFooterSpace) {
                // Draw Stock Totals Row + Period Summary Block
                canvas.drawRect(28f, y - 4f, pageWidth - 28f, y + 20f, totalRowBg)
                canvas.drawText(totalLabel, col1X, y + 12f, boldPaint)
                canvas.drawText(CurrencyFormatter.formatBdt(audit.totalStockPurchaseValue), col3RightX, y + 12f, rightBoldPaint)
                y += 38f

                canvas.drawText(
                    if (language == AppLanguage.BANGLA) "২। নির্ধারিত সময়ের আর্থিক সারসংক্ষেপ" else "2. Selected Period Financial Summary",
                    28f,
                    y,
                    sectionPaint
                )
                y += 10f
                val boxHeight = if (canViewProfit) 114f else 72f
                canvas.drawRoundRect(
                    android.graphics.RectF(28f, y, pageWidth - 28f, y + boxHeight),
                    8f,
                    8f,
                    summaryCardBg
                )
                canvas.drawRoundRect(
                    android.graphics.RectF(28f, y, pageWidth - 28f, y + boxHeight),
                    8f,
                    8f,
                    borderPaint
                )
                var sy = y + 22f
                val salesLbl = if (language == AppLanguage.BANGLA) "মোট বিক্রি (${audit.salesCount}টি)" else "Total Sales (${audit.salesCount})"
                val purchaseLbl = if (language == AppLanguage.BANGLA) "মোট ক্রয়" else "Total Purchase"
                val expenseLbl = if (language == AppLanguage.BANGLA) "মোট খরচ" else "Total Expenses"
                val grossLbl = if (language == AppLanguage.BANGLA) "মোট লাভ (Gross Profit)" else "Gross Profit"
                val netLbl = if (language == AppLanguage.BANGLA) "নিট লাভ (Net Profit)" else "Net Profit"

                canvas.drawText(salesLbl, 40f, sy, boldPaint)
                canvas.drawText(CurrencyFormatter.formatBdt(audit.totalSales), pageWidth - 40f, sy, rightBoldPaint)
                sy += 18f
                canvas.drawText(purchaseLbl, 40f, sy, boldPaint)
                canvas.drawText(CurrencyFormatter.formatBdt(audit.totalPurchases), pageWidth - 40f, sy, rightBoldPaint)
                if (canViewProfit) {
                    sy += 18f
                    canvas.drawText(expenseLbl, 40f, sy, bodyPaint)
                    canvas.drawText(CurrencyFormatter.formatBdt(audit.totalExpenses), pageWidth - 40f, sy, rightBodyPaint)
                    sy += 18f
                    canvas.drawText(grossLbl, 40f, sy, boldPaint)
                    canvas.drawText(CurrencyFormatter.formatBdt(audit.grossProfit), pageWidth - 40f, sy, rightBoldPaint)
                    sy += 18f
                    canvas.drawText(netLbl, 40f, sy, boldPaint)
                    canvas.drawText(CurrencyFormatter.formatBdt(audit.netProfit), pageWidth - 40f, sy, rightBoldPaint)
                }
                totalsDrawn = true
            }

            canvas.drawText(
                "MR Shop Audit • Generated ${DateTimeUtils.formatDateTime(System.currentTimeMillis(), language)}",
                28f,
                pageHeight - 20f,
                mutedPaint
            )
            doc.finishPage(page)
            pageNum++
            if (rowIdx >= rows.size && totalsDrawn) break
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
