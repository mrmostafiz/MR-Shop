package com.example.ui.products

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entities.ProductEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.InventoryAlertHelper
import com.example.domain.models.SyncSummary
import com.example.utils.ShopSettingsState
import com.example.scanner.BarcodeScannerDialog
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.ProductThumbnail
import com.example.ui.components.StatusPill
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.CurrencyFormatter
import com.example.utils.ImageCompressionHelper
import com.example.utils.LocalAppStrings
import com.example.utils.PdfAndExportHelper
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.InputStreamReader

@Composable
fun ProductsScreen(
    user: UserEntity,
    settings: ShopSettingsState = ShopSettingsState(),
    products: List<ProductEntity>,
    suppliers: List<SupplierEntity>,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    unreadNotices: Int = 0,
    canManageProducts: Boolean,
    canViewProfit: Boolean,
    initialOpenScanner: Boolean = false,
    initialOpenAdd: Boolean = false,
    onConsumedInitialAction: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onNoticesClick: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val scope = rememberCoroutineScope()

    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var selectedBrand by remember { mutableStateOf<String?>(null) }

    var showScanner by remember { mutableStateOf(false) }
    var editingProduct by remember { mutableStateOf<ProductEntity?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }
    var detailProduct by remember { mutableStateOf<ProductEntity?>(null) }

    LaunchedEffect(initialOpenScanner, initialOpenAdd) {
        if (initialOpenScanner) {
            showScanner = true
            onConsumedInitialAction()
        } else if (initialOpenAdd && canManageProducts) {
            editingProduct = ProductEntity(name = "", minStockAlert = settings.defaultMinStockThreshold)
            showFormDialog = true
            onConsumedInitialAction()
        }
    }

    val categories = remember(products) {
        products.mapNotNull { it.category.takeIf { c -> c.isNotBlank() } }.distinct().sorted()
    }
    val brands = remember(products) {
        products.mapNotNull { it.brand.takeIf { b -> b.isNotBlank() } }.distinct().sorted()
    }

    val filteredProducts = remember(products, searchQuery, selectedCategory, selectedBrand) {
        val q = searchQuery.trim().lowercase()
        products.filter { p ->
            val matchesQuery = q.isEmpty() ||
                p.name.lowercase().contains(q) ||
                p.sku.lowercase().contains(q) ||
                p.barcode.lowercase().contains(q) ||
                p.modelNumber.lowercase().contains(q) ||
                p.brand.lowercase().contains(q)
            val matchesCat = selectedCategory == null || p.category == selectedCategory
            val matchesBrand = selectedBrand == null || p.brand == selectedBrand
            matchesQuery && matchesCat && matchesBrand
        }
    }

    var visibleLimit by remember(searchQuery, selectedCategory, selectedBrand) { mutableIntStateOf(60) }
    val pagedProducts = remember(filteredProducts, visibleLimit) {
        if (filteredProducts.size <= visibleLimit) filteredProducts else filteredProducts.take(visibleLimit)
    }

    val csvImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                val imported = parseProductsFromCsv(context, uri, settings.defaultMinStockThreshold.coerceAtLeast(1))
                if (imported.isNotEmpty()) {
                    repository.bulkImportProducts(user, imported)
                    Toast.makeText(context, "${strings.bulkImportSuccess}: ${imported.size}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    Scaffold(
        floatingActionButton = {
            if (canManageProducts) {
                FloatingActionButton(
                    onClick = {
                        editingProduct = ProductEntity(name = "", minStockAlert = settings.defaultMinStockThreshold)
                        showFormDialog = true
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("add_product_fab")
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.addProduct)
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
                title = strings.productsTitle,
                subtitle = "${products.size} ${strings.totalItems}",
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

            // Search + Scan + CSV row
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text(strings.searchProductsHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_search_input")
                    )
                    Surface(
                        color = PrimaryBlue,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .size(54.dp)
                            .clickable { showScanner = true }
                            .testTag("product_scan_button")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.QrCodeScanner,
                                contentDescription = strings.scanBarcode,
                                tint = Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    if (canManageProducts) {
                        OutlinedButton(
                            onClick = { csvImportLauncher.launch("text/*") },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.importCsv, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val headers = listOf(
                                "Name", "SKU", "Barcode", "Category", "Brand", "Model",
                                "PurchasePrice", "SellingPrice", "WholesalePrice", "Stock", "MinAlert", "Warranty"
                            )
                            val rows = products.map {
                                listOf(
                                    it.name, it.sku, it.barcode, it.category, it.brand, it.modelNumber,
                                    if (canViewProfit) it.purchasePrice.toString() else "-",
                                    it.sellingPrice.toString(), it.wholesalePrice.toString(),
                                    it.currentStock.toString(), it.minStockAlert.toString(), it.warrantyPeriod
                                )
                            }
                            val file = PdfAndExportHelper.generateCsvFile(context, "mr_shop_products", headers, rows)
                            PdfAndExportHelper.shareFile(context, file, "text/csv")
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.exportCsv, style = MaterialTheme.typography.labelMedium)
                    }

                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text(strings.allCategories) }
                    )
                    categories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                            label = { Text(cat) }
                        )
                    }
                    brands.forEach { br ->
                        FilterChip(
                            selected = selectedBrand == br,
                            onClick = { selectedBrand = if (selectedBrand == br) null else br },
                            label = { Text(br) }
                        )
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Text(
                        text = strings.noDataYet,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(
                        items = pagedProducts,
                        key = { it.id },
                        contentType = { "product_card" }
                    ) { product ->
                        ProductCard(
                            product = product,
                            settings = settings,
                            canViewProfit = canViewProfit,
                            onClick = { detailProduct = product }
                        )
                    }
                    if (filteredProducts.size > pagedProducts.size) {
                        item {
                            OutlinedButton(
                                onClick = { visibleLimit += 60 },
                                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                            ) {
                                Text("+${minOf(60, filteredProducts.size - pagedProducts.size)} (${filteredProducts.size - pagedProducts.size} more)")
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
                showScanner = false
                scope.launch {
                    val found = repository.findProductForProductScreenScan(code)
                    val normalizedCode = repository.normalizeScannedBarcode(code)
                    if (found != null) {
                        detailProduct = found
                    } else if (canManageProducts) {
                        editingProduct = ProductEntity(name = "", barcode = normalizedCode, minStockAlert = settings.defaultMinStockThreshold)
                        showFormDialog = true
                    } else {
                        Toast.makeText(context, "${strings.barcode}: $normalizedCode — ${strings.noDataYet}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onBarcodesDetected = { codes ->
                showScanner = false
                scope.launch {
                    val found = repository.findProductForProductScreenScanCandidates(codes)
                    val preferredRaw = codes.firstOrNull { !it.startsWith("http", ignoreCase = true) } ?: codes.firstOrNull().orEmpty()
                    val normalizedCode = repository.normalizeScannedBarcode(preferredRaw)
                    if (found != null) {
                        detailProduct = found
                    } else if (canManageProducts) {
                        editingProduct = ProductEntity(name = "", barcode = normalizedCode, minStockAlert = settings.defaultMinStockThreshold)
                        showFormDialog = true
                    } else {
                        Toast.makeText(context, "${strings.barcode}: $normalizedCode — ${strings.noDataYet}", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showScanner = false }
        )
    }

    detailProduct?.let { p ->
        AlertDialog(
            onDismissRequest = { detailProduct = null },
            title = { Text(p.name, fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState())
                ) {
                    if (p.imageUri.isNotBlank()) {
                        ProductThumbnail(
                            imageUri = p.imageUri,
                            contentDescription = p.name,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(140.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                    DetailRow(strings.sku, p.sku)
                    DetailRow(strings.barcode, p.barcode)
                    DetailRow(strings.category, p.category)
                    DetailRow(strings.brand, p.brand)
                    DetailRow(strings.modelNumber, p.modelNumber)
                    if (canViewProfit) {
                        DetailRow(strings.purchasePrice, CurrencyFormatter.formatBdt(p.purchasePrice))
                    }
                    DetailRow(strings.sellingPrice, CurrencyFormatter.formatBdt(p.sellingPrice))
                    DetailRow(strings.wholesalePrice, CurrencyFormatter.formatBdt(p.wholesalePrice))
                    DetailRow(strings.currentStock, "${p.currentStock}")
                    DetailRow(strings.warrantyPeriod, p.warrantyPeriod)
                    DetailRow(strings.serialOrImei, p.serialOrImei)
                    DetailRow(strings.supplier, p.supplierName)
                    if (p.description.isNotBlank()) DetailRow(strings.description, p.description)
                }
            },
            confirmButton = {
                if (canManageProducts) {
                    Button(
                        onClick = {
                            editingProduct = p
                            detailProduct = null
                            showFormDialog = true
                        }
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.edit)
                    }
                }
            },
            dismissButton = {
                Row {
                    if (canManageProducts) {
                        TextButton(
                            onClick = {
                                scope.launch {
                                    repository.deleteProductSafely(user, p).onSuccess { hardDeleted ->
                                        if (!hardDeleted) {
                                            Toast.makeText(context, strings.deleteBlockedHasHistory, Toast.LENGTH_LONG).show()
                                        }
                                    }
                                    detailProduct = null
                                }
                            }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(strings.delete, color = ExpenseCoral)
                        }
                    }
                    TextButton(onClick = { detailProduct = null }) {
                        Text(strings.close)
                    }
                }
            }
        )
    }

    val activeEditingProduct = editingProduct
    if (showFormDialog && activeEditingProduct != null) {
        ProductFormDialog(
            initial = activeEditingProduct,
            settings = settings,
            suppliers = suppliers,
            canViewProfit = canViewProfit,
            repository = repository,
            onDismiss = { showFormDialog = false },
            onSave = { toSave ->
                scope.launch {
                    repository.saveProduct(user, toSave).onSuccess {
                        showFormDialog = false
                    }
                }
            }
        )
    }
}

@Composable
private fun ProductCard(
    product: ProductEntity,
    settings: ShopSettingsState,
    canViewProfit: Boolean,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            ProductThumbnail(
                imageUri = product.imageUri,
                contentDescription = product.name,
                modifier = Modifier.size(56.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = product.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val sub = listOf(product.brand, product.modelNumber, product.sku)
                    .filter { it.isNotBlank() }
                    .joinToString(" • ")
                if (sub.isNotBlank()) {
                    Text(
                        text = sub,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val threshold = InventoryAlertHelper.effectiveThreshold(product, settings)
                    val stockColor = when {
                        product.currentStock <= 0 -> ExpenseCoral
                        product.currentStock <= threshold -> DueAmber
                        else -> ProfitEmerald
                    }
                    val stockBg = when {
                        product.currentStock <= 0 -> ExpenseCoralSoft
                        product.currentStock <= threshold -> DueAmberSoft
                        else -> ProfitEmeraldSoft
                    }
                    StatusPill(
                        text = "${strings.currentStock}: ${product.currentStock}",
                        color = stockColor,
                        background = stockBg
                    )
                    if (product.status != "ACTIVE") {
                        StatusPill(
                            text = strings.inactiveStatus,
                            color = ExpenseCoral,
                            background = ExpenseCoralSoft
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = CurrencyFormatter.formatBdt(product.sellingPrice),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = PrimaryBlue
                )
                if (canViewProfit && product.purchasePrice > 0) {
                    Text(
                        text = "Cost: ${CurrencyFormatter.formatBdt(product.purchasePrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProductFormDialog(
    initial: ProductEntity,
    settings: ShopSettingsState,
    suppliers: List<SupplierEntity>,
    canViewProfit: Boolean,
    repository: ShopRepository,
    onDismiss: () -> Unit,
    onSave: (ProductEntity) -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current

    var name by remember { mutableStateOf(initial.name) }
    var sku by remember { mutableStateOf(initial.sku) }
    var barcode by remember { mutableStateOf(initial.barcode) }
    var category by remember { mutableStateOf(initial.category) }
    var brand by remember { mutableStateOf(initial.brand) }
    var modelNumber by remember { mutableStateOf(initial.modelNumber) }
    var purchasePrice by remember { mutableStateOf(if (initial.purchasePrice > 0) initial.purchasePrice.toString() else "") }
    var sellingPrice by remember { mutableStateOf(if (initial.sellingPrice > 0) initial.sellingPrice.toString() else "") }
    var wholesalePrice by remember { mutableStateOf(if (initial.wholesalePrice > 0) initial.wholesalePrice.toString() else "") }
    var currentStock by remember { mutableStateOf(initial.currentStock.toString()) }
    var minStockAlert by remember { mutableStateOf(initial.minStockAlert.toString()) }
    var imageUri by remember { mutableStateOf(initial.imageUri) }
    var description by remember { mutableStateOf(initial.description) }
    var supplierName by remember { mutableStateOf(initial.supplierName) }
    var selectedSupplierId by remember { mutableStateOf(initial.supplierId) }
    var warrantyPeriod by remember { mutableStateOf(initial.warrantyPeriod) }
    var serialOrImei by remember { mutableStateOf(initial.serialOrImei) }
    var isActive by remember { mutableStateOf(initial.status == "ACTIVE") }
    var duplicateBarcode by remember { mutableStateOf(false) }
    var showInnerScanner by remember { mutableStateOf(false) }
    var supplierExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(barcode) {
        duplicateBarcode = if (barcode.isNotBlank()) {
            repository.isBarcodeDuplicate(barcode, initial.id)
        } else false
    }

    val formScope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            formScope.launch {
                ImageCompressionHelper.compressAndStoreImage(
                    context = context,
                    sourceUri = uri,
                    subDir = "product_media",
                    maxDimensionPx = 720,
                    jpegQuality = 78
                ).onSuccess { compressed ->
                    imageUri = compressed
                }.onFailure {
                    imageUri = uri.toString()
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial.id == 0L) strings.addProduct else strings.editProduct,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(460.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.pickImage)
                }

                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("${strings.productName} *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("product_name_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = sku,
                        onValueChange = { sku = it },
                        label = { Text(strings.sku) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = barcode,
                        onValueChange = { barcode = it },
                        label = { Text(strings.barcode) },
                        trailingIcon = {
                            IconButton(onClick = { showInnerScanner = true }) {
                                Icon(Icons.Default.QrCodeScanner, contentDescription = strings.scanBarcode)
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }

                if (duplicateBarcode) {
                    Surface(color = ExpenseCoralSoft, shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(8.dp)
                        ) {
                            Icon(Icons.Default.Warning, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.duplicateBarcodeWarning, style = MaterialTheme.typography.labelSmall, color = ExpenseCoral)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text(strings.category) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = brand,
                        onValueChange = { brand = it },
                        label = { Text(strings.brand) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = modelNumber,
                    onValueChange = { modelNumber = it },
                    label = { Text(strings.modelNumber) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (canViewProfit) {
                        OutlinedTextField(
                            value = purchasePrice,
                            onValueChange = { purchasePrice = it },
                            label = { Text(strings.purchasePrice) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = sellingPrice,
                        onValueChange = { sellingPrice = it },
                        label = { Text("${strings.sellingPrice} *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_selling_price_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wholesalePrice,
                        onValueChange = { wholesalePrice = it },
                        label = { Text(strings.wholesalePrice) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = currentStock,
                        onValueChange = { currentStock = it },
                        label = { Text(strings.currentStock) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("product_stock_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = minStockAlert,
                        onValueChange = { minStockAlert = it },
                        label = { Text(strings.minStockAlert) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = warrantyPeriod,
                        onValueChange = { warrantyPeriod = it },
                        label = { Text(strings.warrantyPeriod) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = serialOrImei,
                    onValueChange = { serialOrImei = it },
                    label = { Text(strings.serialOrImei) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                ExposedDropdownMenuBox(
                    expanded = supplierExpanded,
                    onExpandedChange = { supplierExpanded = !supplierExpanded }
                ) {
                    OutlinedTextField(
                        value = supplierName,
                        onValueChange = { supplierName = it },
                        label = { Text(strings.supplier) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = supplierExpanded) },
                        singleLine = true,
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = supplierExpanded,
                        onDismissRequest = { supplierExpanded = false }
                    ) {
                        suppliers.forEach { sup ->
                            DropdownMenuItem(
                                text = { Text(sup.name) },
                                onClick = {
                                    supplierName = sup.name
                                    selectedSupplierId = sup.id
                                    supplierExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(strings.description) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.productStatus, style = MaterialTheme.typography.bodyMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (isActive) strings.activeStatus else strings.inactiveStatus, style = MaterialTheme.typography.labelMedium)
                        Spacer(modifier = Modifier.width(6.dp))
                        Switch(checked = isActive, onCheckedChange = { isActive = it })
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val item = initial.copy(
                        name = name.trim(),
                        sku = sku.trim(),
                        barcode = barcode.trim(),
                        category = category.trim(),
                        brand = brand.trim(),
                        modelNumber = modelNumber.trim(),
                        purchasePrice = purchasePrice.toDoubleOrNull() ?: 0.0,
                        sellingPrice = sellingPrice.toDoubleOrNull() ?: 0.0,
                        wholesalePrice = wholesalePrice.toDoubleOrNull() ?: 0.0,
                        currentStock = currentStock.toIntOrNull() ?: 0,
                        minStockAlert = (minStockAlert.toIntOrNull() ?: settings.defaultMinStockThreshold).coerceAtLeast(1),
                        imageUri = imageUri,
                        description = description.trim(),
                        supplierId = selectedSupplierId,
                        supplierName = supplierName.trim(),
                        warrantyPeriod = warrantyPeriod.trim(),
                        serialOrImei = serialOrImei.trim(),
                        status = if (isActive) "ACTIVE" else "INACTIVE"
                    )
                    onSave(item)
                },
                enabled = name.isNotBlank() && (sellingPrice.toDoubleOrNull() ?: 0.0) > 0.0,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.testTag("save_product_button")
            ) {
                Text(strings.save)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(strings.cancel)
            }
        }
    )

    if (showInnerScanner) {
        BarcodeScannerDialog(
            onBarcodeScanned = { code ->
                barcode = repository.normalizeScannedBarcode(code)
                showInnerScanner = false
            },
            onBarcodesDetected = { codes ->
                val preferred = codes.firstOrNull { !it.startsWith("http", ignoreCase = true) } ?: codes.firstOrNull().orEmpty()
                barcode = repository.normalizeScannedBarcode(preferred)
                showInnerScanner = false
            },
            onDismiss = { showInnerScanner = false }
        )
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    if (value.isBlank()) return
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(modifier = Modifier.width(12.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
    }
    HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
}

private fun parseProductsFromCsv(
    context: android.content.Context,
    uri: Uri,
    defaultThreshold: Int = 5
): List<ProductEntity> {
    val result = mutableListOf<ProductEntity>()
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BufferedReader(InputStreamReader(stream)).useLines { lines ->
                lines.drop(1).forEach { line ->
                    val cols = line.split(",").map { it.trim().trim('"') }
                    if (cols.isNotEmpty() && cols[0].isNotBlank()) {
                        result.add(
                            ProductEntity(
                                name = cols.getOrElse(0) { "" },
                                sku = cols.getOrElse(1) { "" },
                                barcode = cols.getOrElse(2) { "" },
                                category = cols.getOrElse(3) { "" },
                                brand = cols.getOrElse(4) { "" },
                                modelNumber = cols.getOrElse(5) { "" },
                                purchasePrice = cols.getOrNull(6)?.toDoubleOrNull() ?: 0.0,
                                sellingPrice = cols.getOrNull(7)?.toDoubleOrNull() ?: 0.0,
                                wholesalePrice = cols.getOrNull(8)?.toDoubleOrNull() ?: 0.0,
                                currentStock = cols.getOrNull(9)?.toIntOrNull() ?: 0,
                                minStockAlert = (cols.getOrNull(10)?.toIntOrNull() ?: defaultThreshold).coerceAtLeast(1),
                                warrantyPeriod = cols.getOrElse(11) { "" }
                            )
                        )
                    }
                }
            }
        }
    }
    return result
}
