package com.example.ui.sales

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.InventoryAlertHelper
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.SyncSummary
import com.example.scanner.BarcodeScannerDialog
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.AppLanguage
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.ImageCompressionHelper
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.PdfAndExportHelper
import com.example.utils.ShopSettingsState
import com.example.utils.stringsFor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesPosScreen(
    user: UserEntity,
    settings: ShopSettingsState,
    products: List<ProductEntity>,
    customers: List<CustomerEntity>,
    sales: List<SaleEntity>,
    posViewModel: PosViewModel,
    posUiState: PosUiState,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    unreadNotices: Int = 0,
    canCreateSales: Boolean,
    canViewProfit: Boolean,
    onToggleLanguage: () -> Unit,
    onSetInvoiceLanguage: (AppLanguage) -> Unit = {},
    onSyncNow: () -> Unit,
    onNoticesClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) } // 0 = POS, 1 = Sales History
    var productSearch by remember { mutableStateOf("") }
    var invoiceSearch by remember { mutableStateOf("") }
    var showScanner by remember { mutableStateOf(false) }
    var scannerContinuousMode by remember { mutableStateOf(false) }
    var scannerFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var cartBannerFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var lastAddedProductId by remember { mutableStateOf<Long?>(null) }
    var lastAddedToken by remember { mutableIntStateOf(0) }
    var customerExpanded by remember { mutableStateOf(false) }
    val posListState = rememberLazyListState()

    LaunchedEffect(lastAddedToken) {
        if (lastAddedToken > 0) {
            delay(1800L)
            lastAddedProductId = null
        }
    }

    LaunchedEffect(cartBannerFeedback) {
        if (cartBannerFeedback != null) {
            delay(2800L)
            cartBannerFeedback = null
        }
    }

    fun handleCartAddFeedback(product: ProductEntity, fromScanner: Boolean) {
        val result = posViewModel.addProductToCart(product, allowNegativeStock = settings.allowNegativeStock)
        val feedback = when (result) {
            is CartAddResult.Added -> true to "${strings.addedToCartPrefix}: ${result.productName} (×${result.newQuantity})"
            is CartAddResult.OutOfStock -> false to "${strings.outOfStockMsg}: ${result.productName}"
            is CartAddResult.StockLimitReached -> false to "${strings.stockLimitReachedMsg}: ${result.productName} (${result.availableStock})"
        }
        if (result is CartAddResult.Added) {
            lastAddedProductId = product.id
            lastAddedToken += 1
        }
        cartBannerFeedback = feedback
        if (fromScanner) {
            scannerFeedback = feedback
            if (!scannerContinuousMode) {
                scope.launch {
                    posListState.animateScrollToItem(2)
                }
            }
        }
        if (!fromScanner || !scannerContinuousMode) {
            Toast.makeText(context, feedback.second, Toast.LENGTH_SHORT).show()
        }
    }

    var previewSale by remember { mutableStateOf<SaleEntity?>(null) }
    var previewItems by remember { mutableStateOf<List<SaleItemEntity>>(emptyList()) }
    var returnTarget by remember { mutableStateOf<Pair<SaleEntity, SaleItemEntity>?>(null) }

    val activeProducts = remember(products, productSearch) {
        val q = productSearch.trim().lowercase()
        products.filter { p ->
            p.status == "ACTIVE" && (
                q.isEmpty() ||
                    p.name.lowercase().contains(q) ||
                    p.sku.lowercase().contains(q) ||
                    p.barcode.lowercase().contains(q)
                )
        }
    }

    val quickPickerProducts = remember(activeProducts) {
        activeProducts.take(30)
    }

    val savedCustomers = remember(customers) {
        customers.filter { !it.isDefault }
    }

    val filteredSales = remember(sales, invoiceSearch) {
        val q = invoiceSearch.trim().lowercase()
        if (q.isEmpty()) sales
        else sales.filter {
            it.invoiceNumber.lowercase().contains(q) || it.customerName.lowercase().contains(q)
        }
    }
    var salesVisibleLimit by remember(invoiceSearch) { mutableIntStateOf(60) }
    val pagedSales = remember(filteredSales, salesVisibleLimit) {
        if (filteredSales.size <= salesVisibleLimit) filteredSales else filteredSales.take(salesVisibleLimit)
    }

    // Automatically open generated invoice after atomic checkout
    posUiState.completedSale?.let { completed ->
        InvoicePreviewDialog(
            sale = completed,
            items = posUiState.completedSaleItems,
            settings = settings,
            canProcessReturn = canCreateSales,
            onSetInvoiceLanguage = onSetInvoiceLanguage,
            onReturnItem = { item -> returnTarget = completed to item },
            onDismiss = { posViewModel.clearCompletedSale() }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = strings.posTitle,
            subtitle = "${strings.salesHistory}: ${sales.size}",
            isOnline = isOnline,
            syncSummary = syncSummary,
            unreadNotices = unreadNotices,
            onToggleLanguage = onToggleLanguage,
            onSyncClick = onSyncNow,
            onNoticesClick = onNoticesClick
        )

        OfflineStatusBanner(
            isOnline = isOnline,
            pendingCount = syncSummary.pendingCount,
            failedCount = syncSummary.failedCount,
            onRetrySync = onSyncNow
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 2)
            ) {
                Text(strings.newSale)
            }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 2)
            ) {
                Text(strings.salesHistory)
            }
        }

        if (selectedTab == 0) {
            if (!canCreateSales) {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    Text(strings.permissionDenied, color = ExpenseCoral)
                }
            } else {
                LazyColumn(
                    state = posListState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Search + Scan + Wholesale Mode
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = productSearch,
                                onValueChange = { productSearch = it },
                                placeholder = { Text(strings.searchProductsHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(
                                    onSearch = {
                                        val q = productSearch.trim()
                                        if (q.isNotEmpty()) {
                                            scope.launch {
                                                val found = repository.findProductForPosScan(q)
                                                if (found != null) {
                                                    handleCartAddFeedback(found, fromScanner = false)
                                                    productSearch = ""
                                                }
                                            }
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .onPreviewKeyEvent { event ->
                                        if (event.key == Key.Enter || event.key == Key.NumPadEnter) {
                                            if (event.type == KeyEventType.KeyUp) {
                                                val q = productSearch.trim()
                                                if (q.isNotEmpty()) {
                                                    scope.launch {
                                                        val found = repository.findProductForPosScan(q)
                                                        if (found != null) {
                                                            handleCartAddFeedback(found, fromScanner = true)
                                                            productSearch = ""
                                                        }
                                                    }
                                                }
                                            }
                                            true
                                        } else {
                                            false
                                        }
                                    }
                                    .testTag("pos_search_input")
                            )
                            Surface(
                                color = PrimaryBlue,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .size(54.dp)
                                    .clickable {
                                        scannerFeedback = null
                                        showScanner = true
                                    }
                                    .testTag("pos_scan_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanBarcode, tint = Color.White)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (posUiState.isWholesaleMode) strings.wholesalePriceMode else strings.retailPriceMode,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Switch(
                                checked = posUiState.isWholesaleMode,
                                onCheckedChange = { posViewModel.toggleWholesaleMode(it) }
                            )
                        }
                    }

                    // Compact Quick Product Picker Row (virtualized for smooth scrolling)
                    item {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(
                                items = quickPickerProducts,
                                key = { it.id },
                                contentType = { "quick_product" }
                            ) { p ->
                                val price = if (posUiState.isWholesaleMode && p.wholesalePrice > 0) p.wholesalePrice else p.sellingPrice
                                val lowStock = InventoryAlertHelper.isBelowThreshold(p, settings)
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp),
                                    modifier = Modifier
                                        .width(126.dp)
                                        .clickable { handleCartAddFeedback(p, fromScanner = false) }
                                        .testTag("pos_product_card_${p.id}")
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(3.dp),
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                p.name,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Surface(
                                                color = if (lowStock) DueAmberSoft else ProfitEmeraldSoft,
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    "${p.currentStock}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (lowStock) ExpenseCoral else ProfitEmerald,
                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                )
                                            }
                                        }
                                        Text(
                                            CurrencyFormatter.formatBdt(price),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = PrimaryBlue,
                                            fontWeight = FontWeight.ExtraBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Cart Items with Manual Quantity Entry
                    item {
                        val focusManager = LocalFocusManager.current
                        val totalUnits = posUiState.cart.sumOf { it.quantity }
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        "${strings.cartTitle} (${posUiState.cart.size}${if (totalUnits > 0) " • ×$totalUnits" else ""})",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Surface(
                                        color = PrimaryBlue.copy(alpha = 0.12f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable {
                                                focusManager.clearFocus()
                                                scannerFeedback = null
                                                showScanner = true
                                            }
                                            .testTag("cart_quick_scan_button")
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        ) {
                                            Icon(
                                                Icons.Default.QrCodeScanner,
                                                contentDescription = strings.scanBarcode,
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                strings.scanBarcode,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = PrimaryBlue
                                            )
                                        }
                                    }
                                }

                                cartBannerFeedback?.let { (isOk, bannerText) ->
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Surface(
                                        color = if (isOk) ProfitEmeraldSoft else ExpenseCoral.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pos_cart_scan_banner")
                                    ) {
                                        Text(
                                            text = bannerText,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (isOk) ProfitEmerald else ExpenseCoral,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))
                                if (posUiState.cart.isEmpty()) {
                                    Text(strings.emptyCartTip, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    posUiState.cart.forEachIndexed { idx, item ->
                                        key(item.product.id) {
                                            var qtyText by remember { mutableStateOf(item.quantity.toString()) }
                                            var isQtyFocused by remember { mutableStateOf(false) }

                                            LaunchedEffect(item.quantity) {
                                                if (!isQtyFocused || qtyText.toIntOrNull() != item.quantity) {
                                                    qtyText = item.quantity.toString()
                                                }
                                            }

                                            val isHighlighted = lastAddedProductId == item.product.id
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(
                                                        if (isHighlighted) ProfitEmeraldSoft.copy(alpha = 0.7f)
                                                        else Color.Transparent
                                                    )
                                                    .border(
                                                        width = if (isHighlighted) 1.dp else 0.dp,
                                                        color = if (isHighlighted) ProfitEmerald else Color.Transparent,
                                                        shape = RoundedCornerShape(10.dp)
                                                    )
                                                    .padding(horizontal = if (isHighlighted) 6.dp else 0.dp, vertical = 6.dp)
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(item.product.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    Text(
                                                        "${CurrencyFormatter.formatBdt(item.unitPrice)} x ${item.quantity} = ${CurrencyFormatter.formatBdt(item.lineTotal)}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = PrimaryBlue
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        focusManager.clearFocus()
                                                        posViewModel.updateQuantity(item.product.id, -1, settings.allowNegativeStock)
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("cart_qty_dec_${item.product.id}")
                                                ) {
                                                    Icon(Icons.Default.RemoveCircleOutline, contentDescription = "Decrease quantity", modifier = Modifier.size(21.dp))
                                                }
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .widthIn(min = 54.dp, max = 66.dp)
                                                        .height(38.dp)
                                                        .border(
                                                            width = if (isQtyFocused) 1.5.dp else 1.dp,
                                                            color = if (isQtyFocused) PrimaryBlue else MaterialTheme.colorScheme.outlineVariant,
                                                            shape = RoundedCornerShape(8.dp)
                                                        )
                                                        .background(
                                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                                            RoundedCornerShape(8.dp)
                                                        )
                                                        .padding(horizontal = 6.dp)
                                                ) {
                                                    BasicTextField(
                                                        value = qtyText,
                                                        onValueChange = { raw ->
                                                            val digits = raw.filter { it.isDigit() }.take(5)
                                                            if (digits.isEmpty()) {
                                                                qtyText = ""
                                                                return@BasicTextField
                                                            }
                                                            val parsed = digits.toIntOrNull()
                                                            if (parsed == null || parsed < 1) {
                                                                qtyText = ""
                                                                return@BasicTextField
                                                            }
                                                            val res = posViewModel.setQuantity(
                                                                item.product.id,
                                                                parsed,
                                                                settings.allowNegativeStock
                                                            )
                                                            if (res.clampedByStock) {
                                                                qtyText = res.appliedQuantity.toString()
                                                                val limitMsg = "${strings.stockLimitReachedMsg}: ${item.product.name} (${res.availableStock})"
                                                                cartBannerFeedback = false to limitMsg
                                                                Toast.makeText(context, limitMsg, Toast.LENGTH_SHORT).show()
                                                            } else {
                                                                qtyText = digits
                                                            }
                                                        },
                                                        singleLine = true,
                                                        cursorBrush = SolidColor(PrimaryBlue),
                                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                            fontWeight = FontWeight.Bold,
                                                            textAlign = TextAlign.Center,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        ),
                                                        keyboardOptions = KeyboardOptions(
                                                            keyboardType = KeyboardType.Number,
                                                            imeAction = ImeAction.Done
                                                        ),
                                                        keyboardActions = KeyboardActions(
                                                            onDone = {
                                                                val parsed = qtyText.toIntOrNull()?.takeIf { it >= 1 }
                                                                if (parsed != null) {
                                                                    val res = posViewModel.setQuantity(
                                                                        item.product.id,
                                                                        parsed,
                                                                        settings.allowNegativeStock
                                                                    )
                                                                    qtyText = res.appliedQuantity.toString()
                                                                } else {
                                                                    qtyText = item.quantity.toString()
                                                                }
                                                                focusManager.clearFocus()
                                                            }
                                                        ),
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .onFocusChanged { focus ->
                                                                isQtyFocused = focus.isFocused
                                                                if (!focus.isFocused) {
                                                                    val parsed = qtyText.toIntOrNull()
                                                                    if (parsed == null || parsed < 1) {
                                                                        qtyText = item.quantity.toString()
                                                                    } else {
                                                                        val res = posViewModel.setQuantity(
                                                                            item.product.id,
                                                                            parsed,
                                                                            settings.allowNegativeStock
                                                                        )
                                                                        qtyText = res.appliedQuantity.toString()
                                                                    }
                                                                }
                                                            }
                                                            .testTag("cart_qty_input_${item.product.id}")
                                                    )
                                                }
                                                IconButton(
                                                    onClick = {
                                                        focusManager.clearFocus()
                                                        posViewModel.updateQuantity(item.product.id, 1, settings.allowNegativeStock)
                                                    },
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .testTag("cart_qty_inc_${item.product.id}")
                                                ) {
                                                    Icon(Icons.Default.AddCircleOutline, contentDescription = "Increase quantity", modifier = Modifier.size(21.dp))
                                                }
                                                IconButton(
                                                    onClick = {
                                                        focusManager.clearFocus()
                                                        posViewModel.removeItem(item.product.id)
                                                    },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = strings.delete, tint = ExpenseCoral, modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            if (idx < posUiState.cart.lastIndex) HorizontalDivider()
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Customer & Payment Card
                    if (posUiState.cart.isNotEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(14.dp)
                                ) {
                                    Text(strings.selectCustomer, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

                                    ExposedDropdownMenuBox(
                                        expanded = customerExpanded,
                                        onExpandedChange = { customerExpanded = !customerExpanded }
                                    ) {
                                        val selectedLabel = posUiState.selectedCustomer?.let { c ->
                                            if (c.phone.isNotBlank()) "${c.name} (${c.phone})" else c.name
                                        } ?: strings.walkInManualOption
                                        OutlinedTextField(
                                            value = selectedLabel,
                                            onValueChange = {},
                                            readOnly = true,
                                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = customerExpanded) },
                                            modifier = Modifier
                                                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                                                .fillMaxWidth()
                                                .testTag("pos_customer_dropdown")
                                        )
                                        ExposedDropdownMenu(
                                            expanded = customerExpanded,
                                            onDismissRequest = { customerExpanded = false }
                                        ) {
                                            DropdownMenuItem(
                                                text = { Text(strings.walkInManualOption, fontWeight = FontWeight.SemiBold) },
                                                onClick = {
                                                    posViewModel.selectCustomer(null)
                                                    customerExpanded = false
                                                }
                                            )
                                            savedCustomers.forEach { c ->
                                                DropdownMenuItem(
                                                    text = { Text("${c.name}${if (c.phone.isNotBlank()) " (${c.phone})" else ""}") },
                                                    onClick = {
                                                        posViewModel.selectCustomer(c)
                                                        customerExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }

                                    if (posUiState.selectedCustomer == null) {
                                        OutlinedTextField(
                                            value = posUiState.manualCustomerName,
                                            onValueChange = { posViewModel.updateManualCustomerName(it) },
                                            label = { Text(strings.customerName) },
                                            placeholder = { Text(strings.walkInNamePlaceholder) },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("pos_walkin_customer_name_input")
                                        )
                                        if (posUiState.dueAmount > 0.0) {
                                            OutlinedTextField(
                                                value = posUiState.manualCustomerPhone,
                                                onValueChange = { posViewModel.updateManualCustomerPhone(it) },
                                                label = { Text(strings.phoneNumber) },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                singleLine = true,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = posUiState.discountText,
                                        onValueChange = { posViewModel.updateDiscount(it) },
                                        label = { Text(strings.discount) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    // Payment Mode (Full / Partial / Due)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(
                                            "FULL" to strings.fullPayment,
                                            "PARTIAL" to strings.partialPayment,
                                            "DUE" to strings.duePayment
                                        ).forEach { (mode, label) ->
                                            FilterChip(
                                                selected = posUiState.paymentMode == mode,
                                                onClick = { posViewModel.updatePaymentMode(mode) },
                                                label = { Text(label) }
                                            )
                                        }
                                    }

                                    if (posUiState.paymentMode == "PARTIAL") {
                                        OutlinedTextField(
                                            value = posUiState.paidAmountText,
                                            onValueChange = { posViewModel.updatePaidAmount(it) },
                                            label = { Text(strings.paidAmount) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    Text(strings.paymentMethod, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.horizontalScroll(rememberScrollState())
                                    ) {
                                        PaymentMethodType.entries.forEach { method ->
                                            FilterChip(
                                                selected = posUiState.paymentMethod == method,
                                                onClick = { posViewModel.selectPaymentMethod(method) },
                                                label = { Text(method.label(language)) }
                                            )
                                        }
                                    }

                                    if (posUiState.paymentMethod == PaymentMethodType.OTHER) {
                                        OutlinedTextField(
                                            value = posUiState.customPaymentMethod,
                                            onValueChange = { posViewModel.updateCustomPaymentMethod(it) },
                                            label = { Text(strings.customPaymentMethodHint) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    HorizontalDivider()
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = strings.invoiceLanguageLabel,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = settings.invoiceLanguage == AppLanguage.BANGLA,
                                                onClick = { onSetInvoiceLanguage(AppLanguage.BANGLA) },
                                                label = { Text("বাংলা", fontWeight = FontWeight.Bold) },
                                                modifier = Modifier.testTag("invoice_language_bn")
                                            )
                                            FilterChip(
                                                selected = settings.invoiceLanguage == AppLanguage.ENGLISH,
                                                onClick = { onSetInvoiceLanguage(AppLanguage.ENGLISH) },
                                                label = { Text("English", fontWeight = FontWeight.Bold) },
                                                modifier = Modifier.testTag("invoice_language_en")
                                            )
                                        }
                                    }
                                    SummaryLine(strings.subtotal, CurrencyFormatter.formatBdt(posUiState.subtotal))
                                    SummaryLine(strings.discount, CurrencyFormatter.formatBdt(posUiState.discountAmount))
                                    SummaryLine(strings.grandTotal, CurrencyFormatter.formatBdt(posUiState.grandTotal), bold = true, color = PrimaryBlue)
                                    SummaryLine(strings.paidAmount, CurrencyFormatter.formatBdt(posUiState.effectivePaid), color = ProfitEmerald)
                                    SummaryLine(strings.dueAmount, CurrencyFormatter.formatBdt(posUiState.dueAmount), color = if (posUiState.dueAmount > 0) DueAmber else MaterialTheme.colorScheme.onSurface)
                                    if (canViewProfit) {
                                        SummaryLine(strings.grossProfit, CurrencyFormatter.formatBdt(posUiState.estimatedGrossProfit), color = ProfitEmerald)
                                    }

                                    if (posUiState.errorMessage != null) {
                                        val msg = if (posUiState.errorMessage.startsWith("NEGATIVE_STOCK_BLOCKED")) {
                                            strings.negativeStockBlocked
                                        } else posUiState.errorMessage
                                        Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                                    }

                                    Button(
                                        onClick = {
                                            val defaultWalkIn = if (settings.invoiceLanguage == AppLanguage.BANGLA) {
                                                "সাধারণ ক্রেতা"
                                            } else {
                                                "Walk-in Customer"
                                            }
                                            posViewModel.checkout(user, defaultWalkIn)
                                        },
                                        enabled = !posUiState.isSaving,
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("pos_complete_sale_button")
                                    ) {
                                        Text(strings.completeSale, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // Sales & Invoices History Tab
            Column(modifier = Modifier.fillMaxSize()) {
                OutlinedTextField(
                    value = invoiceSearch,
                    onValueChange = { invoiceSearch = it },
                    placeholder = { Text(strings.searchInvoiceHint) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                )

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = pagedSales,
                        key = { it.id },
                        contentType = { "sale_invoice_card" }
                    ) { sale ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    scope.launch {
                                        previewItems = repository.getSaleItems(sale.id)
                                        previewSale = sale
                                    }
                                }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sale.invoiceNumber, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                    Text(
                                        PdfAndExportHelper.localizeInvoiceCustomerName(sale.customerName, language),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                    Text(
                                        DateTimeUtils.formatDateTime(sale.saleDate, language),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        CurrencyFormatter.formatBdt(sale.grandTotal),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlue
                                    )
                                    if (sale.dueAmount > 0) {
                                        StatusPill(
                                            text = "${strings.dueLabel}: ${CurrencyFormatter.formatBdt(sale.dueAmount)}",
                                            color = DueAmber,
                                            background = DueAmberSoft
                                        )
                                    } else {
                                        StatusPill(
                                            text = strings.fullPayment,
                                            color = ProfitEmerald,
                                            background = ProfitEmeraldSoft
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (filteredSales.size > pagedSales.size) {
                        item {
                            OutlinedButton(
                                onClick = { salesVisibleLimit += 60 },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            ) {
                                Text("+${minOf(60, filteredSales.size - pagedSales.size)} (${filteredSales.size - pagedSales.size} more)")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                if (!scannerContinuousMode) {
                    showScanner = false
                }
                scope.launch {
                    val found = repository.findProductForPosScan(code)
                    if (found != null) {
                        handleCartAddFeedback(found, fromScanner = true)
                    } else {
                        val normalized = repository.normalizeScannedBarcode(code)
                        val notFoundMsg = "${strings.barcode}: $normalized — ${strings.noDataYet}"
                        scannerFeedback = false to notFoundMsg
                        cartBannerFeedback = false to notFoundMsg
                        if (!scannerContinuousMode) {
                            Toast.makeText(context, notFoundMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onBarcodesDetected = { codes ->
                if (!scannerContinuousMode) {
                    showScanner = false
                }
                scope.launch {
                    val found = repository.findProductForPosScanCandidates(codes)
                    if (found != null) {
                        handleCartAddFeedback(found, fromScanner = true)
                    } else {
                        val preferredRaw = codes.firstOrNull { !it.startsWith("http", ignoreCase = true) }
                            ?: codes.firstOrNull().orEmpty()
                        val normalized = repository.normalizeScannedBarcode(preferredRaw)
                        val notFoundMsg = "${strings.barcode}: $normalized — ${strings.noDataYet}"
                        scannerFeedback = false to notFoundMsg
                        cartBannerFeedback = false to notFoundMsg
                        if (!scannerContinuousMode) {
                            Toast.makeText(context, notFoundMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            },
            onDismiss = {
                showScanner = false
                scannerFeedback = null
            },
            continuousScanDefault = scannerContinuousMode,
            allowContinuousToggle = true,
            cartItemCount = posUiState.cart.sumOf { it.quantity },
            cartTotalFormatted = CurrencyFormatter.formatBdt(posUiState.grandTotal),
            cartItems = posUiState.cart,
            lastScanFeedback = scannerFeedback,
            onContinuousModeChanged = { scannerContinuousMode = it }
        )
    }

    previewSale?.let { sale ->
        InvoicePreviewDialog(
            sale = sale,
            items = previewItems,
            settings = settings,
            canProcessReturn = canCreateSales,
            onSetInvoiceLanguage = onSetInvoiceLanguage,
            onReturnItem = { item -> returnTarget = sale to item },
            onDismiss = { previewSale = null }
        )
    }

    returnTarget?.let { (sale, item) ->
        var returnQtyText by remember { mutableStateOf("1") }
        val maxReturn = (item.quantity - item.returnedQuantity).coerceAtLeast(0)
        AlertDialog(
            onDismissRequest = { returnTarget = null },
            title = { Text(strings.returnItems, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${item.productName} (Max: $maxReturn)")
                    OutlinedTextField(
                        value = returnQtyText,
                        onValueChange = { returnQtyText = it },
                        label = { Text(strings.quantity) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val qty = returnQtyText.toIntOrNull() ?: 0
                        scope.launch {
                            repository.processSaleReturnAtomic(user, sale, item, qty)
                            previewItems = repository.getSaleItems(sale.id)
                            returnTarget = null
                        }
                    }
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { returnTarget = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun SummaryLine(label: String, value: String, bold: Boolean = false, color: Color = MaterialTheme.colorScheme.onSurface) {
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold, color = color)
    }
}

/**
 * Customer-facing Invoice Preview Dialog.
 * STRICT RULE: Never displays purchase price or profit!
 */
@Composable
fun InvoicePreviewDialog(
    sale: SaleEntity,
    items: List<SaleItemEntity>,
    settings: ShopSettingsState,
    canProcessReturn: Boolean,
    onSetInvoiceLanguage: (AppLanguage) -> Unit = {},
    onReturnItem: (SaleItemEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val invoiceLang = settings.invoiceLanguage
    val invStrings = remember(invoiceLang) { stringsFor(invoiceLang) }
    val shopLogoBitmap = remember(settings.shopLogoUri) {
        ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, settings.shopLogoUri)
    }
    val fbQrBitmap = remember(settings.facebookPageUrl) {
        ImageCompressionHelper.generateQrBitmap(settings.facebookPageUrl, 220)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (shopLogoBitmap != null) {
                        Image(
                            bitmap = shopLogoBitmap.asImageBitmap(),
                            contentDescription = settings.shopName,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                    } else {
                        Image(
                            painter = painterResource(id = R.drawable.img_mr_shop_logo),
                            contentDescription = settings.shopName,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            settings.shopName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(sale.invoiceNumber, style = MaterialTheme.typography.labelSmall, color = PrimaryBlue)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Surface(
                        color = if (invoiceLang == AppLanguage.BANGLA) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onSetInvoiceLanguage(AppLanguage.BANGLA) }
                    ) {
                        Text(
                            "বাংলা",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (invoiceLang == AppLanguage.BANGLA) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        color = if (invoiceLang == AppLanguage.ENGLISH) PrimaryBlue else MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.clickable { onSetInvoiceLanguage(AppLanguage.ENGLISH) }
                    ) {
                        Text(
                            "EN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (invoiceLang == AppLanguage.ENGLISH) Color.White else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // 3-Column Header: Left = Shop Logo, Center = Shop Details, Right = Facebook Page QR
                Surface(color = BrandYellowSoft, shape = RoundedCornerShape(10.dp)) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (shopLogoBitmap != null) {
                                Image(
                                    bitmap = shopLogoBitmap.asImageBitmap(),
                                    contentDescription = settings.shopName,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .size(50.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .padding(2.dp)
                                )
                            }
                            Column(
                                horizontalAlignment = if (shopLogoBitmap != null || fbQrBitmap != null) {
                                    Alignment.CenterHorizontally
                                } else {
                                    Alignment.Start
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    settings.shopName,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = NavyInk,
                                    textAlign = if (shopLogoBitmap != null || fbQrBitmap != null) TextAlign.Center else TextAlign.Start
                                )
                                if (settings.shopAddress.isNotBlank()) {
                                    Text(
                                        settings.shopAddress,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyInk,
                                        textAlign = if (shopLogoBitmap != null || fbQrBitmap != null) TextAlign.Center else TextAlign.Start
                                    )
                                }
                                if (settings.shopPhone.isNotBlank()) {
                                    Text(
                                        "${invStrings.phoneNumber}: ${settings.shopPhone}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = NavyInk,
                                        textAlign = if (shopLogoBitmap != null || fbQrBitmap != null) TextAlign.Center else TextAlign.Start
                                    )
                                }
                            }
                            if (fbQrBitmap != null) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Image(
                                        bitmap = fbQrBitmap.asImageBitmap(),
                                        contentDescription = invStrings.facebookPageQrLabel,
                                        modifier = Modifier
                                            .size(50.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(Color.White)
                                            .padding(2.dp)
                                    )
                                    Text(
                                        invStrings.facebookPageQrLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = NavyInk
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = NavyInk.copy(alpha = 0.15f))
                        val localizedCustomer = PdfAndExportHelper.localizeInvoiceCustomerName(sale.customerName, invoiceLang)
                        val methodLabel = if (sale.paymentMethod == PaymentMethodType.OTHER.name && sale.customPaymentMethod.isNotBlank()) {
                            sale.customPaymentMethod
                        } else {
                            PaymentMethodType.fromName(sale.paymentMethod).label(invoiceLang)
                        }
                        Text("${invStrings.customerName}: $localizedCustomer", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = NavyInk)
                        Text("${invStrings.dateAndTime}: ${DateTimeUtils.formatDateTime(sale.saleDate, invoiceLang)}", style = MaterialTheme.typography.labelSmall, color = NavyInk)
                        Text("${invStrings.paymentMethod}: $methodLabel", style = MaterialTheme.typography.labelSmall, color = NavyInk)
                    }
                }

                Box(modifier = Modifier.fillMaxWidth()) {
                    if (shopLogoBitmap != null) {
                        Image(
                            bitmap = shopLogoBitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(vertical = 8.dp)
                                .size(190.dp)
                                .alpha(0.22f)
                        )
                    }
                    Column(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        HorizontalDivider()
                        items.forEach { item ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.productName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                    Text(
                                        "${item.quantity} x ${CurrencyFormatter.formatBdt(item.unitPrice)}" +
                                            if (item.warrantyPeriod.isNotBlank()) " • ${item.warrantyPeriod}" else "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (item.returnedQuantity > 0) {
                                        Text("${invStrings.returnedLabel}: ${item.returnedQuantity}", style = MaterialTheme.typography.labelSmall, color = ExpenseCoral)
                                    }
                                }
                                Text(CurrencyFormatter.formatBdt(item.lineTotal), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                                if (canProcessReturn && item.quantity > item.returnedQuantity) {
                                    IconButton(onClick = { onReturnItem(item) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Replay, contentDescription = strings.returnItems, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            HorizontalDivider()
                        }

                        SummaryLine(invStrings.subtotal, CurrencyFormatter.formatBdt(sale.subtotal))
                        SummaryLine(invStrings.discount, CurrencyFormatter.formatBdt(sale.discountAmount))
                        SummaryLine(invStrings.grandTotal, CurrencyFormatter.formatBdt(sale.grandTotal), bold = true, color = PrimaryBlue)
                        SummaryLine(invStrings.invoicePaidLabel, CurrencyFormatter.formatBdt(sale.paidAmount), color = ProfitEmerald)
                        SummaryLine(invStrings.dueAmount, CurrencyFormatter.formatBdt(sale.dueAmount), color = DueAmber)

                        val rawFooter = settings.invoiceFooter.trim()
                        val localizedFooter = if (
                            rawFooter.isBlank() ||
                            rawFooter.contains("ধন্যবাদ! আবার আসবেন। / Thank you", ignoreCase = true)
                        ) {
                            invStrings.thankYouInvoiceMsg
                        } else {
                            rawFooter
                        }
                        Text(
                            localizedFooter,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedButton(
                            onClick = {
                                val pdf = PdfAndExportHelper.generateInvoicePdf(context, sale, items, settings, invoiceLang)
                                PdfAndExportHelper.printPdfFile(context, pdf, sale.invoiceNumber)
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.printInvoice, style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            onClick = {
                                val pdf = PdfAndExportHelper.generateInvoicePdf(context, sale, items, settings, invoiceLang)
                                Toast.makeText(context, "PDF: ${pdf.name}", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.downloadPdf, style = MaterialTheme.typography.labelSmall)
                        }
                        Button(
                            onClick = {
                                val pdf = PdfAndExportHelper.generateInvoicePdf(context, sale, items, settings, invoiceLang)
                                PdfAndExportHelper.shareFile(context, pdf, "application/pdf")
                            },
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.sharePdf, style = MaterialTheme.typography.labelSmall)
                        }
                    }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.close)
            }
        }
    )
}
