package com.example.ui.profile

import android.app.Activity
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LaptopWindows
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.domain.models.AppPermission
import com.example.domain.models.UserRole
import com.example.sync.firebase.DeviceRegistrationCloud
import com.example.sync.firebase.ShopAccessInviteCloud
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
import com.example.utils.AppLanguage
import com.example.utils.DateTimeUtils
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.ShopSettingsState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffAndDeviceManagementDialog(
    settings: ShopSettingsState,
    currentDeviceId: String,
    invites: List<ShopAccessInviteCloud>,
    devices: List<DeviceRegistrationCloud>,
    activity: Activity?,
    onConnectAdminGoogle: (Activity) -> Unit,
    onInviteOrUpdateStaff: (
        staffEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String,
        pin: String,
        onDone: (Result<ShopAccessInviteCloud>) -> Unit
    ) -> Unit,
    onChangeStaffGmail: (
        oldInvite: ShopAccessInviteCloud,
        newEmail: String,
        staffName: String,
        role: UserRole,
        permissions: Set<AppPermission>,
        status: String,
        newPin: String,
        onDone: (Result<ShopAccessInviteCloud>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _, _ -> },
    onUpdateStaffPin: (ShopAccessInviteCloud, String, (Result<Unit>) -> Unit) -> Unit = { _, _, _ -> },
    onRemoveStaff: (ShopAccessInviteCloud, (Result<Unit>) -> Unit) -> Unit,
    onUpdateDeviceStatus: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onRenameDevice: (String, String, (Result<Unit>) -> Unit) -> Unit,
    onRemoveDevice: (String, (Result<Unit>) -> Unit) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val language = LocalAppLanguage.current
    val bn = language == AppLanguage.BANGLA
    val strings = LocalAppStrings.current

    var selectedTab by remember { mutableStateOf(0) }
    var showInviteForm by remember { mutableStateOf(false) }
    var editingInvite by remember { mutableStateOf<ShopAccessInviteCloud?>(null) }
    var pinChangeInvite by remember { mutableStateOf<ShopAccessInviteCloud?>(null) }
    var renamingDevice by remember { mutableStateOf<DeviceRegistrationCloud?>(null) }

    val pendingCount = remember(invites) { invites.count { it.status == "PENDING" } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Devices, contentDescription = null, tint = PrimaryBlue)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (bn) "স্টাফ জিমেইল ও ডিভাইস ম্যানেজমেন্ট" else "Staff Gmail & Device Manager",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().height(480.dp)
            ) {
                if (settings.firebaseUid.isBlank()) {
                    Surface(color = DueAmberSoft, shape = RoundedCornerShape(12.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth().padding(12.dp)
                        ) {
                            Text(
                                text = if (bn) {
                                    "স্টাফদের ব্যক্তিগত জিমেইল অ্যাক্সেস ও ডিভাইস ম্যানেজ করতে আগে অ্যাডমিনের Google অ্যাকাউন্ট কানেক্ট করুন।"
                                } else {
                                    "Connect the Admin Google account first to grant personal Gmail access and manage devices."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NavyInk
                            )
                            if (activity != null) {
                                Button(
                                    onClick = { onConnectAdminGoogle(activity) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(strings.connectFirebase)
                                }
                            }
                        }
                    }
                } else {
                    Surface(color = BrandYellowSoft, shape = RoundedCornerShape(12.dp)) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                        ) {
                            Text(
                                text = "${if (bn) "অ্যাডমিন জিমেইল" else "Admin Gmail"}: ${settings.firebaseConnectedEmail}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = NavyInk
                            )
                            Text(
                                text = "Shop Code: ${settings.shopCode.ifBlank { settings.firebaseUid.take(8).uppercase() }}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlue
                            )
                        }
                    }

                    PrimaryTabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = {
                                Text(
                                    text = if (pendingCount > 0) {
                                        "${if (bn) "স্টাফ অ্যাক্সেস" else "Staff"} ($pendingCount!)"
                                    } else {
                                        if (bn) "স্টাফ অ্যাক্সেস (${invites.size})" else "Staff (${invites.size})"
                                    },
                                    maxLines = 1
                                )
                            }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = {
                                Text(
                                    text = if (bn) "ডিভাইস (${devices.size})" else "Devices (${devices.size})",
                                    maxLines = 1
                                )
                            }
                        )
                    }

                    if (selectedTab == 0) {
                        Button(
                            onClick = {
                                editingInvite = null
                                showInviteForm = true
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.fillMaxWidth().testTag("admin_add_staff_gmail_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (bn) "ম্যানেজার / সেলসম্যান জিমেইল যোগ করুন"
                                else "Grant Access by Personal Gmail"
                            )
                        }

                        if (invites.isEmpty()) {
                            Text(
                                text = if (bn) {
                                    "এখনো কোনো স্টাফ জিমেইল যুক্ত করা হয়নি। উপরের বাটনে ক্লিক করে আপনার ম্যানেজার বা সেলসম্যানের ব্যক্তিগত জিমেইল যুক্ত করুন।"
                                } else {
                                    "No staff Gmail accounts yet. Tap the button above to authorize a Manager or Salesman by Gmail."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(invites, key = { it.id.ifBlank { it.staffEmail } }) { inv ->
                                    val roleEnum = UserRole.fromName(inv.role)
                                    val (stColor, stBg) = when (inv.status) {
                                        "ACTIVE" -> ProfitEmerald to ProfitEmeraldSoft
                                        "PENDING" -> DueAmber to DueAmberSoft
                                        else -> ExpenseCoral to ExpenseCoralSoft
                                    }
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = inv.staffName.ifBlank { inv.staffEmail.substringBefore("@") },
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.bodyMedium
                                                    )
                                                    Text(
                                                        text = inv.staffEmail,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = PrimaryBlue
                                                    )
                                                }
                                                StatusPill(inv.status, stColor, stBg)
                                            }

                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                StatusPill(
                                                    text = roleEnum.displayTitle(language),
                                                    color = PrimaryBlue,
                                                    background = PrimaryBlueContainer
                                                )
                                                if (inv.requestedDeviceName.isNotBlank()) {
                                                    Text(
                                                        text = "${inv.requestedPlatform}: ${inv.requestedDeviceName}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                if (inv.status == "PENDING" || inv.status == "BLOCKED" || inv.status == "REVOKED") {
                                                    Button(
                                                        onClick = {
                                                            val perms = AppPermission.deserialize(inv.permissions, roleEnum)
                                                            onInviteOrUpdateStaff(
                                                                inv.staffEmail,
                                                                inv.staffName,
                                                                roleEnum,
                                                                perms,
                                                                "ACTIVE",
                                                                ""
                                                            ) { res ->
                                                                res.onSuccess {
                                                                    Toast.makeText(
                                                                        context,
                                                                        if (bn) "অ্যাক্সেস অনুমোদিত হয়েছে" else "Access approved",
                                                                        Toast.LENGTH_SHORT
                                                                    ).show()
                                                                }
                                                            }
                                                        },
                                                        colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(if (bn) "Approve" else "Approve", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                } else {
                                                    OutlinedButton(
                                                        onClick = {
                                                            val perms = AppPermission.deserialize(inv.permissions, roleEnum)
                                                            onInviteOrUpdateStaff(
                                                                inv.staffEmail,
                                                                inv.staffName,
                                                                roleEnum,
                                                                perms,
                                                                "BLOCKED",
                                                                ""
                                                            ) {}
                                                        },
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                    ) {
                                                        Icon(Icons.Default.Block, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(14.dp))
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(if (bn) "ব্লক" else "Block", color = ExpenseCoral, style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }

                                                OutlinedButton(
                                                    onClick = { pinChangeInvite = inv },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(Icons.Default.Pin, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text("PIN", style = MaterialTheme.typography.labelSmall)
                                                }

                                                OutlinedButton(
                                                    onClick = {
                                                        editingInvite = inv
                                                        showInviteForm = true
                                                    },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(strings.edit, style = MaterialTheme.typography.labelSmall)
                                                }

                                                IconButton(
                                                    onClick = { onRemoveStaff(inv) {} },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ExpenseCoral, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        if (devices.isEmpty()) {
                            Text(
                                text = if (bn) "এখনো কোনো কানেক্টেড ডিভাইস তালিকাভুক্ত নেই।" else "No registered devices yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(devices, key = { it.deviceId.ifBlank { it.id } }) { dev ->
                                    val isCurrent = dev.deviceId == currentDeviceId
                                    val isBlocked = dev.status in listOf("BLOCKED", "REVOKED")
                                    val (stColor, stBg) = when (dev.status) {
                                        "ACTIVE" -> ProfitEmerald to ProfitEmeraldSoft
                                        "PENDING" -> DueAmber to DueAmberSoft
                                        else -> ExpenseCoral to ExpenseCoralSoft
                                    }
                                    val platformIcon = when (dev.platform.uppercase()) {
                                        "DESKTOP" -> Icons.Default.LaptopWindows
                                        "WEB" -> Icons.Default.Public
                                        else -> Icons.Default.Smartphone
                                    }
                                    Card(
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                                    ) {
                                        Column(
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                            modifier = Modifier.fillMaxWidth().padding(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Icon(platformIcon, contentDescription = dev.platform, tint = PrimaryBlue, modifier = Modifier.size(20.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Column {
                                                        Text(
                                                            text = dev.deviceName + if (isCurrent) (if (bn) " (এই ডিভাইস)" else " (This Device)") else "",
                                                            fontWeight = FontWeight.Bold,
                                                            style = MaterialTheme.typography.bodyMedium
                                                        )
                                                        Text(
                                                            text = "${dev.userEmail.ifBlank { dev.userName }} • ${dev.platform}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = PrimaryBlue
                                                        )
                                                    }
                                                }
                                                StatusPill(dev.status, stColor, stBg)
                                            }

                                            val seenMs = dev.lastActiveAt?.time ?: 0L
                                            Text(
                                                text = "${UserRole.fromName(dev.role).displayTitle(language)} • v${dev.appVersion.ifBlank { "1.9" }} • " +
                                                    if (seenMs > 0L) DateTimeUtils.formatDateTime(seenMs, language) else "-",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )

                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                                OutlinedButton(
                                                    onClick = { renamingDevice = dev },
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                ) {
                                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (bn) "নাম বদলান" else "Rename", style = MaterialTheme.typography.labelSmall)
                                                }

                                                if (!isCurrent) {
                                                    if (isBlocked || dev.status == "PENDING") {
                                                        Button(
                                                            onClick = { onUpdateDeviceStatus(dev.deviceId, "ACTIVE") {} },
                                                            colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                        ) {
                                                            Text(if (bn) "Unblock / চালু" else "Allow", style = MaterialTheme.typography.labelSmall)
                                                        }
                                                    } else {
                                                        OutlinedButton(
                                                            onClick = { onUpdateDeviceStatus(dev.deviceId, "BLOCKED") {} },
                                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                                        ) {
                                                            Icon(Icons.Default.Block, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(14.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(if (bn) "ব্লক" else "Block", color = ExpenseCoral, style = MaterialTheme.typography.labelSmall)
                                                        }
                                                    }

                                                    IconButton(
                                                        onClick = { onRemoveDevice(dev.deviceId) {} },
                                                        modifier = Modifier.size(48.dp)
                                                    ) {
                                                        Icon(Icons.Default.Delete, contentDescription = strings.delete, tint = ExpenseCoral, modifier = Modifier.size(18.dp))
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )

    if (showInviteForm) {
        val existing = editingInvite
        var emailInput by remember(existing) { mutableStateOf(existing?.staffEmail ?: "") }
        var nameInput by remember(existing) { mutableStateOf(existing?.staffName ?: "") }
        var pinInput by remember(existing) { mutableStateOf("") }
        var role by remember(existing) {
            mutableStateOf(
                if (existing?.role == UserRole.MANAGER.name) UserRole.MANAGER else UserRole.SALES_STAFF
            )
        }
        var selectedPerms by remember(existing) {
            mutableStateOf(
                if (existing != null) AppPermission.deserialize(existing.permissions, UserRole.fromName(existing.role))
                else AppPermission.defaultForRole(UserRole.SALES_STAFF)
            )
        }
        var formError by remember { mutableStateOf<String?>(null) }

        val editablePermissions = listOf(
            AppPermission.CREATE_SALES,
            AppPermission.VIEW_ALL_SALES,
            AppPermission.VIEW_PRODUCTS,
            AppPermission.MANAGE_PRODUCTS,
            AppPermission.MANAGE_STOCK,
            AppPermission.MANAGE_CUSTOMERS,
            AppPermission.MANAGE_PAYMENTS,
            AppPermission.MANAGE_EXPENSES,
            AppPermission.VIEW_REPORTS,
            AppPermission.VIEW_PROFIT,
            AppPermission.CHANGE_SETTINGS
        )

        AlertDialog(
            onDismissRequest = { showInviteForm = false },
            title = {
                Text(
                    text = if (existing == null) {
                        if (bn) "ব্যক্তিগত জিমেইলে অ্যাক্সেস দিন" else "Grant Personal Gmail Access"
                    } else {
                        if (bn) "স্টাফ জিমেইল, পিন ও পারমিশন এডিট" else "Edit Staff Gmail, PIN & Role"
                    },
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.verticalScroll(rememberScrollState()).height(380.dp)
                ) {
                    OutlinedTextField(
                        value = emailInput,
                        onValueChange = { emailInput = it; formError = null },
                        label = { Text(if (bn) "স্টাফের ব্যক্তিগত Gmail *" else "Staff Personal Gmail *") },
                        placeholder = { Text("staff@gmail.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("invite_staff_gmail_input")
                    )
                    OutlinedTextField(
                        value = nameInput,
                        onValueChange = { nameInput = it },
                        label = { Text(if (bn) "নাম (ঐচ্ছিক)" else "Full Name (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pinInput,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { pinInput = it; formError = null } },
                        label = { Text(strings.optionalInitialPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("invite_staff_pin_input")
                    )
                    Text(strings.roleLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = role == UserRole.MANAGER,
                            onClick = {
                                role = UserRole.MANAGER
                                selectedPerms = AppPermission.defaultForRole(UserRole.MANAGER)
                            },
                            label = { Text(UserRole.MANAGER.displayTitle(language)) }
                        )
                        FilterChip(
                            selected = role == UserRole.SALES_STAFF,
                            onClick = {
                                role = UserRole.SALES_STAFF
                                selectedPerms = AppPermission.defaultForRole(UserRole.SALES_STAFF)
                            },
                            label = { Text(UserRole.SALES_STAFF.displayTitle(language)) }
                        )
                    }

                    HorizontalDivider()
                    Text(strings.permissionsLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    editablePermissions.forEach { perm ->
                        val checked = perm in selectedPerms
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedPerms = if (isChecked) selectedPerms + perm else selectedPerms - perm
                                }
                            )
                            Text(perm.displayTitle(language), style = MaterialTheme.typography.bodySmall)
                        }
                    }

                    formError?.let { msg ->
                        Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (pinInput.isNotEmpty() && pinInput.length !in 6..8) {
                            formError = strings.pinLengthError
                            return@Button
                        }
                        val targetStatus = existing?.status?.takeIf { it == "BLOCKED" || it == "REVOKED" } ?: "ACTIVE"
                        val normalizedNewEmail = emailInput.trim().lowercase()
                        if (existing != null && normalizedNewEmail != existing.staffEmail.trim().lowercase()) {
                            onChangeStaffGmail(existing, normalizedNewEmail, nameInput, role, selectedPerms, targetStatus, pinInput) { res ->
                                res.onSuccess {
                                    Toast.makeText(
                                        context,
                                        if (bn) "জিমেইল ও অ্যাক্সেস আপডেট হয়েছে" else "Staff Gmail updated",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showInviteForm = false
                                }.onFailure { err ->
                                    formError = err.message ?: "Failed"
                                }
                            }
                        } else {
                            onInviteOrUpdateStaff(emailInput, nameInput, role, selectedPerms, targetStatus, pinInput) { res ->
                                res.onSuccess {
                                    Toast.makeText(
                                        context,
                                        if (bn) "জিমেইল অ্যাক্সেস সংরক্ষিত হয়েছে" else "Staff Gmail access saved",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    showInviteForm = false
                                }.onFailure { err ->
                                    formError = err.message ?: "Failed"
                                }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.testTag("confirm_invite_staff_gmail_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.save)
                }
            },
            dismissButton = {
                TextButton(onClick = { showInviteForm = false }) { Text(strings.cancel) }
            }
        )
    }

    pinChangeInvite?.let { inv ->
        var newStaffPin by remember(inv) { mutableStateOf("") }
        var confirmStaffPin by remember(inv) { mutableStateOf("") }
        var pinErr by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { pinChangeInvite = null },
            title = { Text(strings.directPinChangeTitle, fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${inv.staffName.ifBlank { inv.staffEmail }} (${inv.staffEmail})", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = newStaffPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { newStaffPin = it; pinErr = null } },
                        label = { Text(strings.pinCodeHint) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = confirmStaffPin,
                        onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) { confirmStaffPin = it; pinErr = null } },
                        label = { Text(strings.confirmPinLabel) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    pinErr?.let { msg -> Text(msg, color = ExpenseCoral, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        when {
                            newStaffPin.length !in 6..8 -> pinErr = strings.pinLengthError
                            newStaffPin != confirmStaffPin -> pinErr = strings.pinMismatchError
                            else -> onUpdateStaffPin(inv, newStaffPin) { res ->
                                res.onSuccess {
                                    Toast.makeText(context, "PIN updated", Toast.LENGTH_SHORT).show()
                                    pinChangeInvite = null
                                }.onFailure { err -> pinErr = err.message }
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { pinChangeInvite = null }) { Text(strings.cancel) }
            }
        )
    }

    renamingDevice?.let { dev ->
        var newName by remember(dev) { mutableStateOf(dev.deviceName) }
        AlertDialog(
            onDismissRequest = { renamingDevice = null },
            title = { Text(if (bn) "ডিভাইসের নাম পরিবর্তন" else "Rename Device", fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(if (bn) "ডিভাইসের নাম" else "Device Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onRenameDevice(dev.deviceId, newName) { res ->
                            res.onSuccess { renamingDevice = null }
                        }
                    },
                    enabled = newName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) { Text(strings.save) }
            },
            dismissButton = {
                TextButton(onClick = { renamingDevice = null }) { Text(strings.cancel) }
            }
        )
    }
}
