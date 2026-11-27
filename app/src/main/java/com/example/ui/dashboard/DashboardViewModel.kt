package com.example.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.repository.ShopRepository
import com.example.domain.models.BestSellerSummary
import com.example.domain.models.ChartPoint
import com.example.domain.models.DashboardMetrics
import com.example.domain.models.DashboardPeriod
import com.example.domain.models.InventoryAlertHelper
import com.example.utils.DateTimeUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.util.Calendar

data class DateRangeFilter(
    val period: DashboardPeriod = DashboardPeriod.TODAY,
    val customStartMillis: Long = DateTimeUtils.daysAgoStart(6),
    val customEndMillis: Long = DateTimeUtils.endOfToday()
)

class DashboardViewModel(repository: ShopRepository) : ViewModel() {

    private val _filter = MutableStateFlow(DateRangeFilter())
    val filter: StateFlow<DateRangeFilter> = _filter.asStateFlow()

    val metrics: StateFlow<DashboardMetrics> = combine(
        _filter,
        repository.salesFlow,
        repository.saleItemsFlow,
        repository.expensesFlow,
        combine(
            repository.productsFlow,
            repository.customersFlow,
            repository.prefs.settingsFlow
        ) { p, c, s -> Triple(p, c, s) }
    ) { rangeFilter, sales, saleItems, expenses, productsCustomersSettings ->
        val (products, customers, settingsState) = productsCustomersSettings
        val (startMs, endMs) = resolveRange(rangeFilter)

        val filteredSales = sales.filter { it.saleDate in startMs..endMs }
        val filteredSaleIds = filteredSales.map { it.id }.toSet()
        val filteredItems = saleItems.filter { it.saleId in filteredSaleIds }
        val filteredExpenses = expenses.filter { it.expenseDate in startMs..endMs }

        val salesTotal = filteredSales.sumOf { it.grandTotal }
        val expensesTotal = filteredExpenses.sumOf { it.amount }
        val dueTotal = filteredSales.sumOf { it.dueAmount }
        val grossProfit = filteredSales.sumOf { it.grossProfit }
        val netProfit = grossProfit - expensesTotal

        val activeProducts = products.filter { it.status == "ACTIVE" }
        val totalStockQty = activeProducts.sumOf { it.currentStock.coerceAtLeast(0) }
        val stockPurchaseVal = activeProducts.sumOf { it.currentStock.coerceAtLeast(0) * it.purchasePrice }
        val stockSaleVal = activeProducts.sumOf { it.currentStock.coerceAtLeast(0) * it.sellingPrice }
        val alertSummary = InventoryAlertHelper.evaluate(activeProducts, settingsState)
        val lowStock = alertSummary.items.map { it.product }

        val bestSelling = filteredItems
            .groupBy { it.productId }
            .map { (productId, items) ->
                val activeQty = items.sumOf { (it.quantity - it.returnedQuantity).coerceAtLeast(0) }
                BestSellerSummary(
                    productId = productId,
                    productName = items.firstOrNull()?.productName ?: "",
                    quantitySold = activeQty,
                    totalRevenue = items.sumOf { it.lineTotal },
                    totalProfit = items.sumOf { it.lineProfit }
                )
            }
            .filter { it.quantitySold > 0 }
            .sortedByDescending { it.quantitySold }
            .take(5)

        val chartPoints = buildDailyChartPoints(startMs, endMs, filteredSales, filteredExpenses)

        DashboardMetrics(
            salesTotal = salesTotal,
            expensesTotal = expensesTotal,
            dueTotal = dueTotal,
            grossProfitTotal = grossProfit,
            netProfitTotal = netProfit,
            totalStockQuantity = totalStockQty,
            totalStockPurchaseValue = stockPurchaseVal,
            totalStockSaleValue = stockSaleVal,
            totalCustomers = customers.count { it.isActive },
            totalProducts = activeProducts.size,
            chartPoints = chartPoints,
            bestSelling = bestSelling,
            lowStockProducts = lowStock,
            inventoryAlertSummary = alertSummary
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardMetrics())

    fun selectPeriod(period: DashboardPeriod) {
        _filter.value = _filter.value.copy(period = period)
    }

    fun selectCustomRange(startMillis: Long, endMillis: Long) {
        _filter.value = DateRangeFilter(
            period = DashboardPeriod.CUSTOM,
            customStartMillis = minOf(startMillis, endMillis),
            customEndMillis = maxOf(startMillis, endMillis)
        )
    }

    private fun resolveRange(filter: DateRangeFilter): Pair<Long, Long> {
        val endToday = DateTimeUtils.endOfToday()
        return when (filter.period) {
            DashboardPeriod.TODAY -> DateTimeUtils.startOfToday() to endToday
            DashboardPeriod.LAST_7_DAYS -> DateTimeUtils.daysAgoStart(6) to endToday
            DashboardPeriod.LAST_30_DAYS -> DateTimeUtils.daysAgoStart(29) to endToday
            DashboardPeriod.THIS_MONTH -> DateTimeUtils.startOfMonth() to endToday
            DashboardPeriod.CUSTOM -> filter.customStartMillis to filter.customEndMillis
        }
    }

    private fun buildDailyChartPoints(
        startMs: Long,
        endMs: Long,
        sales: List<com.example.data.entities.SaleEntity>,
        expenses: List<com.example.data.entities.ExpenseEntity>
    ): List<ChartPoint> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = startMs
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        val points = mutableListOf<ChartPoint>()
        var safety = 0
        while (cal.timeInMillis <= endMs && safety < 31) {
            val dayStart = cal.timeInMillis
            val dayEnd = dayStart + 24 * 60 * 60 * 1000L - 1
            val daySales = sales.filter { it.saleDate in dayStart..dayEnd }
            val dayExpenses = expenses.filter { it.expenseDate in dayStart..dayEnd }
            val s = daySales.sumOf { it.grandTotal }
            val e = dayExpenses.sumOf { it.amount }
            val gp = daySales.sumOf { it.grossProfit }
            points.add(
                ChartPoint(
                    label = DateTimeUtils.formatShortDate(dayStart),
                    sales = s,
                    expenses = e,
                    profit = gp - e
                )
            )
            cal.add(Calendar.DAY_OF_YEAR, 1)
            safety++
        }
        return points
    }

    class Factory(private val repository: ShopRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DashboardViewModel(repository) as T
        }
    }
}
