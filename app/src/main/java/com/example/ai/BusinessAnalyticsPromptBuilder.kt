package com.example.ai

import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.domain.models.InventoryAlertHelper
import com.example.utils.AppLanguage
import com.example.utils.ShopSettingsState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ShopAiContextSummary(
    val promptContext: String,
    val todaySalesTotal: Double,
    val todayNetProfit: Double,
    val totalCustomerDue: Double,
    val tallyNetReceivable: Double,
    val lowStockCount: Int
)

object BusinessAnalyticsPromptBuilder {

    fun buildContext(
        settings: ShopSettingsState,
        products: List<ProductEntity>,
        sales: List<SaleEntity>,
        saleItems: List<SaleItemEntity>,
        expenses: List<ExpenseEntity>,
        customers: List<CustomerEntity>,
        suppliers: List<SupplierEntity>,
        cashBookEntries: List<CashBookEntryEntity>,
        tallyPersons: List<TallyPersonEntity>,
        tallyEntries: List<TallyEntryEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): ShopAiContextSummary {
        val todayStart = startOfDay(nowMs)
        val sevenDaysStart = startOfDaysAgo(nowMs, 6)
        val monthStart = startOfMonth(nowMs)

        val todaySales = sales.filter { it.saleDate >= todayStart }
        val weekSales = sales.filter { it.saleDate >= sevenDaysStart }
        val monthSales = sales.filter { it.saleDate >= monthStart }

        val todayExpenses = expenses.filter { it.expenseDate >= todayStart }
        val weekExpenses = expenses.filter { it.expenseDate >= sevenDaysStart }
        val monthExpenses = expenses.filter { it.expenseDate >= monthStart }

        val todaySalesTotal = todaySales.sumOf { it.grandTotal }
        val todayGrossProfit = todaySales.sumOf { it.grossProfit }
        val todayExpenseTotal = todayExpenses.sumOf { it.amount }
        val todayNetProfit = todayGrossProfit - todayExpenseTotal

        val weekSalesTotal = weekSales.sumOf { it.grandTotal }
        val weekNetProfit = weekSales.sumOf { it.grossProfit } - weekExpenses.sumOf { it.amount }

        val monthSalesTotal = monthSales.sumOf { it.grandTotal }
        val monthExpenseTotal = monthExpenses.sumOf { it.amount }
        val monthNetProfit = monthSales.sumOf { it.grossProfit } - monthExpenseTotal

        val allTimeSalesTotal = sales.sumOf { it.grandTotal }
        val allTimeExpenseTotal = expenses.sumOf { it.amount }
        val allTimeNetProfit = sales.sumOf { it.grossProfit } - allTimeExpenseTotal

        val activeProducts = products.filter { it.status != "INACTIVE" }
        val totalStockQty = activeProducts.sumOf { it.currentStock }
        val stockPurchaseValue = activeProducts.sumOf { it.purchasePrice * it.currentStock.coerceAtLeast(0) }
        val stockSaleValue = activeProducts.sumOf { it.sellingPrice * it.currentStock.coerceAtLeast(0) }

        val alertSummary = InventoryAlertHelper.evaluate(products, settings)
        val lowStockLines = alertSummary.items.take(15).joinToString("; ") { item ->
            "${item.product.name} (stock=${item.product.currentStock}, min=${item.effectiveThreshold})"
        }

        val itemBySaleUuid = saleItems.groupBy { it.saleUuid }
        val topProductsMap = linkedMapOf<String, Pair<Int, Double>>()
        for (item in saleItems) {
            val effectiveQty = (item.quantity - item.returnedQuantity).coerceAtLeast(0)
            if (effectiveQty <= 0) continue
            val prev = topProductsMap[item.productName] ?: (0 to 0.0)
            topProductsMap[item.productName] = (prev.first + effectiveQty) to (prev.second + item.lineTotal)
        }
        val topProducts = topProductsMap.entries
            .sortedByDescending { it.value.second }
            .take(8)
            .joinToString("; ") { (name, pair) ->
                "$name (${pair.first} sold, BDT ${fmtMoney(pair.second)})"
            }

        val activeCustomers = customers.filter { it.isActive }
        val totalCustomerDue = activeCustomers.sumOf { it.totalDue.coerceAtLeast(0.0) }
        val topCustomerDues = activeCustomers
            .filter { it.totalDue > 0.0 }
            .sortedByDescending { it.totalDue }
            .take(10)
            .joinToString("; ") { "${it.name}${if (it.phone.isNotBlank()) " (${it.phone})" else ""}: BDT ${fmtMoney(it.totalDue)}" }

        val totalSupplierDue = suppliers.sumOf { it.totalDue.coerceAtLeast(0.0) }
        val topSupplierDues = suppliers
            .filter { it.totalDue > 0.0 }
            .sortedByDescending { it.totalDue }
            .take(8)
            .joinToString("; ") { "${it.name}: BDT ${fmtMoney(it.totalDue)}" }

        val cashBalance = cashBookEntries.maxByOrNull { it.entryDate * 1000L + it.id }?.balanceAfter ?: 0.0

        val expenseByCategory = monthExpenses
            .groupBy { it.category.ifBlank { "Other" } }
            .mapValues { (_, list) -> list.sumOf { it.amount } }
            .entries
            .sortedByDescending { it.value }
            .take(6)
            .joinToString("; ") { "${it.key}: BDT ${fmtMoney(it.value)}" }

        val tallyReceivable = tallyPersons.filter { it.netBalance > 0.0 }.sumOf { it.netBalance }
        val tallyAdvance = tallyPersons.filter { it.netBalance < 0.0 }.sumOf { -it.netBalance }
        val tallyNetReceivable = tallyReceivable - tallyAdvance
        val tallyPersonLines = tallyPersons
            .sortedByDescending { kotlin.math.abs(it.netBalance) }
            .take(15)
            .joinToString("; ") { p ->
                val statusTag = when {
                    p.netBalance > 0.0 -> "Receivable BDT ${fmtMoney(p.netBalance)}"
                    p.netBalance < 0.0 -> "Advance/Payable BDT ${fmtMoney(-p.netBalance)}"
                    else -> "Settled BDT 0"
                }
                val contactMeta = listOfNotNull(
                    p.phone.takeIf { it.isNotBlank() },
                    p.address.takeIf { it.isNotBlank() }
                ).joinToString(", ")
                "${p.name}${if (contactMeta.isNotBlank()) " ($contactMeta)" else ""}: $statusTag [Given=${fmtMoney(p.totalGiven)}, Received=${fmtMoney(p.totalReceived)}]"
            }

        val dtFmt = SimpleDateFormat("dd MMM yyyy hh:mm a", Locale.ENGLISH)
        val recentTallyEntries = tallyEntries
            .sortedByDescending { it.entryDate }
            .take(15)
            .joinToString("; ") { e ->
                val sign = if (e.entryType == "GIVEN") "GIVEN/CREDIT" else "RECEIVED/PAID"
                val purpose = e.purpose.ifBlank { "No purpose" }
                "${dtFmt.format(Date(e.entryDate))} | ${e.personName} | $sign BDT ${fmtMoney(e.amount)} | Purpose: $purpose"
            }

        val recentSalesLines = sales
            .sortedByDescending { it.saleDate }
            .take(10)
            .joinToString("; ") { s ->
                val lineNames = itemBySaleUuid[s.uuid].orEmpty().take(3).joinToString(",") { it.productName }
                "${s.invoiceNumber} (${dtFmt.format(Date(s.saleDate))}): ${s.customerName} | Total=${fmtMoney(s.grandTotal)}, Paid=${fmtMoney(s.paidAmount)}, Due=${fmtMoney(s.dueAmount)}${if (lineNames.isNotBlank()) " [$lineNames]" else ""}"
            }

        val langPref = if (settings.language == AppLanguage.BANGLA) "Bangla (বাংলা)" else "English"

        val contextText = buildString {
            appendLine("=== MR SHOP LIVE BUSINESS SNAPSHOT ===")
            appendLine("Generated At: ${dtFmt.format(Date(nowMs))}")
            appendLine("Shop Name: ${settings.shopName}")
            if (settings.shopAddress.isNotBlank()) appendLine("Address: ${settings.shopAddress}")
            appendLine("Preferred App Language: $langPref")
            appendLine()
            appendLine("1. SALES & PROFIT SUMMARY (Currency: BDT / ৳):")
            appendLine("- Today (${todaySales.size} invoices): Sales=৳${fmtMoney(todaySalesTotal)}, GrossProfit=৳${fmtMoney(todayGrossProfit)}, Expenses=৳${fmtMoney(todayExpenseTotal)}, NetProfit=৳${fmtMoney(todayNetProfit)}")
            appendLine("- Last 7 Days (${weekSales.size} invoices): Sales=৳${fmtMoney(weekSalesTotal)}, NetProfit=৳${fmtMoney(weekNetProfit)}")
            appendLine("- This Month (${monthSales.size} invoices): Sales=৳${fmtMoney(monthSalesTotal)}, Expenses=৳${fmtMoney(monthExpenseTotal)}, NetProfit=৳${fmtMoney(monthNetProfit)}")
            appendLine("- All Time (${sales.size} invoices): Sales=৳${fmtMoney(allTimeSalesTotal)}, Expenses=৳${fmtMoney(allTimeExpenseTotal)}, NetProfit=৳${fmtMoney(allTimeNetProfit)}")
            appendLine("- Current Cash Book Balance: ৳${fmtMoney(cashBalance)}")
            appendLine()
            appendLine("2. INVENTORY & STOCK:")
            appendLine("- Active Products: ${activeProducts.size} | Total Stock Units: $totalStockQty | Stock Purchase Value: ৳${fmtMoney(stockPurchaseValue)} | Stock Sale Value: ৳${fmtMoney(stockSaleValue)}")
            appendLine("- Low/Out-of-Stock Alerts (${alertSummary.items.size}): ${lowStockLines.ifBlank { "None (all stock healthy)" }}")
            appendLine("- Top Selling Products: ${topProducts.ifBlank { "No sales items yet" }}")
            appendLine()
            appendLine("3. CUSTOMER & SUPPLIER DUES:")
            appendLine("- Customers (${activeCustomers.size}): Total Customer Due=৳${fmtMoney(totalCustomerDue)}")
            if (topCustomerDues.isNotBlank()) appendLine("  Top Customer Dues: $topCustomerDues")
            appendLine("- Suppliers (${suppliers.size}): Total Supplier Payable=৳${fmtMoney(totalSupplierDue)}")
            if (topSupplierDues.isNotBlank()) appendLine("  Top Supplier Dues: $topSupplierDues")
            appendLine()
            appendLine("4. TALLY KHATA (PERSONAL LEDGER):")
            appendLine("- Total Persons: ${tallyPersons.size} | Total Entries: ${tallyEntries.size} | Total Receivable (পাবো)=৳${fmtMoney(tallyReceivable)} | Total Advance/Payable (দেবো)=৳${fmtMoney(tallyAdvance)} | Net Receivable=৳${fmtMoney(tallyNetReceivable)}")
            if (tallyPersonLines.isNotBlank()) appendLine("  Persons: $tallyPersonLines")
            if (recentTallyEntries.isNotBlank()) appendLine("  Recent Tally Entries (Date & Time | Person | Type | Purpose): $recentTallyEntries")
            appendLine()
            appendLine("5. THIS MONTH EXPENSE CATEGORIES:")
            appendLine("- ${expenseByCategory.ifBlank { "No expenses this month" }}")
            appendLine()
            appendLine("6. RECENT SALES:")
            appendLine("- ${recentSalesLines.ifBlank { "No recent sales" }}")
        }

        return ShopAiContextSummary(
            promptContext = contextText,
            todaySalesTotal = todaySalesTotal,
            todayNetProfit = todayNetProfit,
            totalCustomerDue = totalCustomerDue,
            tallyNetReceivable = tallyNetReceivable,
            lowStockCount = alertSummary.items.size
        )
    }

    private fun fmtMoney(v: Double): String {
        val safe = if (v.isNaN() || v.isInfinite()) 0.0 else v
        return if (safe % 1.0 == 0.0) {
            String.format(Locale.US, "%,.0f", safe)
        } else {
            String.format(Locale.US, "%,.2f", safe)
        }
    }

    private fun startOfDay(nowMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun startOfDaysAgo(nowMs: Long, daysBack: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.add(Calendar.DAY_OF_YEAR, -daysBack)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun startOfMonth(nowMs: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = nowMs
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
