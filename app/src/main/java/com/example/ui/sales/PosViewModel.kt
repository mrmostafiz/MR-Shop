package com.example.ui.sales

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PosUiState(
    val cart: List<PosCartItem> = emptyList(),
    val isWholesaleMode: Boolean = false,
    val discountText: String = "",
    val paidAmountText: String = "",
    val paymentMode: String = "FULL", // FULL, PARTIAL, DUE
    val paymentMethod: PaymentMethodType = PaymentMethodType.CASH,
    val customPaymentMethod: String = "",
    val selectedCustomer: CustomerEntity? = null,
    val isManualCustomer: Boolean = false,
    val manualCustomerName: String = "",
    val manualCustomerPhone: String = "",
    val notes: String = "",
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val completedSale: SaleEntity? = null,
    val completedSaleItems: List<SaleItemEntity> = emptyList()
) {
    val subtotal: Double get() = cart.sumOf { it.lineTotal }
    val discountAmount: Double get() = (discountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, subtotal)
    val grandTotal: Double get() = (subtotal - discountAmount).coerceAtLeast(0.0)
    val effectivePaid: Double
        get() = when (paymentMode) {
            "FULL" -> grandTotal
            "DUE" -> 0.0
            else -> (paidAmountText.toDoubleOrNull() ?: 0.0).coerceIn(0.0, grandTotal)
        }
    val dueAmount: Double get() = (grandTotal - effectivePaid).coerceAtLeast(0.0)
    val totalPurchaseCost: Double get() = cart.sumOf { it.lineCost }
    val estimatedGrossProfit: Double get() = grandTotal - totalPurchaseCost
}

sealed class CartAddResult {
    data class Added(val productName: String, val newQuantity: Int) : CartAddResult()
    data class StockLimitReached(val productName: String, val availableStock: Int) : CartAddResult()
    data class OutOfStock(val productName: String) : CartAddResult()
}

data class SetQuantityResult(
    val appliedQuantity: Int,
    val clampedByStock: Boolean,
    val availableStock: Int
)

class PosViewModel(private val repository: ShopRepository) : ViewModel() {

    private val _uiState = MutableStateFlow(PosUiState())
    val uiState: StateFlow<PosUiState> = _uiState.asStateFlow()

    fun addProductToCart(product: ProductEntity, allowNegativeStock: Boolean = true): CartAddResult {
        if (!allowNegativeStock && product.currentStock <= 0) {
            return CartAddResult.OutOfStock(product.name)
        }
        var outcome: CartAddResult = CartAddResult.Added(product.name, 1)
        _uiState.update { state ->
            val price = if (state.isWholesaleMode && product.wholesalePrice > 0) {
                product.wholesalePrice
            } else {
                product.sellingPrice
            }
            val existingIndex = state.cart.indexOfFirst { it.product.id == product.id }
            val updatedCart = if (existingIndex >= 0) {
                val current = state.cart[existingIndex]
                if (!allowNegativeStock && current.quantity >= product.currentStock) {
                    outcome = CartAddResult.StockLimitReached(product.name, product.currentStock)
                    return@update state
                }
                val nextQty = current.quantity + 1
                outcome = CartAddResult.Added(product.name, nextQty)
                state.cart.toMutableList().apply {
                    this[existingIndex] = current.copy(quantity = nextQty, product = product, unitPrice = price)
                }
            } else {
                outcome = CartAddResult.Added(product.name, 1)
                state.cart + PosCartItem(product = product, quantity = 1, unitPrice = price)
            }
            state.copy(cart = updatedCart, errorMessage = null)
        }
        return outcome
    }

    fun updateQuantity(productId: Long, delta: Int, allowNegativeStock: Boolean = true) {
        _uiState.update { state ->
            val updated = state.cart.mapNotNull { item ->
                if (item.product.id != productId) item
                else {
                    val nextQty = item.quantity + delta
                    if (nextQty <= 0) null
                    else if (delta > 0 && !allowNegativeStock && nextQty > item.product.currentStock) {
                        return@update state.copy(errorMessage = "NEGATIVE_STOCK_BLOCKED")
                    } else {
                        item.copy(quantity = nextQty)
                    }
                }
            }
            state.copy(cart = updated, errorMessage = null)
        }
    }

    fun setQuantity(productId: Long, quantity: Int, allowNegativeStock: Boolean = true): SetQuantityResult {
        var applied = quantity.coerceAtLeast(1)
        var clamped = false
        var available = 0
        _uiState.update { state ->
            var blocked = false
            val updated = state.cart.map { item ->
                if (item.product.id != productId) item
                else {
                    available = item.product.currentStock
                    val safeMin = quantity.coerceAtLeast(1)
                    if (!allowNegativeStock && item.product.currentStock <= 0) {
                        blocked = true
                        applied = item.quantity
                        item
                    } else if (!allowNegativeStock && safeMin > item.product.currentStock) {
                        blocked = true
                        applied = item.product.currentStock
                        item.copy(quantity = item.product.currentStock)
                    } else {
                        applied = safeMin
                        item.copy(quantity = safeMin)
                    }
                }
            }
            clamped = blocked
            state.copy(
                cart = updated,
                errorMessage = if (blocked) "NEGATIVE_STOCK_BLOCKED" else null
            )
        }
        return SetQuantityResult(
            appliedQuantity = applied,
            clampedByStock = clamped,
            availableStock = available
        )
    }

    fun removeItem(productId: Long) {
        _uiState.update { it.copy(cart = it.cart.filterNot { item -> item.product.id == productId }) }
    }

    fun toggleWholesaleMode(wholesale: Boolean) {
        _uiState.update { state ->
            val updatedCart = state.cart.map { item ->
                val newPrice = if (wholesale && item.product.wholesalePrice > 0) {
                    item.product.wholesalePrice
                } else {
                    item.product.sellingPrice
                }
                item.copy(unitPrice = newPrice)
            }
            state.copy(isWholesaleMode = wholesale, cart = updatedCart)
        }
    }

    fun updateDiscount(text: String) {
        _uiState.update { it.copy(discountText = text) }
    }

    fun updatePaymentMode(mode: String) {
        _uiState.update { it.copy(paymentMode = mode) }
    }

    fun updatePaidAmount(text: String) {
        _uiState.update { it.copy(paidAmountText = text) }
    }

    fun selectPaymentMethod(method: PaymentMethodType) {
        _uiState.update { it.copy(paymentMethod = method) }
    }

    fun updateCustomPaymentMethod(text: String) {
        _uiState.update { it.copy(customPaymentMethod = text) }
    }

    fun selectCustomer(customer: CustomerEntity?) {
        _uiState.update { it.copy(selectedCustomer = customer, isManualCustomer = customer == null) }
    }

    fun setManualCustomerMode(enabled: Boolean) {
        _uiState.update { it.copy(isManualCustomer = enabled, selectedCustomer = if (enabled) null else it.selectedCustomer) }
    }

    fun updateManualCustomerName(name: String) {
        _uiState.update { it.copy(manualCustomerName = name) }
    }

    fun updateManualCustomerPhone(phone: String) {
        _uiState.update { it.copy(manualCustomerPhone = phone) }
    }

    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun clearCompletedSale() {
        _uiState.update { it.copy(completedSale = null, completedSaleItems = emptyList()) }
    }

    fun checkout(actor: UserEntity, defaultWalkInName: String = "সাধারণ ক্রেতা") {
        val state = _uiState.value
        if (state.cart.isEmpty() || state.isSaving) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val result = repository.createSaleAtomic(
                actor = actor,
                cartItems = state.cart,
                invoiceDiscount = state.discountAmount,
                paidAmount = state.effectivePaid,
                paymentMethod = state.paymentMethod,
                customPaymentMethod = state.customPaymentMethod,
                selectedCustomer = state.selectedCustomer,
                manualCustomerName = if (state.selectedCustomer == null) state.manualCustomerName else "",
                manualCustomerPhone = if (state.selectedCustomer == null) state.manualCustomerPhone else "",
                notes = state.notes,
                defaultWalkInName = defaultWalkInName
            )
            result.onSuccess { sale ->
                val items = repository.getSaleItems(sale.id)
                _uiState.value = PosUiState(
                    isWholesaleMode = state.isWholesaleMode,
                    completedSale = sale,
                    completedSaleItems = items
                )
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = err.message ?: "Failed to save sale"
                    )
                }
            }
        }
    }

    class Factory(private val repository: ShopRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return PosViewModel(repository) as T
        }
    }
}
