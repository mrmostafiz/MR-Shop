package com.example.ui.accounts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.models.SyncSummary
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.OfflineStatusBanner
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
import com.example.utils.LocalAppStrings

enum class AccountsSubScreen {
    HUB,
    STOCK,
    EXPENSES,
    CASH_DUE,
    CUSTOMERS,
    REPORTS,
    AUDIT,
    TALLY_KHATA,
    AI_ASSISTANT
}

@Composable
fun AccountsHubScreen(
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canViewReports: Boolean,
    unreadNotices: Int = 0,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onNoticesClick: (() -> Unit)? = null,
    onOpenSubScreen: (AccountsSubScreen) -> Unit
) {
    val strings = LocalAppStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = strings.accountsTitle,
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

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    HubTile(
                        title = strings.stockTitle,
                        icon = Icons.Default.Inventory2,
                        color = StockCyan,
                        bg = StockCyanSoft,
                        tag = "hub_stock",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.STOCK) }
                    )
                    HubTile(
                        title = strings.expensesTitle,
                        icon = Icons.Default.ReceiptLong,
                        color = ExpenseCoral,
                        bg = ExpenseCoralSoft,
                        tag = "hub_expenses",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.EXPENSES) }
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    HubTile(
                        title = "${strings.cashBookTitle} & ${strings.dueLabel}",
                        icon = Icons.Default.AccountBalanceWallet,
                        color = DueAmber,
                        bg = DueAmberSoft,
                        tag = "hub_cash_due",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.CASH_DUE) }
                    )
                    HubTile(
                        title = "${strings.customersTitle} & ${strings.suppliersTitle}",
                        icon = Icons.Default.People,
                        color = PrimaryBlue,
                        bg = PrimaryBlueContainer,
                        tag = "hub_customers",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.CUSTOMERS) }
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    HubTile(
                        title = strings.tallyKhataTitle,
                        icon = Icons.Default.Book,
                        color = PrimaryBlue,
                        bg = PrimaryBlueContainer,
                        tag = "hub_tally_khata",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.TALLY_KHATA) }
                    )
                    HubTile(
                        title = strings.businessAiTitle,
                        icon = Icons.Default.AutoAwesome,
                        color = ProfitEmerald,
                        bg = ProfitEmeraldSoft,
                        tag = "hub_ai_assistant",
                        modifier = Modifier.weight(1f),
                        onClick = { onOpenSubScreen(AccountsSubScreen.AI_ASSISTANT) }
                    )
                }
            }
            if (canViewReports) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                        HubTile(
                            title = strings.reportsTitle,
                            icon = Icons.Default.Assessment,
                            color = ProfitEmerald,
                            bg = ProfitEmeraldSoft,
                            tag = "hub_reports",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenSubScreen(AccountsSubScreen.REPORTS) }
                        )
                        HubTile(
                            title = strings.auditTitle,
                            icon = Icons.Default.FactCheck,
                            color = PrimaryBlue,
                            bg = PrimaryBlueContainer,
                            tag = "hub_audit",
                            modifier = Modifier.weight(1f),
                            onClick = { onOpenSubScreen(AccountsSubScreen.AUDIT) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HubTile(
    title: String,
    icon: ImageVector,
    color: Color,
    bg: Color,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .clickable { onClick() }
            .testTag(tag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(bg)
            ) {
                Icon(icon, contentDescription = title, tint = color, modifier = Modifier.size(26.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
