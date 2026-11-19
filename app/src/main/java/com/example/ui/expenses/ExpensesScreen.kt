package com.example.ui.expenses

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.UserEntity
import com.example.data.repository.ShopRepository
import com.example.domain.models.DefaultExpenseCategory
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.SyncSummary
import com.example.ui.components.CategoryBreakdownCard
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.PrimaryBlue
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.ImageCompressionHelper
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import kotlinx.coroutines.launch

@Composable
fun ExpensesScreen(
    user: UserEntity,
    expenses: List<ExpenseEntity>,
    repository: ShopRepository,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canManageExpenses: Boolean,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val scope = rememberCoroutineScope()

    var periodFilter by remember { mutableStateOf("MONTH") } // TODAY, WEEK, MONTH, ALL
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredExpenses = remember(expenses, periodFilter) {
        val now = DateTimeUtils.endOfToday()
        val start = when (periodFilter) {
            "TODAY" -> DateTimeUtils.startOfToday()
            "WEEK" -> DateTimeUtils.daysAgoStart(6)
            "MONTH" -> DateTimeUtils.startOfMonth()
            else -> 0L
        }
        expenses.filter { it.expenseDate in start..now }
    }

    val totalAmount = remember(filteredExpenses) { filteredExpenses.sumOf { it.amount } }
    val categoryBreakdown = remember(filteredExpenses) {
        filteredExpenses
            .groupBy { it.category }
            .map { (cat, list) -> cat to list.sumOf { it.amount } }
            .sortedByDescending { it.second }
    }

    Scaffold(
        floatingActionButton = {
            if (canManageExpenses) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White
                ) {
                    Icon(Icons.Default.Add, contentDescription = strings.addExpense)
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
                title = strings.expensesTitle,
                subtitle = "${strings.expensesLabel}: ${CurrencyFormatter.formatBdt(totalAmount)}",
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
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        listOf(
                            "TODAY" to strings.filterToday,
                            "WEEK" to strings.filterLast7Days,
                            "MONTH" to strings.filterThisMonth,
                            "ALL" to strings.allCategories
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = periodFilter == key,
                                onClick = { periodFilter = key },
                                label = { Text(label) }
                            )
                        }
                    }
                }

                item {
                    CategoryBreakdownCard(
                        title = strings.expenseBreakdown,
                        items = categoryBreakdown
                    )
                }

                items(filteredExpenses, key = { it.id }) { exp ->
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
                            if (exp.receiptImageUri.isNotBlank()) {
                                AsyncImage(
                                    model = exp.receiptImageUri,
                                    contentDescription = exp.title,
                                    modifier = Modifier.size(44.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(exp.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("${exp.category} • ${DateTimeUtils.formatDate(exp.expenseDate, language)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (exp.description.isNotBlank()) {
                                    Text(exp.description, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Text(
                                text = CurrencyFormatter.formatBdt(exp.amount),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = ExpenseCoral
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var title by remember { mutableStateOf("") }
        var selectedCategory by remember { mutableStateOf(DefaultExpenseCategory.SHOP_RENT.label(language)) }
        var isCustomCategory by remember { mutableStateOf(false) }
        var customCategoryText by remember { mutableStateOf("") }
        var amountText by remember { mutableStateOf("") }
        var paymentMethod by remember { mutableStateOf(PaymentMethodType.CASH) }
        var customPayment by remember { mutableStateOf("") }
        var description by remember { mutableStateOf("") }
        var receiptUri by remember { mutableStateOf("") }

        val receiptPicker = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri: Uri? ->
            if (uri != null) {
                scope.launch {
                    ImageCompressionHelper.compressAndStoreImage(
                        context = context,
                        sourceUri = uri,
                        subDir = "receipt_media",
                        maxDimensionPx = 900,
                        jpegQuality = 75
                    ).onSuccess { compressed ->
                        receiptUri = compressed
                    }.onFailure {
                        receiptUri = uri.toString()
                    }
                }
            }
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(strings.addExpense, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("${strings.expenseTitleField} *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(strings.expenseCategory, style = MaterialTheme.typography.labelMedium)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        DefaultExpenseCategory.entries.forEach { cat ->
                            val lbl = cat.label(language)
                            FilterChip(
                                selected = !isCustomCategory && selectedCategory == lbl,
                                onClick = {
                                    isCustomCategory = false
                                    selectedCategory = lbl
                                },
                                label = { Text(lbl) }
                            )
                        }
                        FilterChip(
                            selected = isCustomCategory,
                            onClick = { isCustomCategory = true },
                            label = { Text(strings.customCategory) }
                        )
                    }
                    if (isCustomCategory) {
                        OutlinedTextField(
                            value = customCategoryText,
                            onValueChange = { customCategoryText = it },
                            label = { Text(strings.customCategory) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("${strings.amount} *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        PaymentMethodType.entries.forEach { method ->
                            FilterChip(
                                selected = paymentMethod == method,
                                onClick = { paymentMethod = method },
                                label = { Text(method.label(language)) }
                            )
                        }
                    }
                    if (paymentMethod == PaymentMethodType.OTHER) {
                        OutlinedTextField(
                            value = customPayment,
                            onValueChange = { customPayment = it },
                            label = { Text(strings.customPaymentMethodHint) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text(strings.description) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            receiptPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Image, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.receiptImage)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val amt = amountText.toDoubleOrNull() ?: 0.0
                        val finalCat = if (isCustomCategory && customCategoryText.isNotBlank()) customCategoryText else selectedCategory
                        scope.launch {
                            repository.saveExpenseAtomic(
                                actor = user,
                                title = title,
                                category = finalCat,
                                amount = amt,
                                expenseDate = System.currentTimeMillis(),
                                paymentMethod = paymentMethod,
                                customPaymentMethod = customPayment,
                                description = description,
                                receiptImageUri = receiptUri
                            )
                            showAddDialog = false
                        }
                    },
                    enabled = title.isNotBlank() && (amountText.toDoubleOrNull() ?: 0.0) > 0.0,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text(strings.cancel) }
            }
        )
    }
}
