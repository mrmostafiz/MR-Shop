package com.example.ui.customers

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.entities.CustomerEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.SyncSummary
import com.example.utils.PdfAndExportHelper
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import kotlinx.coroutines.launch

@Composable
fun CustomersSuppliersScreen(
    user: UserEntity,
    customers: List<CustomerEntity>,
    suppliers: List<SupplierEntity>,
    sales: List<SaleEntity>,
    payments: List<PaymentEntity>,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canManageCustomers: Boolean,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableStateOf(0) } // 0 = Customers, 1 = Suppliers
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var editingSupplier by remember { mutableStateOf<SupplierEntity?>(null) }
    var historyCustomer by remember { mutableStateOf<CustomerEntity?>(null) }

    Scaffold(
        floatingActionButton = {
            if (canManageCustomers) {
                FloatingActionButton(
                    onClick = {
                        if (selectedTab == 0) {
                            editingCustomer = CustomerEntity(name = "")
                        } else {
                            editingSupplier = SupplierEntity(name = "")
                        }
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.addCustomer)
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
                title = if (selectedTab == 0) strings.customersTitle else strings.suppliersTitle,
                subtitle = "${customers.size} ${strings.customersTitle} • ${suppliers.size} ${strings.suppliersTitle}",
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
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text(strings.customersTitle) }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text(strings.suppliersTitle) }
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(customers, key = { it.id }) { cust ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { historyCustomer = cust }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        PdfAndExportHelper.localizeInvoiceCustomerName(cust.name, language),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (cust.phone.isNotBlank()) Text(cust.phone, style = MaterialTheme.typography.bodySmall)
                                    if (cust.address.isNotBlank()) Text(cust.address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        StatusPill(
                                            text = "${strings.totalPurchase}: ${CurrencyFormatter.formatBdt(cust.totalPurchase)}",
                                            color = ProfitEmerald,
                                            background = ProfitEmeraldSoft
                                        )
                                        if (cust.totalDue > 0) {
                                            StatusPill(
                                                text = "${strings.totalDue}: ${CurrencyFormatter.formatBdt(cust.totalDue)}",
                                                color = DueAmber,
                                                background = DueAmberSoft
                                            )
                                        }
                                    }
                                }
                                if (canManageCustomers && !cust.isDefault) {
                                    IconButton(onClick = { editingCustomer = cust }) {
                                        Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                    }
                                    IconButton(onClick = {
                                        scope.launch { repository.deleteCustomerSafely(user, cust) }
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ExpenseCoral)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(suppliers, key = { it.id }) { sup ->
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
                                    if (sup.companyName.isNotBlank()) Text(sup.companyName, style = MaterialTheme.typography.bodySmall, color = PrimaryBlue)
                                    if (sup.phone.isNotBlank()) Text(sup.phone, style = MaterialTheme.typography.bodySmall)
                                    Text(
                                        "${strings.totalDue}: ${CurrencyFormatter.formatBdt(sup.totalDue)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (sup.totalDue > 0) ExpenseCoral else ProfitEmerald,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                if (canManageCustomers) {
                                    IconButton(onClick = { editingSupplier = sup }) {
                                        Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    editingCustomer?.let { c ->
        var name by remember { mutableStateOf(c.name) }
        var phone by remember { mutableStateOf(c.phone) }
        var address by remember { mutableStateOf(c.address) }
        AlertDialog(
            onDismissRequest = { editingCustomer = null },
            title = { Text(if (c.id == 0L) strings.addCustomer else strings.editCustomer, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("${strings.customerName} *") }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneNumber) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.address) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.saveCustomer(user, c.copy(name = name.trim(), phone = phone.trim(), address = address.trim()))
                            editingCustomer = null
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingCustomer = null }) { Text(strings.cancel) } }
        )
    }

    editingSupplier?.let { s ->
        var name by remember { mutableStateOf(s.name) }
        var company by remember { mutableStateOf(s.companyName) }
        var phone by remember { mutableStateOf(s.phone) }
        var address by remember { mutableStateOf(s.address) }
        AlertDialog(
            onDismissRequest = { editingSupplier = null },
            title = { Text(strings.addSupplier, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("${strings.supplier} *") }, singleLine = true)
                    OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text(strings.companyName) }, singleLine = true)
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneNumber) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text(strings.address) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            repository.saveSupplier(user, s.copy(name = name.trim(), companyName = company.trim(), phone = phone.trim(), address = address.trim()))
                            editingSupplier = null
                        }
                    },
                    enabled = name.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.save) }
            },
            dismissButton = { TextButton(onClick = { editingSupplier = null }) { Text(strings.cancel) } }
        )
    }

    historyCustomer?.let { cust ->
        val custSales = sales.filter { it.customerId == cust.id }
        val custPayments = payments.filter { it.partyType == "CUSTOMER" && it.partyId == cust.id }
        AlertDialog(
            onDismissRequest = { historyCustomer = null },
            title = { Text("${cust.name} — ${strings.transactionHistory}", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("${strings.totalPurchase}: ${CurrencyFormatter.formatBdt(cust.totalPurchase)}")
                    Text("${strings.totalPaid}: ${CurrencyFormatter.formatBdt(cust.totalPaid)}", color = ProfitEmerald)
                    Text("${strings.totalDue}: ${CurrencyFormatter.formatBdt(cust.totalDue)}", color = DueAmber, fontWeight = FontWeight.Bold)
                    HorizontalDivider()
                    LazyColumn(modifier = Modifier.height(220.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(custSales, key = { "cs_${it.id}" }) { s ->
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Text(s.invoiceNumber, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    Text(DateTimeUtils.formatDate(s.saleDate, language), style = MaterialTheme.typography.labelSmall)
                                }
                                Text(CurrencyFormatter.formatBdt(s.grandTotal), style = MaterialTheme.typography.labelMedium, color = PrimaryBlue)
                            }
                        }
                        items(custPayments.filter { it.referenceType == "DUE_COLLECTION" }, key = { "cp_${it.id}" }) { p ->
                            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                Column {
                                    Text(strings.collectDue, style = MaterialTheme.typography.labelMedium, color = ProfitEmerald)
                                    Text(DateTimeUtils.formatDate(p.paymentDate, language), style = MaterialTheme.typography.labelSmall)
                                }
                                Text("+ ${CurrencyFormatter.formatBdt(p.amount)}", style = MaterialTheme.typography.labelMedium, color = ProfitEmerald)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { historyCustomer = null }) { Text(strings.close) } }
        )
    }
}
