package com.example.ui.accounts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.SyncSummary
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.launch

@Composable
fun CashBookAndDueScreen(
    user: UserEntity,
    settings: ShopSettingsState,
    cashBookEntries: List<CashBookEntryEntity>,
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    payments: List<PaymentEntity>,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canManagePayments: Boolean,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Cash Book, 1 = Due, 2 = Payment Ledger
    var showOpeningDialog by remember { mutableStateOf(false) }
    var collectCustomerTarget by remember { mutableStateOf<CustomerEntity?>(null) }
    var paySupplierTarget by remember { mutableStateOf<SupplierEntity?>(null) }

    val cashInTotal = remember(cashBookEntries) { cashBookEntries.filter { it.entryType == "CASH_IN" }.sumOf { it.amount } }
    val cashOutTotal = remember(cashBookEntries) { cashBookEntries.filter { it.entryType == "CASH_OUT" }.sumOf { it.amount } }
    val closingCash = settings.openingCashBalance + cashInTotal - cashOutTotal

    val dueCustomers = remember(customers) { customers.filter { it.totalDue > 0.0 } }
    val dueSuppliers = remember(suppliers) { suppliers.filter { it.totalDue > 0.0 } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        MrShopYellowHeader(
            title = "${strings.cashBookTitle} & ${strings.dueLabel}",
            subtitle = "${strings.closingCash}: ${CurrencyFormatter.formatBdt(closingCash)}",
            isOnline = isOnline,
            syncSummary = syncSummary,
            onBack = onBack,
            onToggleLanguage = onToggleLanguage,
            onSyncClick = onSyncNow
        )

        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            SegmentedButton(
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                shape = SegmentedButtonDefaults.itemShape(0, 3)
            ) { Text(strings.cashBookTitle, maxLines = 1) }
            SegmentedButton(
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                shape = SegmentedButtonDefaults.itemShape(1, 3)
            ) { Text(strings.dueLabel, maxLines = 1) }
            SegmentedButton(
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                shape = SegmentedButtonDefaults.itemShape(2, 3)
            ) { Text(strings.paymentLedger, maxLines = 1) }
        }

        when (selectedTab) {
            0 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMetricCard(
                                title = strings.openingCash,
                                value = CurrencyFormatter.formatBdt(settings.openingCashBalance),
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = PrimaryBlue,
                                accentBg = PrimaryBlueContainer,
                                modifier = Modifier.weight(1f),
                                onClick = { if (canManagePayments) showOpeningDialog = true }
                            )
                            KpiMetricCard(
                                title = strings.closingCash,
                                value = CurrencyFormatter.formatBdt(closingCash),
                                icon = Icons.Default.AccountBalanceWallet,
                                accentColor = ProfitEmerald,
                                accentBg = ProfitEmeraldSoft,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            KpiMetricCard(
                                title = strings.cashIn,
                                value = CurrencyFormatter.formatBdt(cashInTotal),
                                icon = Icons.Default.ArrowDownward,
                                accentColor = ProfitEmerald,
                                accentBg = ProfitEmeraldSoft,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMetricCard(
                                title = strings.cashOut,
                                value = CurrencyFormatter.formatBdt(cashOutTotal),
                                icon = Icons.Default.ArrowUpward,
                                accentColor = ExpenseCoral,
                                accentBg = ExpenseCoralSoft,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (canManagePayments) {
                        item {
                            OutlinedButton(
                                onClick = { showOpeningDialog = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(strings.setOpeningCash)
                            }
                        }
                    }
                    items(cashBookEntries, key = { it.id }) { entry ->
                        val isIn = entry.entryType == "CASH_IN" || entry.entryType == "OPENING"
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
                                    Text(entry.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                                    Text(DateTimeUtils.formatDateTime(entry.entryDate, language), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    text = (if (entry.entryType == "CASH_OUT") "- " else "+ ") + CurrencyFormatter.formatBdt(entry.amount),
                                    color = if (isIn) ProfitEmerald else ExpenseCoral,
                                    background = if (isIn) ProfitEmeraldSoft else ExpenseCoralSoft
                                )
                            }
                        }
                    }
                }
            }
            1 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Text(
                            "${strings.customerDue} (${dueCustomers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(dueCustomers, key = { "c_${it.id}" }) { cust ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(cust.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (cust.phone.isNotBlank()) Text(cust.phone, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.totalDue}: ${CurrencyFormatter.formatBdt(cust.totalDue)}", color = DueAmber, fontWeight = FontWeight.Bold)
                                }
                                if (canManagePayments) {
                                    Button(onClick = { collectCustomerTarget = cust }) {
                                        Text(strings.collectDue)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            "${strings.supplierDue} (${dueSuppliers.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    items(dueSuppliers, key = { "s_${it.id}" }) { sup ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sup.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    if (sup.companyName.isNotBlank()) Text(sup.companyName, style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.totalDue}: ${CurrencyFormatter.formatBdt(sup.totalDue)}", color = ExpenseCoral, fontWeight = FontWeight.Bold)
                                }
                                if (canManagePayments) {
                                    Button(onClick = { paySupplierTarget = sup }) {
                                        Text(strings.payDue)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            2 -> {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(payments, key = { it.id }) { pay ->
                        val isIn = pay.direction == "IN"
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
                                    Text(pay.partyName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    val methodLabel = if (pay.customPaymentMethod.isNotBlank()) pay.customPaymentMethod else PaymentMethodType.fromName(pay.paymentMethod).label(language)
                                    Text("${pay.referenceType} • $methodLabel", style = MaterialTheme.typography.bodySmall, color = PrimaryBlue)
                                    Text(DateTimeUtils.formatDateTime(pay.paymentDate, language), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                StatusPill(
                                    text = (if (isIn) "+ " else "- ") + CurrencyFormatter.formatBdt(pay.amount),
                                    color = if (isIn) ProfitEmerald else ExpenseCoral,
                                    background = if (isIn) ProfitEmeraldSoft else ExpenseCoralSoft
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showOpeningDialog) {
        var amountText by remember { mutableStateOf(settings.openingCashBalance.toString()) }
        AlertDialog(
            onDismissRequest = { showOpeningDialog = false },
            title = { Text(strings.setOpeningCash, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.amount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        scope.launch {
                            repository.setOpeningCashAtomic(user, amt)
                            showOpeningDialog = false
                        }
                    }
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { showOpeningDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    collectCustomerTarget?.let { cust ->
        DuePaymentDialog(
            title = "${strings.collectDue}: ${cust.name}",
            defaultAmount = cust.totalDue,
            onDismiss = { collectCustomerTarget = null },
            onConfirm = { amount, method, customMethod, notes ->
                scope.launch {
                    repository.collectCustomerDueAtomic(user, cust.id, amount, method, customMethod, notes)
                    collectCustomerTarget = null
                }
            }
        )
    }

    paySupplierTarget?.let { sup ->
        DuePaymentDialog(
            title = "${strings.payDue}: ${sup.name}",
            defaultAmount = sup.totalDue,
            onDismiss = { paySupplierTarget = null },
            onConfirm = { amount, method, customMethod, notes ->
                scope.launch {
                    repository.paySupplierDueAtomic(user, sup.id, amount, method, customMethod, notes)
                    paySupplierTarget = null
                }
            }
        )
    }
}

@Composable
private fun DuePaymentDialog(
    title: String,
    defaultAmount: Double,
    onDismiss: () -> Unit,
    onConfirm: (Double, PaymentMethodType, String, String) -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var amountText by remember { mutableStateOf(defaultAmount.toString()) }
    var method by remember { mutableStateOf(PaymentMethodType.CASH) }
    var customMethod by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text(strings.amount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.horizontalScroll(rememberScrollState())
                ) {
                    PaymentMethodType.entries.forEach { m ->
                        FilterChip(
                            selected = method == m,
                            onClick = { method = m },
                            label = { Text(m.label(language)) }
                        )
                    }
                }
                if (method == PaymentMethodType.OTHER) {
                    OutlinedTextField(
                        value = customMethod,
                        onValueChange = { customMethod = it },
                        label = { Text(strings.customPaymentMethodHint) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amt = amountText.toDoubleOrNull() ?: 0.0
                    if (amt > 0) onConfirm(amt, method, customMethod, notes)
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) { Text(strings.confirm) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
