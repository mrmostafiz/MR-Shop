package com.example.ui.dashboard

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.MoneyOff
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entities.AppAlertEntity
import com.example.data.entities.UserEntity
import com.example.domain.models.AppPermission
import com.example.domain.models.DashboardMetrics
import com.example.domain.models.DashboardPeriod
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

@OptIn(ExperimentalMaterial3Api::class)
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
    canViewProfit: Boolean,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    onSelectCustomRange: (Long, Long) -> Unit,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onMarkAlertsRead: () -> Unit,
    onNavigateToPos: () -> Unit,
    onNavigateToScanProduct: () -> Unit,
    onNavigateToAddProduct: () -> Unit,
    onNavigateToExpenses: () -> Unit,
    onNavigateToStock: () -> Unit,
    onNavigateToCustomers: () -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val role = UserRole.fromName(user.role)
    var showDatePicker by remember { mutableStateOf(false) }
    var showAlertsDialog by remember { mutableStateOf(false) }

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
            onToggleLanguage = onToggleLanguage,
            onSyncClick = onSyncNow,
            onAlertsClick = {
                onMarkAlertsRead()
                showAlertsDialog = true
            }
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
                    QuickActionPill(strings.scanBarcode, Icons.Default.QrCodeScanner, NavyInk, onNavigateToScanProduct)
                    QuickActionPill(strings.addProduct, Icons.Default.AddBox, ProfitEmerald, onNavigateToAddProduct)
                    QuickActionPill(strings.addExpense, Icons.Default.ReceiptLong, ExpenseCoral, onNavigateToExpenses)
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
                            Text(
                                text = strings.lowStockProducts,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            StatusPill(
                                text = "${metrics.lowStockProducts.size}",
                                color = if (metrics.lowStockProducts.isEmpty()) ProfitEmerald else ExpenseCoral,
                                background = if (metrics.lowStockProducts.isEmpty()) ProfitEmeraldSoft else ExpenseCoralSoft
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        if (metrics.lowStockProducts.isEmpty()) {
                            Text(
                                text = strings.noDataYet,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            metrics.lowStockProducts.take(6).forEachIndexed { idx, p ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onNavigateToStock() }
                                        .padding(vertical = 6.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = p.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${strings.minStockAlert}: ${p.minStockAlert}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    StatusPill(
                                        text = "${p.currentStock}",
                                        color = if (p.currentStock <= 0) ExpenseCoral else DueAmber,
                                        background = if (p.currentStock <= 0) ExpenseCoralSoft else DueAmberSoft
                                    )
                                }
                                if (idx < minOf(metrics.lowStockProducts.lastIndex, 5)) HorizontalDivider()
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
            title = { Text(strings.notificationsTitle, fontWeight = FontWeight.Bold) },
            text = {
                if (alerts.isEmpty()) {
                    Text(strings.noDataYet)
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.height(300.dp)
                    ) {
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
