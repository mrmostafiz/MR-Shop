package com.example.domain.models

import com.example.data.entities.ProductEntity
import com.example.utils.ShopSettingsState

data class LowStockProductAlert(
    val product: ProductEntity,
    val effectiveThreshold: Int,
    val deficit: Int,
    val isOutOfStock: Boolean
)

data class InventoryAlertSummary(
    val items: List<LowStockProductAlert> = emptyList(),
    val outOfStockCount: Int = 0,
    val lowStockOnlyCount: Int = 0,
    val signature: String = "",
    val isBannerVisible: Boolean = false
)

object InventoryAlertHelper {

    fun effectiveThreshold(product: ProductEntity, settings: ShopSettingsState): Int {
        val shopDefault = settings.defaultMinStockThreshold.coerceAtLeast(1)
        if (settings.useGlobalMinStockThreshold) return shopDefault
        return if (product.minStockAlert > 0) product.minStockAlert else shopDefault
    }

    fun isBelowThreshold(product: ProductEntity, settings: ShopSettingsState): Boolean {
        if (product.status != "ACTIVE") return false
        val threshold = effectiveThreshold(product, settings)
        return product.currentStock <= threshold
    }

    fun evaluate(
        products: List<ProductEntity>,
        settings: ShopSettingsState
    ): InventoryAlertSummary {
        val breaching = products
            .asSequence()
            .filter { it.status == "ACTIVE" }
            .mapNotNull { product ->
                val threshold = effectiveThreshold(product, settings)
                if (product.currentStock <= threshold) {
                    LowStockProductAlert(
                        product = product,
                        effectiveThreshold = threshold,
                        deficit = (threshold - product.currentStock).coerceAtLeast(0),
                        isOutOfStock = product.currentStock <= 0
                    )
                } else {
                    null
                }
            }
            .sortedWith(
                compareBy<LowStockProductAlert> { !it.isOutOfStock }
                    .thenBy { it.product.currentStock }
                    .thenByDescending { it.deficit }
                    .thenBy { it.product.name.lowercase() }
            )
            .toList()

        val outOfStockCount = breaching.count { it.isOutOfStock }
        val lowStockOnlyCount = breaching.size - outOfStockCount
        val signature = breaching
            .sortedBy { it.product.uuid }
            .joinToString("|") { "${it.product.uuid}:${it.product.currentStock}:${it.effectiveThreshold}" }

        val bannerVisible = settings.notifyLowStock &&
            breaching.isNotEmpty() &&
            settings.dismissedLowStockSignature != signature

        return InventoryAlertSummary(
            items = breaching,
            outOfStockCount = outOfStockCount,
            lowStockOnlyCount = lowStockOnlyCount,
            signature = signature,
            isBannerVisible = bannerVisible
        )
    }

    fun alertKeyFor(product: ProductEntity, effectiveThreshold: Int): String =
        "low_stock_${product.uuid}_${product.currentStock}_t$effectiveThreshold"
}
