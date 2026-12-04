package com.example.ui.accounts

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.domain.models.SyncSummary
import com.example.ui.components.MrShopYellowHeader
import com.example.ui.components.OfflineStatusBanner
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
import kotlin.math.abs

@Composable
fun TallyKhataScreen(
    persons: List<TallyPersonEntity>,
    entries: List<TallyEntryEntity>,
    isOnline: Boolean,
    syncSummary: SyncSummary,
    canEdit: Boolean,
    onToggleLanguage: () -> Unit,
    onSyncNow: () -> Unit,
    onSavePerson: (existingUuid: String?, name: String, phone: String, notes: String, onDone: (Result<TallyPersonEntity>) -> Unit) -> Unit,
    onDeletePerson: (personUuid: String, onDone: (Result<Unit>) -> Unit) -> Unit,
    onAddEntry: (personUuid: String, entryType: String, amount: Double, purpose: String, notes: String, entryDate: Long, onDone: (Result<TallyEntryEntity>) -> Unit) -> Unit,
    onDeleteEntry: (entry: TallyEntryEntity, onDone: (Result<Unit>) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    val context = LocalContext.current

    var selectedPersonUuid by rememberSaveable { mutableStateOf<String?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var showPersonDialog by remember { mutableStateOf(false) }
    var editingPerson by remember { mutableStateOf<TallyPersonEntity?>(null) }
    var confirmDeletePerson by remember { mutableStateOf<TallyPersonEntity?>(null) }
    var entryDialogType by remember { mutableStateOf<String?>(null) }
    var confirmDeleteEntry by remember { mutableStateOf<TallyEntryEntity?>(null) }

    val selectedPerson = remember(persons, selectedPersonUuid) {
        selectedPersonUuid?.let { uuid -> persons.firstOrNull { it.uuid == uuid } }
    }

    BackHandler {
        if (selectedPerson != null) {
            selectedPersonUuid = null
        } else {
            onBack()
        }
    }

    val totalReceivable = remember(persons) {
        persons.filter { it.netBalance > 0.0 }.sumOf { it.netBalance }
    }
    val totalAdvance = remember(persons) {
        persons.filter { it.netBalance < 0.0 }.sumOf { -it.netBalance }
    }
    val filteredPersons = remember(persons, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isBlank()) persons
        else persons.filter {
            it.name.lowercase().contains(q) || it.phone.lowercase().contains(q)
        }
    }

    val personEntriesWithBalance = remember(entries, selectedPerson?.uuid) {
        val uuid = selectedPerson?.uuid ?: return@remember emptyList()
        val chronological = entries
            .filter { it.personUuid == uuid }
            .sortedWith(compareBy<TallyEntryEntity> { it.entryDate }.thenBy { it.id })
        var running = 0.0
        val mapped = chronological.map { entry ->
            running += if (entry.entryType == "GIVEN") entry.amount else -entry.amount
            entry to running
        }
        mapped.reversed()
    }

    Scaffold(
        floatingActionButton = {
            if (canEdit) {
                FloatingActionButton(
                    onClick = {
                        if (selectedPerson == null) {
                            editingPerson = null
                            showPersonDialog = true
                        } else {
                            entryDialogType = "GIVEN"
                        }
                    },
                    containerColor = PrimaryBlue,
                    contentColor = Color.White,
                    modifier = Modifier.testTag(
                        if (selectedPerson == null) "tally_add_person_fab" else "tally_add_entry_fab"
                    )
                ) {
                    Icon(
                        imageVector = if (selectedPerson == null) Icons.Default.PersonAdd else Icons.Default.Add,
                        contentDescription = if (selectedPerson == null) strings.addTallyPerson else strings.addTallyEntry
                    )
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
                title = selectedPerson?.name ?: strings.tallyKhataTitle,
                subtitle = if (selectedPerson != null) {
                    selectedPerson.phone.ifBlank { strings.tallyKhataSubtitle }
                } else {
                    strings.tallyKhataSubtitle
                },
                isOnline = isOnline,
                syncSummary = syncSummary,
                onBack = {
                    if (selectedPerson != null) {
                        selectedPersonUuid = null
                    } else {
                        onBack()
                    }
                },
                onToggleLanguage = onToggleLanguage,
                onSyncClick = onSyncNow
            )

            OfflineStatusBanner(
                isOnline = isOnline,
                pendingCount = syncSummary.pendingCount,
                failedCount = syncSummary.failedCount,
                onRetrySync = onSyncNow
            )

            if (selectedPerson == null) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            TallySummaryTile(
                                title = strings.totalReceivableLabel,
                                value = CurrencyFormatter.formatBdt(totalReceivable),
                                accent = ExpenseCoral,
                                bg = ExpenseCoralSoft,
                                modifier = Modifier.weight(1f)
                            )
                            TallySummaryTile(
                                title = strings.totalPayableAdvanceLabel,
                                value = CurrencyFormatter.formatBdt(totalAdvance),
                                accent = ProfitEmerald,
                                bg = ProfitEmeraldSoft,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text(strings.tallySearchHint) },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tally_search_input")
                        )
                    }

                    if (filteredPersons.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Book,
                                        contentDescription = null,
                                        tint = PrimaryBlue,
                                        modifier = Modifier.size(40.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text(
                                        text = strings.tallyNoPersonsMsg,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else {
                        items(filteredPersons, key = { it.uuid }) { person ->
                            val isReceivable = person.netBalance > 0.0
                            val isAdvance = person.netBalance < 0.0
                            val badgeColor = when {
                                isReceivable -> ExpenseCoral
                                isAdvance -> ProfitEmerald
                                else -> PrimaryBlue
                            }
                            val badgeBg = when {
                                isReceivable -> ExpenseCoralSoft
                                isAdvance -> ProfitEmeraldSoft
                                else -> PrimaryBlueContainer
                            }
                            val badgeText = when {
                                isReceivable -> strings.receivableBadge
                                isAdvance -> strings.advanceBadge
                                else -> strings.settledBadge
                            }

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { selectedPersonUuid = person.uuid }
                                    .testTag("tally_person_card_${person.uuid}")
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp)
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = person.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (person.phone.isNotBlank()) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Phone,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Text(
                                                    text = person.phone,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "${DateTimeUtils.formatDate(person.lastEntryAt, language)} • ${DateTimeUtils.formatTime(person.lastEntryAt, language)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = CurrencyFormatter.formatBdt(abs(person.netBalance)),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = badgeColor
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        StatusPill(text = badgeText, color = badgeColor, background = badgeBg)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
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
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = selectedPerson.name,
                                            style = MaterialTheme.typography.titleLarge,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (selectedPerson.notes.isNotBlank()) {
                                            Text(
                                                text = selectedPerson.notes,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    if (canEdit) {
                                        Row {
                                            IconButton(
                                                onClick = {
                                                    editingPerson = selectedPerson
                                                    showPersonDialog = true
                                                },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("tally_edit_person_button")
                                            ) {
                                                Icon(Icons.Default.Edit, contentDescription = strings.edit)
                                            }
                                            IconButton(
                                                onClick = { confirmDeletePerson = selectedPerson },
                                                modifier = Modifier
                                                    .minimumInteractiveComponentSize()
                                                    .testTag("tally_delete_person_button")
                                            ) {
                                                Icon(
                                                    Icons.Default.Delete,
                                                    contentDescription = strings.delete,
                                                    tint = ExpenseCoral
                                                )
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))
                                HorizontalDivider()
                                Spacer(modifier = Modifier.height(10.dp))

                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(strings.totalGivenLabel, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            text = CurrencyFormatter.formatBdt(selectedPerson.totalGiven),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ExpenseCoral
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(strings.totalReceivedLabel, style = MaterialTheme.typography.labelSmall)
                                        Text(
                                            text = CurrencyFormatter.formatBdt(selectedPerson.totalReceived),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = ProfitEmerald
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                        Text(strings.netBalanceLabel, style = MaterialTheme.typography.labelSmall)
                                        val netColor = when {
                                            selectedPerson.netBalance > 0 -> ExpenseCoral
                                            selectedPerson.netBalance < 0 -> ProfitEmerald
                                            else -> PrimaryBlue
                                        }
                                        Text(
                                            text = CurrencyFormatter.formatBdt(abs(selectedPerson.netBalance)),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = netColor
                                        )
                                    }
                                }

                                if (canEdit) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = { entryDialogType = "GIVEN" },
                                            colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("tally_give_btn")
                                        ) {
                                            Icon(
                                                Icons.Default.ArrowUpward,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.giveCreditLabel)
                                        }
                                        Button(
                                            onClick = { entryDialogType = "RECEIVED" },
                                            colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("tally_receive_btn")
                                        ) {
                                            Icon(
                                                Icons.Default.ArrowDownward,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(strings.receivePaymentLabel)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "${strings.transactionHistory} (${personEntriesWithBalance.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (personEntriesWithBalance.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = strings.tallyNoEntriesMsg,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(20.dp)
                                )
                            }
                        }
                    } else {
                        items(personEntriesWithBalance, key = { it.first.uuid }) { (entry, runningBalance) ->
                            val isGiven = entry.entryType == "GIVEN"
                            val accentColor = if (isGiven) ExpenseCoral else ProfitEmerald
                            val softBg = if (isGiven) ExpenseCoralSoft else ProfitEmeraldSoft
                            val dateStr = DateTimeUtils.formatDate(entry.entryDate, language)
                            val timeStr = DateTimeUtils.formatTime(entry.entryDate, language)

                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("tally_entry_card_${entry.uuid}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        StatusPill(
                                            text = if (isGiven) strings.giveCreditLabel else strings.receivePaymentLabel,
                                            color = accentColor,
                                            background = softBg
                                        )
                                        Text(
                                            text = "${if (isGiven) "+" else "-"}${CurrencyFormatter.formatBdt(entry.amount)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = accentColor
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    // Purpose / Reason (কি পারপাসে বাকি বা জমা)
                                    Text(
                                        text = "${strings.entryPurposeLabel}: ${entry.purpose.ifBlank { "-" }}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (entry.notes.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = "${strings.notes}: ${entry.notes}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))
                                    HorizontalDivider()
                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Exact Date & Time + Running Balance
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
                                            Icon(
                                                imageVector = Icons.Default.CalendarToday,
                                                contentDescription = strings.entryDateLabel,
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = dateStr,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Icon(
                                                imageVector = Icons.Default.AccessTime,
                                                contentDescription = strings.entryTimeLabel,
                                                tint = PrimaryBlue,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = timeStr,
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                text = "${strings.netBalanceLabel}: ${CurrencyFormatter.formatBdt(abs(runningBalance))}",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = if (runningBalance > 0) ExpenseCoral else if (runningBalance < 0) ProfitEmerald else PrimaryBlue
                                            )
                                            if (canEdit) {
                                                IconButton(
                                                    onClick = { confirmDeleteEntry = entry },
                                                    modifier = Modifier
                                                        .minimumInteractiveComponentSize()
                                                        .testTag("tally_delete_entry_${entry.uuid}")
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Delete,
                                                        contentDescription = strings.delete,
                                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showPersonDialog) {
        TallyPersonDialog(
            initial = editingPerson,
            onDismiss = { showPersonDialog = false },
            onSave = { name, phone, notes ->
                onSavePerson(editingPerson?.uuid, name, phone, notes) { res ->
                    res.onSuccess { saved ->
                        showPersonDialog = false
                        selectedPersonUuid = saved.uuid
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    val dialogType = entryDialogType
    if (dialogType != null && selectedPerson != null) {
        TallyEntryDialog(
            personName = selectedPerson.name,
            initialType = dialogType,
            onDismiss = { entryDialogType = null },
            onSave = { type, amount, purpose, notes, entryDate ->
                onAddEntry(selectedPerson.uuid, type, amount, purpose, notes, entryDate) { res ->
                    res.onSuccess {
                        entryDialogType = null
                    }.onFailure { err ->
                        Toast.makeText(context, err.message ?: "Error", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
    }

    if (confirmDeletePerson != null) {
        val target = confirmDeletePerson!!
        AlertDialog(
            onDismissRequest = { confirmDeletePerson = null },
            title = { Text(target.name, fontWeight = FontWeight.Bold) },
            text = { Text(strings.deletePersonConfirmMsg) },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePerson(target.uuid) { res ->
                            res.onSuccess {
                                confirmDeletePerson = null
                                selectedPersonUuid = null
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePerson = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    if (confirmDeleteEntry != null) {
        val target = confirmDeleteEntry!!
        AlertDialog(
            onDismissRequest = { confirmDeleteEntry = null },
            title = { Text(strings.delete, fontWeight = FontWeight.Bold) },
            text = {
                Text("${target.purpose.ifBlank { target.personName }} — ${CurrencyFormatter.formatBdt(target.amount)}")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteEntry(target) { confirmDeleteEntry = null }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ExpenseCoral)
                ) {
                    Text(strings.delete)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteEntry = null }) {
                    Text(strings.cancel)
                }
            }
        )
    }
}

@Composable
private fun TallySummaryTile(
    title: String,
    value: String,
    accent: Color,
    bg: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelMedium,
                color = accent,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent
            )
        }
    }
}

@Composable
private fun TallyPersonDialog(
    initial: TallyPersonEntity?,
    onDismiss: () -> Unit,
    onSave: (name: String, phone: String, notes: String) -> Unit
) {
    val strings = LocalAppStrings.current
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (initial == null) strings.addTallyPerson else strings.editTallyPerson,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        errorMsg = null
                    },
                    label = { Text(strings.tallyPersonNameHint) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tally_person_name_input")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text(strings.phoneNumber) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(errorMsg!!, color = ExpenseCoral, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) {
                        errorMsg = strings.tallyPersonNameHint
                    } else {
                        onSave(name, phone, notes)
                    }
                },
                modifier = Modifier.testTag("tally_person_save_button")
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
private fun TallyEntryDialog(
    personName: String,
    initialType: String,
    onDismiss: () -> Unit,
    onSave: (type: String, amount: Double, purpose: String, notes: String, entryDate: Long) -> Unit
) {
    val strings = LocalAppStrings.current
    val language = LocalAppLanguage.current
    var entryType by remember { mutableStateOf(initialType) }
    var amountText by remember { mutableStateOf("") }
    var purpose by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    val stampMs = remember { System.currentTimeMillis() }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("$personName — ${strings.addTallyEntry}", fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    FilterChip(
                        selected = entryType == "GIVEN",
                        onClick = { entryType = "GIVEN" },
                        label = { Text(strings.giveCreditLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ExpenseCoral,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = entryType == "RECEIVED",
                        onClick = { entryType = "RECEIVED" },
                        label = { Text(strings.receivePaymentLabel) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ProfitEmerald,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = {
                        amountText = it
                        errorMsg = null
                    },
                    label = { Text(strings.amount) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tally_entry_amount_input")
                )

                OutlinedTextField(
                    value = purpose,
                    onValueChange = {
                        purpose = it
                        errorMsg = null
                    },
                    label = { Text(strings.entryPurposeLabel) },
                    placeholder = { Text(strings.entryPurposeHint) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tally_entry_purpose_input")
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text(strings.notes) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Surface(
                    color = PrimaryBlueContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Icon(
                            Icons.Default.AccessTime,
                            contentDescription = null,
                            tint = PrimaryBlue,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "${strings.entryDateLabel} ও ${strings.entryTimeLabel}: ${DateTimeUtils.formatDate(stampMs, language)}, ${DateTimeUtils.formatTime(stampMs, language)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = PrimaryBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (errorMsg != null) {
                    Text(errorMsg!!, color = ExpenseCoral, style = MaterialTheme.typography.labelSmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amount = amountText.trim().toDoubleOrNull() ?: 0.0
                    if (amount <= 0.0) {
                        errorMsg = strings.amount
                    } else if (purpose.isBlank()) {
                        errorMsg = strings.entryPurposeRequiredMsg
                    } else {
                        onSave(entryType, amount, purpose, notes, stampMs)
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (entryType == "GIVEN") ExpenseCoral else ProfitEmerald
                ),
                modifier = Modifier.testTag("tally_entry_save_button")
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
