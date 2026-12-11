package com.example.ui.stock

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.LaunchedEffect
import com.example.data.entities.ProductEntity
import com.example.data.entities.StockMovementEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.InventoryAlertHelper
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.StockMovementType
import com.example.domain.models.SyncSummary
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.utils.ShopSettingsState
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.ui.theme.StockCyan
import com.example.ui.theme.StockCyanSoft
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StockScreen(
    user: UserEntity,
    settings: ShopSettingsState = ShopSettingsState(),
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    movements: List<StockMovementEntity>,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canManageStock: Boolean,
    canViewProfit: Boolean,
    initialLowStockOnly: Boolean = false,
    onConsumedInitialLowStock: () -> Unit = {},
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var showLowStockOnly by remember { mutableStateOf(initialLowStockOnly) }
    var showMovementDialog by remember { mutableStateOf(false) }
    var preselectedProduct by remember { mutableStateOf<ProductEntity?>(null) }

    LaunchedEffect(initialLowStockOnly) {
        if (initialLowStockOnly) {
            showLowStockOnly = true
            onConsumedInitialLowStock()
        }
    }

    val activeProducts = remember(products) { products.filter { it.status == "ACTIVE" } }
    val totalQty = remember(activeProducts) { activeProducts.sumOf { it.currentStock.coerceAtLeast(0) } }
    val purchaseValue = remember(activeProducts) { activeProducts.sumOf { it.currentStock.coerceAtLeast(0) * it.purchasePrice } }
    val sellingValue = remember(activeProducts) { activeProducts.sumOf { it.currentStock.coerceAtLeast(0) * it.sellingPrice } }
    val lowStockAlerts = remember(activeProducts, settings) {
        InventoryAlertHelper.evaluate(activeProducts, settings).items
    }
    val lowStockList = remember(lowStockAlerts) { lowStockAlerts.map { it.product } }

    Scaffold(
        floatingActionButton = {
            if (canManageStock && activeProducts.isNotEmpty()) {
                FloatingActionButton(
                    onClick = {
                        preselectedProduct = null
                        showMovementDialog = true
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.stockAdjustment)
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = innerPadding.calculateBottomPadding())
                .background(MaterialTheme.colorScheme.background)
        ) {
            MrShopYellowHeader(
                title = strings.stockTitle,
                subtitle = "${activeProducts.size} ${strings.totalItems}",
                isOnline = isOnline,
                syncSummary = syncSummary,
                onBack = onBack,
                onToggleLanguage = onToggleLanguage,
                onSyncClick = onSyncNow
            )

            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        KpiMetricCard(
                            title = strings.totalStockQty,
                            value = CurrencyFormatter.formatNumber(totalQty),
                            icon = Icons.Default.Inventory2,
                            accentColor = StockCyan,
                            accentBg = StockCyanSoft,
                            modifier = Modifier.weight(1f)
                        )
                        KpiMetricCard(
                            title = strings.lowStockProducts,
                            value = "${lowStockList.size}",
                            icon = Icons.Default.WarningAmber,
                            accentColor = DueAmber,
                            accentBg = DueAmberSoft,
                            modifier = Modifier.weight(1f),
                            onClick = { showLowStockOnly = !showLowStockOnly }
                        )
                    }
                }
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        if (canViewProfit) {
                            KpiMetricCard(
                                title = strings.stockPurchaseValue,
                                value = CurrencyFormatter.formatBdt(purchaseValue),
                                icon = Icons.Default.Inventory2,
                                accentColor = PrimaryBlue,
                                accentBg = PrimaryBlueContainer,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        KpiMetricCard(
                            title = strings.stockSaleValue,
                            value = CurrencyFormatter.formatBdt(sellingValue),
                            icon = Icons.Default.Inventory2,
                            accentColor = ProfitEmerald,
                            accentBg = ProfitEmeraldSoft,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showLowStockOnly,
                            onClick = { showLowStockOnly = false },
                            label = { Text(strings.stockHistory) }
                        )
                        FilterChip(
                            selected = showLowStockOnly,
                            onClick = { showLowStockOnly = true },
                            label = { Text("${strings.lowStockProducts} (${lowStockList.size})") }
                        )
                    }
                }

                if (showLowStockOnly) {
                    items(lowStockAlerts, key = { it.product.id }) { itemAlert ->
                        val p = itemAlert.product
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier.then(
                                if (canManageStock) {
                                    Modifier.clickable {
                                        preselectedProduct = p
                                        showMovementDialog = true
                                    }
                                } else {
                                    Modifier
                                }
                            )
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("${strings.minStockAlert}: ${itemAlert.effectiveThreshold}", style = MaterialTheme.typography.bodySmall)
                                }
                                StatusPill(
                                    text = "${p.currentStock}",
                                    color = if (itemAlert.isOutOfStock) ExpenseCoral else DueAmber,
                                    background = if (itemAlert.isOutOfStock) ExpenseCoralSoft else DueAmberSoft
                                )
                            }
                        }
                    }
                } else {
                    items(movements, key = { it.id }) { mv ->
                        val type = StockMovementType.entries.firstOrNull { it.name == mv.movementType }
                            ?: StockMovementType.ADJUSTMENT
                        val isPositive = mv.quantityDelta >= 0
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mv.productName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(type.label(language), style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                                    Text(
                                        "${mv.stockBefore} -> ${mv.stockAfter} • ${DateTimeUtils.formatDateTime(mv.createdAt, language)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (mv.notes.isNotBlank()) {
                                        Text(mv.notes, style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                StatusPill(
                                    text = if (isPositive) "+${mv.quantityDelta}" else "${mv.quantityDelta}",
                                    color = if (isPositive) ProfitEmerald else ExpenseCoral,
                                    background = if (isPositive) ProfitEmeraldSoft else ExpenseCoralSoft
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showMovementDialog && activeProducts.isNotEmpty()) {
        val initialProduct = preselectedProduct ?: activeProducts.first()
        var selectedProduct by remember(initialProduct.id) { mutableStateOf(initialProduct) }
        var productExpanded by remember { mutableStateOf(false) }
        var selectedType by remember { mutableStateOf(StockMovementType.PURCHASE) }
        var isPositiveAdj by remember { mutableStateOf(true) }
        var qtyText by remember { mutableStateOf("1") }
        var costText by remember(initialProduct.id) { mutableStateOf(initialProduct.purchasePrice.toString()) }
        var notes by remember { mutableStateOf("") }
        var selectedSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
        var supplierExpanded by remember { mutableStateOf(false) }
        var paidSupplierText by remember { mutableStateOf("") }
        var errorMsg by remember { mutableStateOf<String?>(null) }

        val allowedTypes = listOf(
            StockMovementType.PURCHASE,
            StockMovementType.STOCK_IN,
            StockMovementType.STOCK_OUT,
            StockMovementType.ADJUSTMENT,
            StockMovementType.RETURN,
            StockMovementType.DAMAGED,
            StockMovementType.OPENING
        )

        AlertDialog(
            onDismissRequest = {
                preselectedProduct = null
                showMovementDialog = false
            },
            title = { Text(strings.stockTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ExposedDropdownMenuBox(
                        expanded = productExpanded,
                        onExpandedChange = { productExpanded = !productExpanded }
                    ) {
                        OutlinedTextField(
                            value = "${selectedProduct.name} (${selectedProduct.currentStock})",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(strings.productName) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = productExpanded) },
                            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = productExpanded,
                            onDismissRequest = { productExpanded = false }
                        ) {
                            activeProducts.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text("${p.name} (${p.currentStock})") },
                                    onClick = {
                                        selectedProduct = p
                                        costText = p.purchasePrice.toString()
                                        productExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        allowedTypes.forEach { t ->
                            FilterChip(
                                selected = selectedType == t,
                                onClick = { selectedType = t },
                                label = { Text(t.label(language)) }
                            )
                        }
                    }

                    if (selectedType == StockMovementType.ADJUSTMENT) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (isPositiveAdj) "+ Add Stock" else "- Deduct Stock")
                            Switch(checked = isPositiveAdj, onCheckedChange = { isPositiveAdj = it })
                        }
                    }

                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it; errorMsg = null },
                        label = { Text(strings.quantity) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (selectedType == StockMovementType.PURCHASE || selectedType == StockMovementType.OPENING) {
                        OutlinedTextField(
                            value = costText,
                            onValueChange = { costText = it },
                            label = { Text(strings.unitCost) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    if (selectedType == StockMovementType.PURCHASE && suppliers.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = supplierExpanded,
                            onExpandedChange = { supplierExpanded = !supplierExpanded }
                        ) {
                            OutlinedTextField(
                                value = selectedSupplier?.name ?: strings.supplier,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supplierExpanded) },
                                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = supplierExpanded,
                                onDismissRequest = { supplierExpanded = false }
                            ) {
                                suppliers.forEach { s ->
                                    DropdownMenuItem(
                                        text = { Text(s.name) },
                                        onClick = {
                                            selectedSupplier = s
                                            supplierExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        if (selectedSupplier != null) {
                            OutlinedTextField(
                                value = paidSupplierText,
                                onValueChange = { paidSupplierText = it },
                                label = { Text(strings.paidAmount) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(strings.notes) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    errorMsg?.let { msg ->
                        Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = qtyText.toIntOrNull() ?: 0
                        val cost = costText.toDoubleOrNull() ?: selectedProduct.purchasePrice
                        val paidSup = paidSupplierText.toDoubleOrNull() ?: 0.0
                        scope.launch {
                            val res = repository.recordStockMovementAtomic(
                                actor = user,
                                productId = selectedProduct.id,
                                movementType = selectedType,
                                quantity = qty,
                                unitCost = cost,
                                isPositiveAdjustment = if (selectedType == StockMovementType.ADJUSTMENT) isPositiveAdj else selectedType.isAddition,
                                supplierId = selectedSupplier?.id,
                                paidToSupplier = paidSup,
                                paymentMethod = PaymentMethodType.CASH,
                                notes = notes
                            )
                            res.onSuccess {
                                showMovementDialog = false
                                preselectedProduct = null
                            }
                                .onFailure { err ->
                                    errorMsg = if (err.message == "NEGATIVE_STOCK_BLOCKED") strings.negativeStockBlocked else err.message
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showMovementDialog = false
                    preselectedProduct = null
                }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}
