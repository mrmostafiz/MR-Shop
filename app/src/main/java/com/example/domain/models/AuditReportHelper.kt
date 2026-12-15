package com.example.domain.models

import com.example.data.entities.ExpenseEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.StockMovementEntity
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

data class AuditStockRow(
    val productUuid: String,
    val productName: String,
    val sku: String,
    val stockedQty: Int,
    val purchasePrice: Double,
    val linePurchaseTotal: Double
)

data class AuditReportData(
    val startMs: Long,
    val endMs: Long,
    val stockedRows: List<AuditStockRow>,
    val totalStockUnits: Int,
    val totalStockPurchaseValue: Double,
    val totalSales: Double,
    val totalPurchases: Double,
    val totalExpenses: Double,
    val grossProfit: Double,
    val netProfit: Double,
    val salesCount: Int
)

data class CompletedMonthPeriod(
    val periodKey: String,      // yyyy-MM e.g. 2026-11
    val folderName: String,     // MMMM yyyy e.g. November 2026
    val fileName: String,       // Audit_Report_November_2026.pdf
    val startMs: Long,
    val endMs: Long
)

object AuditReportHelper {
    private val PURCHASE_MOVEMENT_TYPES = setOf("PURCHASE", "STOCK_IN", "OPENING")

    fun compute(
        products: List<ProductEntity>,
        sales: List<SaleEntity>,
        stockMovements: List<StockMovementEntity>,
        expenses: List<ExpenseEntity>,
        startMs: Long,
        endMs: Long
    ): AuditReportData {
        val stockedRows = products
            .asSequence()
            .filter { it.currentStock > 0 }
            .sortedBy { it.name.lowercase(Locale.US) }
            .map { p ->
                val qty = p.currentStock
                val cost = p.purchasePrice.coerceAtLeast(0.0)
                AuditStockRow(
                    productUuid = p.uuid,
                    productName = p.name,
                    sku = p.sku,
                    stockedQty = qty,
                    purchasePrice = cost,
                    linePurchaseTotal = qty * cost
                )
            }
            .toList()

        val totalStockUnits = stockedRows.sumOf { it.stockedQty }
        val totalStockPurchaseValue = stockedRows.sumOf { it.linePurchaseTotal }

        val periodSales = sales.filter { it.saleDate in startMs..endMs }
        val totalSales = periodSales.sumOf { it.grandTotal }
        val grossProfit = periodSales.sumOf { it.grossProfit }

        val totalPurchases = stockMovements
            .asSequence()
            .filter { it.createdAt in startMs..endMs && it.movementType.uppercase(Locale.US) in PURCHASE_MOVEMENT_TYPES }
            .sumOf { kotlin.math.abs(it.quantityDelta) * it.unitCost.coerceAtLeast(0.0) }

        val totalExpenses = expenses
            .asSequence()
            .filter { it.expenseDate in startMs..endMs }
            .sumOf { it.amount.coerceAtLeast(0.0) }

        val netProfit = grossProfit - totalExpenses

        return AuditReportData(
            startMs = startMs,
            endMs = endMs,
            stockedRows = stockedRows,
            totalStockUnits = totalStockUnits,
            totalStockPurchaseValue = totalStockPurchaseValue,
            totalSales = totalSales,
            totalPurchases = totalPurchases,
            totalExpenses = totalExpenses,
            grossProfit = grossProfit,
            netProfit = netProfit,
            salesCount = periodSales.size
        )
    }

    fun completedMonthsNeedingReport(
        nowMs: Long,
        earliestActivityMs: Long,
        uploadedPeriods: Set<String>,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<CompletedMonthPeriod> {
        val currentYm = YearMonth.from(Instant.ofEpochMilli(nowMs).atZone(zone))
        val lastCompletedYm = currentYm.minusMonths(1)
        val earliestYm = if (earliestActivityMs > 0L) {
            YearMonth.from(Instant.ofEpochMilli(earliestActivityMs).atZone(zone))
        } else {
            lastCompletedYm
        }
        // Cap lookback to max 12 completed months so new devices don't create empty years of reports
        val minAllowedYm = lastCompletedYm.minusMonths(11)
        val startYm = if (earliestYm.isAfter(lastCompletedYm)) {
            lastCompletedYm
        } else if (earliestYm.isBefore(minAllowedYm)) {
            minAllowedYm
        } else {
            earliestYm
        }

        val folderFmt = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
        val fileFmt = DateTimeFormatter.ofPattern("MMMM_yyyy", Locale.US)
        val out = mutableListOf<CompletedMonthPeriod>()
        var cursor = startYm
        while (!cursor.isAfter(lastCompletedYm)) {
            val key = cursor.toString() // yyyy-MM
            if (key !in uploadedPeriods) {
                val monthStart = cursor.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val monthEnd = cursor.atEndOfMonth().atTime(23, 59, 59, 999_000_000)
                    .atZone(zone).toInstant().toEpochMilli()
                val folderName = cursor.atDay(1).format(folderFmt)
                val fileName = "Audit_Report_${cursor.atDay(1).format(fileFmt)}.pdf"
                out.add(
                    CompletedMonthPeriod(
                        periodKey = key,
                        folderName = folderName,
                        fileName = fileName,
                        startMs = monthStart,
                        endMs = monthEnd
                    )
                )
            }
            cursor = cursor.plusMonths(1)
        }
        return out
    }
}
