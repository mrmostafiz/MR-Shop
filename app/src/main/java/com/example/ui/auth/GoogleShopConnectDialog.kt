package com.example.ui.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Store
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.domain.models.UserRole
import com.example.sync.firebase.ShopProfileIndexCloud
import com.example.ui.GoogleShopSetupUiState
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.DueAmber
import com.example.ui.theme.DueAmberSoft
import com.example.ui.theme.ExpenseCoral
import com.example.ui.theme.ExpenseCoralSoft
import com.example.ui.theme.NavyInk
import com.example.ui.theme.PrimaryBlue
import com.example.ui.theme.ProfitEmerald
import com.example.ui.theme.ProfitEmeraldSoft
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage

@Composable
fun GoogleShopConnectDialog(
    state: GoogleShopSetupUiState,
    isLoading: Boolean,
    isLookupLoading: Boolean,
    onLookupShop: (String) -> Unit,
    onSendJoinRequest: (ShopProfileIndexCloud, UserRole) -> Unit,
    onStartOwnShop: () -> Unit,
    onRefreshStatus: () -> Unit,
    onCancelPendingAndSignOut: () -> Unit,
    onSignOut: () -> Unit
) {
    val bn = LocalAppLanguage.current == AppLanguage.BANGLA

    when (state) {
        is GoogleShopSetupUiState.ChooseMode -> {
            var shopQuery by remember { mutableStateOf("") }
            var selectedRole by remember { mutableStateOf(UserRole.SALES_STAFF) }

            AlertDialog(
                onDismissRequest = { /* User explicitly picks Connect / Start Own / Sign out */ },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Store, contentDescription = null, tint = PrimaryBlue)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (bn) "দোকান সংযোগ সেটআপ" else "Connect Your Shop",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                text = {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.verticalScroll(rememberScrollState())
                    ) {
                        Surface(color = BrandYellowSoft, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = if (bn) {
                                    "জিমেইল: ${state.email}\nআপনার এই জিমেইলে এখনো কোনো দোকানের অনুমোদন নেই।"
                                } else {
                                    "Signed in as: ${state.email}\nThis Gmail is not linked to any shop yet."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NavyInk,
                                modifier = Modifier.padding(10.dp)
                            )
                        }

                        Text(
                            text = if (bn) {
                                "১. ম্যানেজার / সেলসম্যান হিসেবে অ্যাডমিনের দোকানে যুক্ত হন"
                            } else {
                                "1. Connect to Admin's Shop (Manager / Salesman)"
                            },
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = selectedRole == UserRole.MANAGER,
                                onClick = { selectedRole = UserRole.MANAGER },
                                label = { Text(if (bn) "ম্যানেজার" else "Manager") }
                            )
                            FilterChip(
                                selected = selectedRole == UserRole.SALES_STAFF,
                                onClick = { selectedRole = UserRole.SALES_STAFF },
                                label = { Text(if (bn) "সেলসম্যান" else "Salesman") }
                            )
                        }

                        OutlinedTextField(
                            value = shopQuery,
                            onValueChange = { shopQuery = it },
                            label = {
                                Text(
                                    if (bn) "অ্যাডমিনের জিমেইল বা Shop Code লিখুন"
                                    else "Enter Admin Gmail or Shop Code"
                                )
                            },
                            placeholder = { Text("admin@gmail.com / A1B2C3D4") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("staff_lookup_shop_input")
                        )

                        Button(
                            onClick = { onLookupShop(shopQuery) },
                            enabled = shopQuery.isNotBlank() && !isLookupLoading && !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("staff_lookup_shop_button")
                        ) {
                            if (isLookupLoading) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (bn) "দোকান খুঁজুন" else "Find Admin Shop")
                        }

                        state.lookedUpShop?.let { shop ->
                            Surface(color = ProfitEmeraldSoft, shape = RoundedCornerShape(10.dp)) {
                                Column(
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxWidth().padding(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = ProfitEmerald, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(shop.shopName, fontWeight = FontWeight.Bold, color = NavyInk)
                                    }
                                    Text(
                                        text = "${shop.ownerEmail} (${shop.shopCode})",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = NavyInk.copy(alpha = 0.8f)
                                    )
                                    Button(
                                        onClick = { onSendJoinRequest(shop, selectedRole) },
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.buttonColors(containerColor = ProfitEmerald),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("send_staff_join_request_button")
                                    ) {
                                        Text(
                                            if (bn) "অ্যাডমিন অনুমোদনের অনুরোধ পাঠান"
                                            else "Send Join Request to Admin"
                                        )
                                    }
                                }
                            }
                        }

                        if (state.lookupMessage == "NOT_FOUND") {
                            Text(
                                text = if (bn) {
                                    "এই জিমেইল বা কোডে কোনো অ্যাডমিন দোকান পাওয়া যায়নি। অ্যাডমিনের অ্যাপ থেকে আগে একবার Google সাইন ইন করা থাকতে হবে বা সরাসরি অ্যাডমিনের কাছ থেকে অ্যাক্সেস নিন।"
                                } else {
                                    "No Admin shop found for this Gmail or Shop Code. Ask the Admin to connect Google once or pre-authorize your Gmail directly."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = ExpenseCoral
                            )
                        } else if (!state.lookupMessage.isNullOrBlank()) {
                            Text(
                                text = state.lookupMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = ExpenseCoral
                            )
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

                        Text(
                            text = if (bn) "২. অথবা নিজের নতুন দোকান চালু করুন" else "2. Or Open Your Own Shop (Owner Admin)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                        OutlinedButton(
                            onClick = onStartOwnShop,
                            enabled = !isLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("start_own_admin_shop_button")
                        ) {
                            Icon(Icons.Default.AdminPanelSettings, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (bn) "মালিক (Admin) হিসেবে নতুন দোকান শুরু করুন" else "Start Own Shop as Owner Admin")
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = onSignOut) {
                        Text(if (bn) "অন্য জিমেইল / বাতিল" else "Switch Gmail / Cancel", color = ExpenseCoral)
                    }
                }
            )
        }

        is GoogleShopSetupUiState.PendingApproval -> {
            AlertDialog(
                onDismissRequest = { /* Waiting approval */ },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.HourglassTop, contentDescription = null, tint = DueAmber)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (bn) "অ্যাডমিন অনুমোদনের অপেক্ষায়" else "Waiting for Admin Approval",
                            fontWeight = FontWeight.Bold
                        )
                    }
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = DueAmberSoft, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = if (bn) {
                                    "দোকান: ${state.invite.shopName}\nঅ্যাডমিন: ${state.invite.ownerEmail}\nআপনার জিমেইল: ${state.invite.staffEmail}\n\nঅ্যাডমিন অ্যাপের 'স্টাফ ও ডিভাইস ম্যানেজমেন্ট' থেকে Approve করলে এই ডিভাইসটি সাথে সাথে যুক্ত হয়ে যাবে।"
                                } else {
                                    "Shop: ${state.invite.shopName}\nAdmin: ${state.invite.ownerEmail}\nYour Gmail: ${state.invite.staffEmail}\n\nOnce the Admin taps Approve in Staff & Device Management, this device connects automatically."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NavyInk,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        if (isLoading) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (bn) "যাচাই করা হচ্ছে..." else "Checking...")
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = onRefreshStatus,
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        modifier = Modifier.testTag("pending_refresh_status_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (bn) "পুনরায় চেক" else "Check Now")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onCancelPendingAndSignOut) {
                        Text(if (bn) "অনুরোধ বাতিল ও লগ আউট" else "Cancel & Sign Out", color = ExpenseCoral)
                    }
                }
            )
        }

        is GoogleShopSetupUiState.BlockedOrRevoked -> {
            AlertDialog(
                onDismissRequest = { /* Blocked */ },
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Block, contentDescription = null, tint = ExpenseCoral)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (bn) "অ্যাক্সেস স্থগিত বা ব্লক করা হয়েছে" else "Access Blocked or Revoked",
                            fontWeight = FontWeight.Bold,
                            color = ExpenseCoral
                        )
                    }
                },
                text = {
                    Surface(color = ExpenseCoralSoft, shape = RoundedCornerShape(10.dp)) {
                        Text(
                            text = if (bn) {
                                "অ্যাডমিন এই ডিভাইস অথবা জিমেইল অ্যাকাউন্টের অ্যাক্সেস বন্ধ করেছেন (${state.status})।\n\nকারণ: ${state.reason}"
                            } else {
                                "The shop Admin has blocked or revoked access for this account or device (${state.status}).\n\nDetails: ${state.reason}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = NavyInk,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(onClick = onRefreshStatus, colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)) {
                        Text(if (bn) "পুনরায় চেক" else "Check Again")
                    }
                },
                dismissButton = {
                    TextButton(onClick = onSignOut) {
                        Text(if (bn) "সাইন আউট" else "Sign Out", color = ExpenseCoral)
                    }
                }
            )
        }
    }
}

@Composable
fun CloudAccessBlockedOverlay(
    status: String,
    ownerEmail: String,
    onRetryCheck: () -> Unit,
    onSignOut: () -> Unit
) {
    val bn = LocalAppLanguage.current == AppLanguage.BANGLA
    BackHandler { /* Consume back navigation when blocked */ }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.98f))
            .padding(24.dp)
    ) {
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 440.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                Surface(
                    color = ExpenseCoralSoft,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.size(64.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = null,
                            tint = ExpenseCoral,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }
                Text(
                    text = if (bn) "ডিভাইস বা অ্যাক্সেস ব্লক করা হয়েছে" else "Device / Account Access Blocked",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = ExpenseCoral,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (bn) {
                        "অ্যাডমিন (${ownerEmail.ifBlank { "Shop Admin" }}) এই ডিভাইস বা আপনার অ্যাকাউন্টের অ্যাক্সেস $status করেছেন। নিরাপদ রাখতে সিঙ্ক ও ব্যবহার স্থগিত করা হয়েছে।"
                    } else {
                        "The shop Admin (${ownerEmail.ifBlank { "Shop Admin" }}) has set your device or staff access to $status. Sync and shop actions are paused."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = onRetryCheck,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    modifier = Modifier.fillMaxWidth().testTag("blocked_overlay_retry_button")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (bn) "স্ট্যাটাস পুনরায় চেক করুন" else "Recheck Access")
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier.fillMaxWidth().testTag("blocked_overlay_signout_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, tint = ExpenseCoral, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (bn) "সাইন আউট ও অ্যাকাউন্ট পরিবর্তন" else "Sign Out & Switch Account", color = ExpenseCoral)
                }
            }
        }
    }
}
