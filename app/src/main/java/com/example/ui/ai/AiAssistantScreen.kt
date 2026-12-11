package com.example.ui.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.ai.AiChatMessage
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.TallyPersonEntity
import com.example.domain.models.SyncSummary
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.PrimaryBlueContainer
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.CurrencyFormatter
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import java.util.Calendar

private data class AiHeaderPulse(
    val todaySalesTotal: Double,
    val todayNetProfit: Double,
    val totalCustomerDue: Double,
    val tallyNetReceivable: Double
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiAssistantScreen(
    sales: List<SaleEntity>,
    expenses: List<ExpenseEntity>,
    customers: List<CustomerEntity>,
    tallyPersons: List<TallyPersonEntity>,
    messages: List<AiChatMessage>,
    streamingText: String,
    isGenerating: Boolean,
    errorMessage: String?,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    onAskQuestion: (String) -> Unit,
    onClearChat: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    val pulse = remember(sales, expenses, customers, tallyPersons) {
        val todayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        var todaySales = 0.0
        var todayGross = 0.0
        for (s in sales) {
            if (s.saleDate >= todayStart) {
                todaySales += s.grandTotal
                todayGross += s.grossProfit
            }
        }
        var todayExpenses = 0.0
        for (e in expenses) {
            if (e.expenseDate >= todayStart) {
                todayExpenses += e.amount
            }
        }
        var customerDue = 0.0
        for (c in customers) {
            if (c.isActive && c.totalDue > 0.0) {
                customerDue += c.totalDue
            }
        }
        var tallyReceivable = 0.0
        for (p in tallyPersons) {
            if (p.netBalance > 0.0) {
                tallyReceivable += p.netBalance
            }
        }
        AiHeaderPulse(
            todaySalesTotal = todaySales,
            todayNetProfit = todayGross - todayExpenses,
            totalCustomerDue = customerDue,
            tallyNetReceivable = tallyReceivable
        )
    }

    LaunchedEffect(messages.size, isGenerating) {
        val target = messages.size + if (streamingText.isNotBlank() || isGenerating) 1 else 0
        if (target > 0) {
            listState.animateScrollToItem((target - 1).coerceAtLeast(0))
        }
    }

    LaunchedEffect(streamingText.length) {
        if (isGenerating && streamingText.isNotEmpty()) {
            val target = messages.size + 1
            listState.scrollToItem((target - 1).coerceAtLeast(0))
        }
    }

    val quickPrompts = listOf(
        strings.aiPromptTodaySummary,
        strings.aiPromptDueReport,
        strings.aiPromptLowStock,
        strings.aiPromptProfitExpense
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .imePadding()
    ) {
        MrShopYellowHeader(
            title = strings.businessAiTitle,
            subtitle = strings.businessAiSubtitle,
            isOnline = isOnline,
            syncSummary = syncSummary,
            onBack = onBack,
            onToggleLanguage = onToggleLanguage,
            onSyncClick = onSyncNow
        )

        // Live shop pulse strip
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            StatusPill(
                text = "${strings.salesLabel}: ${CurrencyFormatter.formatBdt(pulse.todaySalesTotal)}",
                color = PrimaryBlue,
                background = PrimaryBlueContainer
            )
            StatusPill(
                text = "${strings.netProfit}: ${CurrencyFormatter.formatBdt(pulse.todayNetProfit)}",
                color = if (pulse.todayNetProfit >= 0) ProfitEmerald else ExpenseCoral,
                background = if (pulse.todayNetProfit >= 0) ProfitEmeraldSoft else ExpenseCoralSoft
            )
            StatusPill(
                text = "${strings.customerDue}: ${CurrencyFormatter.formatBdt(pulse.totalCustomerDue)}",
                color = DueAmber,
                background = DueAmberSoft
            )
            StatusPill(
                text = "${strings.tallyKhataTitle}: ${CurrencyFormatter.formatBdt(pulse.tallyNetReceivable)}",
                color = NavyInk,
                background = PrimaryBlueContainer
            )
            if (messages.isNotEmpty()) {
                TextButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("ai_clear_chat_button")
                ) {
                    Icon(
                        Icons.Default.DeleteSweep,
                        contentDescription = strings.aiClearChat,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.aiClearChat)
                }
            }
        }

        if (!isOnline) {
            Surface(
                color = DueAmberSoft,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(10.dp)
                ) {
                    Icon(
                        Icons.Default.WarningAmber,
                        contentDescription = null,
                        tint = DueAmber,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.aiOfflineWarning,
                        style = MaterialTheme.typography.bodySmall,
                        color = NavyInk
                    )
                }
            }
        }

        LazyColumn(
            state = listState,
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !isGenerating) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = PrimaryBlueContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Default.AutoAwesome,
                                            contentDescription = strings.businessAiTitle,
                                            tint = PrimaryBlue
                                        )
                                    }
                                }
                                Text(
                                    text = strings.businessAiTitle,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = strings.aiEmptyWelcome,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                quickPrompts.forEachIndexed { idx, promptText ->
                                    AssistChip(
                                        onClick = { onAskQuestion(promptText) },
                                        enabled = isOnline && !isGenerating,
                                        label = { Text(promptText, style = MaterialTheme.typography.labelMedium) },
                                        modifier = Modifier.testTag("ai_quick_prompt_$idx")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            items(messages, key = { it.id }) { msg ->
                val isUser = msg.isUser
                Row(
                    horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        color = if (isUser) PrimaryBlue else MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(
                            topStart = 16.dp,
                            topEnd = 16.dp,
                            bottomStart = if (isUser) 16.dp else 4.dp,
                            bottomEnd = if (isUser) 4.dp else 16.dp
                        ),
                        border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(0.92f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isUser) Color.White else MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = DateTimeUtils.formatTime(msg.timestamp, language),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isUser) Color.White.copy(alpha = 0.75f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            if (isGenerating) {
                item(key = "ai_streaming") {
                    Surface(
                        color = MaterialTheme.colorScheme.surface,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PrimaryBlue.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth(0.92f)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = PrimaryBlue
                                )
                                Text(
                                    text = strings.aiThinking,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = PrimaryBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            if (streamingText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = streamingText,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                item(key = "ai_error") {
                    Surface(
                        color = ExpenseCoralSoft,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ExpenseCoral.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_error_banner")
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ExpenseCoral,
                                fontWeight = FontWeight.Medium
                            )
                            val lastUserMsg = messages.lastOrNull { it.isUser }?.text
                            if (!lastUserMsg.isNullOrBlank()) {
                                TextButton(
                                    onClick = { onAskQuestion(lastUserMsg) },
                                    modifier = Modifier.testTag("ai_retry_button")
                                ) {
                                    Text(strings.retry, color = ExpenseCoral, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 3.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text(strings.aiAskPlaceholder) },
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_question_input")
                )
                IconButton(
                    onClick = {
                        val q = inputText.trim()
                        if (q.isNotBlank() && !isGenerating) {
                            inputText = ""
                            onAskQuestion(q)
                        }
                    },
                    enabled = inputText.isNotBlank() && !isGenerating && isOnline,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = PrimaryBlue,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .size(48.dp)
                        .testTag("ai_send_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = strings.aiSend)
                }
            }
        }
    }
}
