package com.example.domain.models

import com.example.data.entities.ProductEntity
import com.example.utils.AppLanguage

enum class DashboardPeriod {
    TODAY,
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_MONTH,
    CUSTOM
}

enum class PaymentMethodType(val labelEn: String, val labelBn: String) {
    CASH("Cash", "ক্যাশ"),
    BKASH("bKash", "বিকাশ"),
    NAGAD("Nagad", "নগদ"),
    ROCKET("Rocket", "রকেট"),
    BANK_TRANSFER("Bank Transfer", "ব্যাংক"),
    CARD("Card", "কার্ড"),
    OTHER("Other", "অন্যান্য");

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.BANGLA) labelBn else labelEn

    companion object {
        fun fromName(name: String): PaymentMethodType {
            val normalized = name.trim().uppercase()
            return when (normalized) {
                "BANK", "BANK_TRANSFER" -> BANK_TRANSFER
                "CUSTOM", "OTHER" -> OTHER
                else -> entries.firstOrNull { it.name == normalized } ?: CASH
            }
        }
    }
}

enum class DefaultExpenseCategory(val labelEn: String, val labelBn: String) {
    SALARY("Salary", "কর্মচারী বেতন"),
    SHOP_RENT("Shop Rent", "দোকান ভাড়া"),
    ELECTRICITY_BILL("Electricity Bill", "বিদ্যুৎ বিল"),
    INTERNET_BILL("Internet Bill", "ইন্টারনেট বিল"),
    TRANSPORT("Transport", "পরিবহন / যাতায়াত"),
    SHOPPING("Shopping", "কেনাকাটা"),
    FOOD("Food", "খাবার ও আপ্যায়ন"),
    REPAIR("Repair", "মেরামত"),
    OTHER("Other", "অন্যান্য");

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.BANGLA) labelBn else labelEn
}

enum class StockMovementType(val labelEn: String, val labelBn: String, val isAddition: Boolean) {
    OPENING("Opening Stock", "প্রারম্ভিক স্টক", true),
    STOCK_IN("Stock In", "স্টক ইন", true),
    STOCK_OUT("Stock Out", "স্টক আউট", false),
    ADJUSTMENT("Stock Adjustment", "স্টক সমন্বয়", true),
    PURCHASE("Purchase Entry", "ক্রয় এন্ট্রি", true),
    SALE("Sale Deduction", "বিক্রয় কর্তন", false),
    RETURN("Product Return", "পণ্য ফেরত", true),
    DAMAGED("Damaged Product", "নষ্ট পণ্য", false);

    fun label(language: AppLanguage): String =
        if (language == AppLanguage.BANGLA) labelBn else labelEn
}

enum class SyncStatus {
    PENDING,
    SYNCING,
    SYNCED,
    FAILED
}

data class PosCartItem(
    val product: ProductEntity,
    val quantity: Int = 1,
    val unitPrice: Double = product.sellingPrice,
    val itemDiscount: Double = 0.0
) {
    val lineTotal: Double
        get() = ((unitPrice * quantity) - itemDiscount).coerceAtLeast(0.0)

    val lineCost: Double
        get() = product.purchasePrice * quantity

    val lineProfit: Double
        get() = lineTotal - lineCost
}

data class ChartPoint(
    val label: String,
    val sales: Double,
    val expenses: Double,
    val profit: Double
)

data class BestSellerSummary(
    val productId: Long,
    val productName: String,
    val quantitySold: Int,
    val totalRevenue: Double,
    val totalProfit: Double
)

data class DashboardMetrics(
    val salesTotal: Double = 0.0,
    val expensesTotal: Double = 0.0,
    val dueTotal: Double = 0.0,
    val grossProfitTotal: Double = 0.0,
    val netProfitTotal: Double = 0.0,
    val totalStockQuantity: Int = 0,
    val totalStockPurchaseValue: Double = 0.0,
    val totalStockSaleValue: Double = 0.0,
    val totalCustomers: Int = 0,
    val totalProducts: Int = 0,
    val chartPoints: List<ChartPoint> = emptyList(),
    val bestSelling: List<BestSellerSummary> = emptyList(),
    val lowStockProducts: List<ProductEntity> = emptyList(),
    val inventoryAlertSummary: InventoryAlertSummary = InventoryAlertSummary()
)

data class SyncSummary(
    val pendingCount: Int = 0,
    val syncingCount: Int = 0,
    val syncedCount: Int = 0,
    val failedCount: Int = 0
)
