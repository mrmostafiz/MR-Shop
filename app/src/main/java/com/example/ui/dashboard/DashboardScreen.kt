package com.example.ui.dashboard

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entities.AppAlertEntity
import com.example.data.entities.UserEntity
import com.example.domain.models.DashboardMetrics
import com.example.domain.models.DashboardPeriod
import com.example.domain.models.InventoryAlertSummary
import com.example.domain.models.LowStockProductAlert
import com.example.domain.models.SyncSummary
import com.example.domain.models.UserRole
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.OfflineStatusBanner
import com.example.ui.components.ProfitTrendChartCard
import com.example.ui.components.SalesVsExpensesChartCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.NavyInk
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
import com.example.utils.ShopSettingsState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    user: UserEntity,
    settings: ShopSettingsState,
    metrics: DashboardMetrics,
    filter: DateRangeFilter,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    alerts: List<AppAlertEntity>,
    unreadAlerts: Int,
    unreadNotices: Int = 0,
    canViewProfit: Boolean,
    canManageProducts: Boolean = false,
    canManageExpenses: Boolean = false,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    onSelectCustomRange: (Long, Long) -> Unit,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onMarkAlertsRead: () -> Unit,
    onNoticesClick: (() -> Unit)? = null,
    onDismissLowStockBanner: (String) -> Unit = {},
    onUpdateThresholdSettings: (Int, Boolean, Boolean, Boolean, (Result<Int>) -> Unit) -> Unit = { _, _, _, _, cb ->
        cb(Result.success(0))
    },
    onNavigateToPos: () -> Unit,
    onNavigateToScanProduct: () -> Unit,
    onNavigateToAddProduct: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToStock: () -> Unit,
    onNavigateToLowStock: () -> Unit = onNavigateToStock,
    onNavigateToCustomers: () -> Unit,
    onNavigateToTallyKhata: () -> Unit = {},
    onNavigateToAiAssistant: () -> Unit = {}
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val role = UserRole.fromName(user.role)
    var showDatePicker by remember { mutableStateOf(false) }
    var showAlertsDialog by remember { mutableStateOf(false) }
    var showLowStockSheetDialog by remember { mutableStateOf(false) }
    var showThresholdSettingsDialog by remember { mutableStateOf(false) }

    val alertSummary = metrics.inventoryAlertSummary

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = settings.shopName,
            subtitle = "${strings.welcomeBack}, ${user.fullName} (${role.displayTitle(language)})",
            isOnline = isOnline,
            syncSummary = syncSummary,
            unreadAlerts = unreadAlerts,
            unreadNotices = unreadNotices,
            onToggleLanguage = onToggleLanguage,
            onSyncClick = onSyncNow,
            onAlertsClick = { showAlertsDialog = true },
            onNoticesClick = onNoticesClick
        )

        OfflineStatusBanner(
            isOnline = isOnline,
            pendingCount = syncSummary.pendingCount,
            failedCount = syncSummary.failedCount,
            onRetrySync = onSyncNow
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            // Inventory Threshold Warning Banner
            if (alertSummary.isBannerVisible) {
                item(key = "inventory_threshold_banner") {
                    Box(modifier = Modifier.animateItem()) {
                        DashboardInventoryWarningBanner(
                            summary = alertSummary,
                            settings = settings,
                            onInspectAll = { showLowStockSheetDialog = true },
                            onConfigureThreshold = { showThresholdSettingsDialog = true },
                            onRestock = onNavigateToLowStock,
                            onDismiss = { onDismissLowStockBanner(alertSummary.signature) }
                        )
                    }
                }
            }

            // Period Filter Chips
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    val chips = listOf(
                        DashboardPeriod.TODAY to strings.filterToday,
                        DashboardPeriod.LAST_7_DAYS to strings.filterLast7Days,
                        DashboardPeriod.LAST_30_DAYS to strings.filterLast30Days,
                        DashboardPeriod.THIS_MONTH to strings.filterThisMonth
                    )
                    chips.forEach { (period, label) ->
                        FilterChip(
                            selected = filter.period == period,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimaryBlue,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("period_chip_${period.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = filter.period == DashboardPeriod.CUSTOM,
                        onClick = { showDatePicker = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = {
                            Text(
                                if (filter.period == DashboardPeriod.CUSTOM) {
                                    "${DateTimeUtils.formatShortDate(filter.customStartMillis)} - ${DateTimeUtils.formatShortDate(filter.customEndMillis)}"
                                } else strings.filterCustom
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = PrimaryBlue,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("period_chip_custom")
                    )
                }
            }

            // Quick Actions Row
            item {
                Text(
                    text = strings.quickActions,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    QuickActionPill(strings.newSale, Icons.Default.PointOfSale, PrimaryBlue, onNavigateToPos)
                    QuickActionPill(strings.businessAiTitle, Icons.Default.AutoAwesome, ProfitEmerald, onNavigateToAiAssistant)
                    QuickActionPill(strings.tallyKhataTitle, Icons.Default.Book, PrimaryBlue, onNavigateToTallyKhata)
                    if (canManageProducts) {
                        QuickActionPill(strings.scanBarcode, Icons.Default.QrCodeScanner, NavyInk, onNavigateToScanProduct)
                        QuickActionPill(strings.addProduct, Icons.Default.AddBox, ProfitEmerald, onNavigateToAddProduct)
                    }
                    if (canManageExpenses) {
                        QuickActionPill(strings.addExpense, Icons.Default.ReceiptLong, ExpenseCoral, onNavigateToExpenses)
                    }
                    QuickActionPill(strings.syncNow, Icons.Default.Sync, StockCyan, onSyncNow)
                }
            }

            // Financial KPIs (Row 1)
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricCard(
                        title = strings.salesLabel,
                        value = CurrencyFormatter.formatBdt(metrics.salesTotal),
                        icon = Icons.Default.AttachMoney,
                        accentColor = PrimaryBlue,
                        accentBg = PrimaryBlueContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToPos
                    )
                    KpiMetricCard(
                        title = strings.expensesLabel,
                        value = CurrencyFormatter.formatBdt(metrics.expensesTotal),
                        icon = Icons.Default.MoneyOff,
                        accentColor = ExpenseCoral,
                        accentBg = ExpenseCoralSoft,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToExpenses
                    )
                }
            }

            // Financial KPIs (Row 2)
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricCard(
                        title = strings.dueLabel,
                        value = CurrencyFormatter.formatBdt(metrics.dueTotal),
                        icon = Icons.Default.WarningAmber,
                        accentColor = DueAmber,
                        accentBg = DueAmberSoft,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToCustomers
                    )
                    if (canViewProfit) {
                        KpiMetricCard(
                            title = strings.profitLabel,
                            value = CurrencyFormatter.formatBdt(metrics.netProfitTotal),
                            icon = Icons.Default.TrendingUp,
                            accentColor = if (metrics.netProfitTotal >= 0) ProfitEmerald else ExpenseCoral,
                            accentBg = if (metrics.netProfitTotal >= 0) ProfitEmeraldSoft else ExpenseCoralSoft,
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                        KpiMetricCard(
                            title = strings.totalProducts,
                            value = CurrencyFormatter.formatNumber(metrics.totalProducts),
                            icon = Icons.Default.ShoppingBag,
                            accentColor = StockCyan,
                            accentBg = StockCyanSoft,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Inventory Valuation KPIs
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    KpiMetricCard(
                        title = strings.totalStockQty,
                        value = CurrencyFormatter.formatNumber(metrics.totalStockQuantity),
                        icon = Icons.Default.Inventory2,
                        accentColor = StockCyan,
                        accentBg = StockCyanSoft,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToStock
                    )
                    KpiMetricCard(
                        title = strings.totalCustomers,
                        value = CurrencyFormatter.formatNumber(metrics.totalCustomers),
                        icon = Icons.Default.People,
                        accentColor = PrimaryBlue,
                        accentBg = PrimaryBlueContainer,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToCustomers
                    )
                }
            }

            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (canViewProfit) {
                        KpiMetricCard(
                            title = strings.stockPurchaseValue,
                            value = CurrencyFormatter.formatBdt(metrics.totalStockPurchaseValue),
                            icon = Icons.Default.Inventory2,
                            accentColor = NavyInk,
                            accentBg = BrandYellowSoft,
                            modifier = Modifier.weight(1f),
                            onClick = onNavigateToStock
                        )
                    }
                    KpiMetricCard(
                        title = strings.stockSaleValue,
                        value = CurrencyFormatter.formatBdt(metrics.totalStockSaleValue),
                        icon = Icons.Default.ShoppingBag,
                        accentColor = ProfitEmerald,
                        accentBg = ProfitEmeraldSoft,
                        modifier = Modifier.weight(1f),
                        onClick = onNavigateToStock
                    )
                    if (canViewProfit) {
                        KpiMetricCard(
                            title = strings.totalProducts,
                            value = CurrencyFormatter.formatNumber(metrics.totalProducts),
                            icon = Icons.Default.ShoppingBag,
                            accentColor = StockCyan,
                            accentBg = StockCyanSoft,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Sales vs Expenses Chart
            item {
                SalesVsExpensesChartCard(
                    title = strings.salesVsExpenses,
                    points = metrics.chartPoints
                )
            }

            // Profit Trend Chart
            if (canViewProfit) {
                item {
                    ProfitTrendChartCard(
                        title = strings.profitTrend,
                        points = metrics.chartPoints
                    )
                }
            }

            // Best Selling Products
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = strings.bestSellingProducts,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        if (metrics.bestSelling.isEmpty()) {
                            Text(
                                text = strings.noDataYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            metrics.bestSelling.forEachIndexed { idx, item ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 6.dp)
                                ) {
                                    Surface(
                                        color = PrimaryBlueContainer,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = "#${idx + 1}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimaryBlue,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.productName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${strings.quantity}: ${item.quantitySold}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = CurrencyFormatter.formatBdt(item.totalRevenue),
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlue
                                    )
                                }
                                if (idx < metrics.bestSelling.lastIndex) HorizontalDivider()
                            }
                        }
                    }
                }
            }

            // Low Stock Products
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = strings.lowStockProducts,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                StatusPill(
                                    text = "${alertSummary.items.size}",
                                    color = if (alertSummary.items.isEmpty()) ProfitEmerald else ExpenseCoral,
                                    background = if (alertSummary.items.isEmpty()) ProfitEmeraldSoft else ExpenseCoralSoft
                                )
                            }
                            TextButton(
                                onClick = { showThresholdSettingsDialog = true },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("low_stock_card_threshold_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Tune,
                                    contentDescription = strings.configureThreshold,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = strings.configureThreshold,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        if (alertSummary.items.isEmpty()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ProfitEmeraldSoft)
                                    .padding(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = strings.allStockHealthyMsg,
                                    tint = ProfitEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = strings.allStockHealthyMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ProfitEmerald,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        } else {
                            alertSummary.items.take(6).forEachIndexed { idx, alertItem ->
                                LowStockThresholdRow(
                                    alert = alertItem,
                                    onClick = onNavigateToLowStock
                                )
                                if (idx < minOf(alertSummary.items.lastIndex, 5)) HorizontalDivider()
                            }
                            if (alertSummary.items.size > 6) {
                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = { showLowStockSheetDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("low_stock_card_view_all_button")
                                ) {
                                    Text("${strings.inspectAllAlerts} (${alertSummary.items.size})")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDateRangePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                Button(
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis ?: s
                        if (s != null && e != null) {
                            onSelectCustomRange(s, e + 24 * 60 * 60 * 1000L - 1)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text(strings.confirm)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(strings.cancel)
                }
            }
        ) {
            DateRangePicker(state = state, modifier = Modifier.height(440.dp))
        }
    }

    if (showAlertsDialog) {
        AlertDialog(
            onDismissRequest = { showAlertsDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(strings.notificationsTitle, fontWeight = FontWeight.Bold)
                    TextButton(
                        onClick = {
                            showAlertsDialog = false
                            showThresholdSettingsDialog = true
                        },
                        modifier = Modifier.testTag("alerts_dialog_threshold_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = strings.configureThreshold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.configureThreshold, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(360.dp)
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.activeThresholdAlertsHeader,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            if (alertSummary.items.isNotEmpty()) {
                                TextButton(
                                    onClick = {
                                        showAlertsDialog = false
                                        onNavigateToLowStock()
                                    },
                                    modifier = Modifier.testTag("alerts_dialog_restock_button")
                                ) {
                                    Text(strings.restockAction)
                                }
                            }
                        }
                    }
                    if (alertSummary.items.isEmpty()) {
                        item {
                            Text(
                                text = strings.allStockHealthyMsg,
                                style = MaterialTheme.typography.bodySmall,
                                color = ProfitEmerald
                            )
                        }
                    } else {
                        items(alertSummary.items.size) { idx ->
                            val item = alertSummary.items[idx]
                            Surface(
                                color = if (item.isOutOfStock) ExpenseCoralSoft else DueAmberSoft,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showAlertsDialog = false
                                        onNavigateToLowStock()
                                    }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(10.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.product.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = NavyInk,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${strings.currentStock}: ${item.product.currentStock} / ${strings.minStockAlert}: ${item.effectiveThreshold}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = NavyInk.copy(alpha = 0.8f)
                                        )
                                    }
                                    StatusPill(
                                        text = if (item.isOutOfStock) strings.outOfStockBadge else strings.lowStockBadge,
                                        color = if (item.isOutOfStock) ExpenseCoral else DueAmber,
                                        background = Color.White
                                    )
                                }
                            }
                        }
                    }

                    item {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = strings.recentNotificationHistory,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                            if (unreadAlerts > 0) {
                                TextButton(
                                    onClick = onMarkAlertsRead,
                                    modifier = Modifier.testTag("alerts_mark_all_read_button")
                                ) {
                                    Text(strings.markAllRead)
                                }
                            }
                        }
                    }

                    if (alerts.isEmpty()) {
                        item {
                            Text(
                                text = strings.noDataYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        items(alerts.size) { index ->
                            val a = alerts[index]
                            Column {
                                Text(a.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(a.message, style = MaterialTheme.typography.bodySmall)
                                Text(
                                    DateTimeUtils.formatDateTime(a.createdAt, language),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAlertsDialog = false }) {
                    Text(strings.close)
                }
            }
        )
    }

    if (showLowStockSheetDialog) {
        AlertDialog(
            onDismissRequest = { showLowStockSheetDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.WarningAmber,
                        contentDescription = strings.inventoryWarningTitle,
                        tint = if (alertSummary.outOfStockCount > 0) ExpenseCoral else DueAmber
                    )
                    Text(
                        text = "${strings.activeThresholdAlertsHeader} (${alertSummary.items.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            text = {
                if (alertSummary.items.isEmpty()) {
                    Text(strings.allStockHealthyMsg)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp)
                    ) {
                        items(alertSummary.items.size) { idx ->
                            val item = alertSummary.items[idx]
                            LowStockThresholdRow(
                                alert = item,
                                onClick = {
                                    showLowStockSheetDialog = false
                                    onNavigateToLowStock()
                                }
                            )
                            if (idx < alertSummary.items.lastIndex) HorizontalDivider()
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLowStockSheetDialog = false
                        onNavigateToLowStock()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.testTag("inspect_alerts_restock_button")
                ) {
                    Text(strings.restockAction)
                }
            },
            dismissButton = {
                Row {
                    TextButton(
                        onClick = {
                            showLowStockSheetDialog = false
                            showThresholdSettingsDialog = true
                        }
                    ) {
                        Text(strings.configureThreshold)
                    }
                    TextButton(onClick = { showLowStockSheetDialog = false }) {
                        Text(strings.close)
                    }
                }
            }
        )
    }

    if (showThresholdSettingsDialog) {
        ThresholdSettingsDialog(
            settings = settings,
            canManageProducts = canManageProducts,
            onSave = { threshold, useGlobal, notifyEnabled, applyAll ->
                onUpdateThresholdSettings(threshold, useGlobal, notifyEnabled, applyAll) { res ->
                    res.onSuccess {
                        Toast.makeText(context, strings.thresholdUpdatedMsg, Toast.LENGTH_SHORT).show()
                        showThresholdSettingsDialog = false
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_SHORT).show()
                    }
                }
            },
            onDismiss = { showThresholdSettingsDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardInventoryWarningBanner(
    summary: InventoryAlertSummary,
    settings: ShopSettingsState,
    onInspectAll: () -> Unit,
    onConfigureThreshold: () -> Unit,
    onRestock: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val isCritical = summary.outOfStockCount > 0
    val accentColor = if (isCritical) ExpenseCoral else DueAmber
    val bgColor = if (isCritical) ExpenseCoralSoft else DueAmberSoft

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("dashboard_inventory_warning_banner")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    color = accentColor,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.WarningAmber,
                            contentDescription = if (isCritical) strings.inventoryCriticalTitle else strings.inventoryWarningTitle,
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isCritical) strings.inventoryCriticalTitle else strings.inventoryWarningTitle,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = NavyInk
                    )
                    Text(
                        text = "${summary.items.size} • ${strings.inventoryWarningSummary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyInk.copy(alpha = 0.85f)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("dashboard_banner_dismiss_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = strings.dismissWarning,
                        tint = NavyInk
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (summary.outOfStockCount > 0) {
                    StatusPill(
                        text = "${strings.outOfStockBadge}: ${summary.outOfStockCount}",
                        color = ExpenseCoral,
                        background = Color.White
                    )
                }
                if (summary.lowStockOnlyCount > 0) {
                    StatusPill(
                        text = "${strings.lowStockBadge}: ${summary.lowStockOnlyCount}",
                        color = DueAmber,
                        background = Color.White
                    )
                }
                if (settings.useGlobalMinStockThreshold) {
                    StatusPill(
                        text = "${strings.defaultMinThresholdLabel}: ≤ ${settings.defaultMinStockThreshold}",
                        color = PrimaryBlue,
                        background = Color.White
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Surface(
                color = Color.White.copy(alpha = 0.82f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    summary.items.take(3).forEachIndexed { idx, alertItem ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onRestock() }
                                .padding(vertical = 2.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = alertItem.product.name,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = NavyInk,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${strings.currentStock}: ${alertItem.product.currentStock} / ${strings.minStockAlert}: ${alertItem.effectiveThreshold}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NavyInk.copy(alpha = 0.72f)
                                )
                            }
                            StatusPill(
                                text = "${alertItem.product.currentStock}/${alertItem.effectiveThreshold}",
                                color = if (alertItem.isOutOfStock) ExpenseCoral else DueAmber,
                                background = if (alertItem.isOutOfStock) ExpenseCoralSoft else DueAmberSoft
                            )
                        }
                        if (idx < minOf(summary.items.lastIndex, 2)) {
                            HorizontalDivider(color = NavyInk.copy(alpha = 0.08f))
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onInspectAll,
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("dashboard_banner_inspect_button")
                ) {
                    Text(
                        text = "${strings.inspectAllAlerts} (${summary.items.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
                OutlinedButton(
                    onClick = onRestock,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, NavyInk.copy(alpha = 0.35f)),
                    modifier = Modifier.testTag("dashboard_banner_restock_button")
                ) {
                    Text(
                        text = strings.restockAction,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = NavyInk
                    )
                }
                OutlinedButton(
                    onClick = onConfigureThreshold,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("dashboard_threshold_settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Tune,
                        contentDescription = strings.configureThreshold,
                        tint = PrimaryBlue,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = strings.configureThreshold,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = PrimaryBlue
                    )
                }
            }
        }
    }
}

@Composable
private fun LowStockThresholdRow(
    alert: LowStockProductAlert,
    onClick: () -> Unit
) {
    val strings = LocalAppStrings.current
    val progress = if (alert.effectiveThreshold > 0) {
        (alert.product.currentStock.coerceAtLeast(0).toFloat() / alert.effectiveThreshold.toFloat())
            .coerceIn(0f, 1f)
    } else 0f
    val pillColor = if (alert.isOutOfStock) ExpenseCoral else DueAmber
    val pillBg = if (alert.isOutOfStock) ExpenseCoralSoft else DueAmberSoft

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(vertical = 8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = alert.product.name,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${strings.minStockAlert}: ${alert.effectiveThreshold} • ${strings.currentStock}: ${alert.product.currentStock}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                text = "${alert.product.currentStock}/${alert.effectiveThreshold}",
                color = pillColor,
                background = pillBg
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        LinearProgressIndicator(
            progress = { progress },
            color = pillColor,
            trackColor = pillBg,
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(RoundedCornerShape(4.dp))
        )
    }
}

@Composable
private fun ThresholdSettingsDialog(
    settings: ShopSettingsState,
    canManageProducts: Boolean,
    onSave: (defaultThreshold: Int, useGlobal: Boolean, notifyEnabled: Boolean, applyToAll: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    var thresholdValue by remember(settings.defaultMinStockThreshold) {
        mutableIntStateOf(settings.defaultMinStockThreshold.coerceAtLeast(1))
    }
    var thresholdText by remember(settings.defaultMinStockThreshold) {
        mutableStateOf(settings.defaultMinStockThreshold.coerceAtLeast(1).toString())
    }
    var useGlobal by remember(settings.useGlobalMinStockThreshold) {
        mutableStateOf(settings.useGlobalMinStockThreshold)
    }
    var notifyEnabled by remember(settings.notifyLowStock) {
        mutableStateOf(settings.notifyLowStock)
    }
    var applyToAll by remember(settings) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Tune, contentDescription = strings.thresholdSettingsTitle, tint = PrimaryBlue)
                Text(strings.thresholdSettingsTitle, fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = strings.thresholdRuleHint,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    IconButton(
                        onClick = {
                            val next = (thresholdValue - 1).coerceAtLeast(1)
                            thresholdValue = next
                            thresholdText = next.toString()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("threshold_decrement_button")
                    ) {
                        Icon(Icons.Default.Remove, contentDescription = strings.stockOut)
                    }
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { input ->
                            val digits = input.filter(Char::isDigit).take(4)
                            thresholdText = digits
                            thresholdValue = (digits.toIntOrNull() ?: 1).coerceIn(1, 9999)
                        },
                        label = { Text(strings.defaultMinThresholdLabel) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("threshold_value_input")
                    )
                    IconButton(
                        onClick = {
                            val next = (thresholdValue + 1).coerceAtMost(9999)
                            thresholdValue = next
                            thresholdText = next.toString()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("threshold_increment_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = strings.stockIn)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.useGlobalThresholdLabel,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = useGlobal,
                        onCheckedChange = { useGlobal = it },
                        modifier = Modifier.testTag("threshold_global_override_switch")
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.enableDashboardStockAlerts,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f).padding(end = 8.dp)
                    )
                    Switch(
                        checked = notifyEnabled,
                        onCheckedChange = { notifyEnabled = it },
                        modifier = Modifier.testTag("threshold_enable_alerts_switch")
                    )
                }

                if (canManageProducts) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { applyToAll = !applyToAll }
                            .padding(vertical = 4.dp)
                    ) {
                        Checkbox(
                            checked = applyToAll,
                            onCheckedChange = { applyToAll = it },
                            modifier = Modifier.testTag("threshold_apply_all_checkbox")
                        )
                        Text(
                            text = strings.applyThresholdToAllLabel,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalVal = (thresholdText.toIntOrNull() ?: thresholdValue).coerceIn(1, 9999)
                    onSave(finalVal, useGlobal, notifyEnabled, applyToAll)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.testTag("threshold_save_button")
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
}

@Composable
private fun QuickActionPill(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(14.dp),
        shadowElevation = 2.dp,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

