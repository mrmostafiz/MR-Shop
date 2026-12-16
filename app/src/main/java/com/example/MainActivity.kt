package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Inventory
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ai.configureAppCheck
import com.example.domain.models.AppPermission
import com.example.ui.MainViewModel
import com.example.ui.accounts.AccountsHubScreen
import com.example.ui.accounts.AccountsSubScreen
import com.example.ui.accounts.AuditScreen
import com.example.ui.accounts.CashBookAndDueScreen
import com.example.ui.accounts.TallyKhataScreen
import com.example.ui.ai.AiAssistantScreen
import com.example.ui.auth.BiometricOptInDialog
import com.example.ui.auth.CloudAccessBlockedOverlay
import com.example.ui.auth.ForcePasswordChangeDialog
import com.example.ui.auth.GoogleShopConnectDialog
import com.example.ui.auth.LoginScreen
import com.example.ui.auth.MandatoryPinSetupDialog
import com.example.ui.auth.SessionLockScreen
import com.example.ui.auth.SplashScreen
import com.example.ui.notices.NoticeCenterDialog
import com.example.ui.customers.CustomersSuppliersScreen
import com.example.ui.dashboard.DashboardScreen
import com.example.ui.dashboard.DashboardViewModel
import com.example.ui.expenses.ExpensesScreen
import com.example.ui.products.ProductsScreen
import com.example.ui.profile.ProfileSettingsScreen
import com.example.ui.reports.ReportsScreen
import com.example.ui.sales.PosViewModel
import com.example.ui.sales.SalesPosScreen
import com.example.ui.stock.StockScreen
import com.example.ui.theme.BrandYellowSoft
import com.example.ui.theme.MrShopTheme
import com.example.ui.theme.PrimaryBlue
import com.example.utils.AppLanguage
import com.example.utils.LocalAppLanguage
import com.example.utils.LocalAppStrings
import com.example.utils.stringsFor

enum class MainTab {
    DASHBOARD,
    POS,
    PRODUCTS,
    ACCOUNTS,
    PROFILE
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val app = application as MrShopApplication
        setContent {
            val mainViewModel: MainViewModel = viewModel(
                factory = MainViewModel.Factory(app.repository)
            )
            val settings by mainViewModel.settings.collectAsStateWithLifecycle()
            val strings = remember(settings.language) { stringsFor(settings.language) }

            CompositionLocalProvider(
                LocalAppLanguage provides settings.language,
                LocalAppStrings provides strings
            ) {
                MrShopTheme(themeMode = settings.themeMode) {
                    MrShopRoot(app = app, mainViewModel = mainViewModel)
                }
            }
        }
    }
}

@Composable
private fun MrShopRoot(
    app: MrShopApplication,
    mainViewModel: MainViewModel
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by mainViewModel.settings.collectAsStateWithLifecycle()
    val currentUser by mainViewModel.currentUser.collectAsStateWithLifecycle()
    val users by mainViewModel.users.collectAsStateWithLifecycle()
    val isOnline by mainViewModel.isOnline.collectAsStateWithLifecycle()
    val syncSummary by mainViewModel.syncSummary.collectAsStateWithLifecycle()
    val authMessage by mainViewModel.authMessage.collectAsStateWithLifecycle()
    val isAuthLoading by mainViewModel.isAuthLoading.collectAsStateWithLifecycle()
    val showBiometricOptIn by mainViewModel.showBiometricOptIn.collectAsStateWithLifecycle()
    val isSessionLocked by mainViewModel.isSessionLocked.collectAsStateWithLifecycle()
    val visibleNotices by mainViewModel.visibleNotices.collectAsStateWithLifecycle()
    val unreadNoticesCount by mainViewModel.unreadNoticesCount.collectAsStateWithLifecycle()
    val isAdminCloudOwner by mainViewModel.isAdminCloudOwner.collectAsStateWithLifecycle()
    val currentDeviceId by mainViewModel.currentDeviceId.collectAsStateWithLifecycle()
    val googleShopSetup by mainViewModel.googleShopSetup.collectAsStateWithLifecycle()
    val isCloudAccessLoading by mainViewModel.isCloudAccessLoading.collectAsStateWithLifecycle()
    val isShopLookupLoading by mainViewModel.isShopLookupLoading.collectAsStateWithLifecycle()
    val ownerStaffInvites by mainViewModel.ownerStaffInvites.collectAsStateWithLifecycle()
    val ownerDevices by mainViewModel.ownerDevices.collectAsStateWithLifecycle()

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> mainViewModel.onAppBackgrounded()
                Lifecycle.Event.ON_RESUME -> mainViewModel.onAppResumed()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var splashDone by rememberSaveable { mutableStateOf(false) }
    var showNoticesDialog by remember { mutableStateOf(false) }

    // Request POST_NOTIFICATIONS smoothly on Android 13+ once signed in
    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}

    LaunchedEffect(currentUser?.uuid) {
        if (currentUser != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    if (!splashDone) {
        SplashScreen(onFinished = { splashDone = true })
        return
    }

    val user = currentUser
    if (user == null) {
        LoginScreen(
            isOnline = isOnline,
            isLoading = isAuthLoading,
            authErrorKey = authMessage,
            settings = settings,
            users = users,
            onLogin = { u, p, offerBio -> mainViewModel.login(u, p, offerBio) },
            onGoogleLogin = { act -> mainViewModel.loginWithGoogle(act) },
            onBiometricLogin = { userUuid -> mainViewModel.loginWithBiometric(userUuid) },
            onPinLogin = { u, pin -> mainViewModel.loginWithPin(u, pin) },
            onBiometricInvalidated = { allUuids -> mainViewModel.handleBiometricEnrollmentInvalidated(allUuids) },
            onVerifyGmailForForgotPin = { act, expectedEmail, cb ->
                mainViewModel.verifyEmailForForgotPin(act, expectedEmail, cb)
            },
            onResetPinAfterGmailVerify = { targetUuid, newPin, cb ->
                mainViewModel.resetPinAfterEmailVerification(targetUuid, newPin, cb)
            },
            onClearError = { mainViewModel.clearAuthMessage() },
            onToggleLanguage = {
                mainViewModel.setLanguage(
                    if (settings.language == AppLanguage.BANGLA) AppLanguage.ENGLISH else AppLanguage.BANGLA
                )
            }
        )
        googleShopSetup?.let { setupState ->
            GoogleShopConnectDialog(
                state = setupState,
                isLoading = isCloudAccessLoading,
                isLookupLoading = isShopLookupLoading,
                onLookupShop = { query -> mainViewModel.lookupAdminShopByQuery(query) },
                onSendJoinRequest = { shop, role -> mainViewModel.sendStaffJoinRequest(shop, role) },
                onStartOwnShop = { mainViewModel.startOwnAdminShopFromGoogle() },
                onRefreshStatus = { mainViewModel.refreshPendingShopApproval() },
                onCancelPendingAndSignOut = { mainViewModel.cancelPendingJoinRequestAndSignOut() },
                onSignOut = { mainViewModel.signOutGoogleCloudSetup() }
            )
        }
        return
    }

    if (settings.firebaseUid.isNotBlank() && settings.cloudDeviceStatus in listOf("BLOCKED", "REVOKED")) {
        CloudAccessBlockedOverlay(
            status = settings.cloudDeviceStatus,
            ownerEmail = settings.shopOwnerEmail,
            onRetryCheck = { mainViewModel.retryCloudAccessCheck() },
            onSignOut = { mainViewModel.signOutCloudAndLogout() }
        )
        return
    }

    val needsMandatoryPin = user.pinHash.isBlank() && !user.mustChangePassword
    if (user.mustChangePassword) {
        ForcePasswordChangeDialog(
            onUpdatePassword = { newPass ->
                mainViewModel.updateForcedPassword(newPass) {}
            }
        )
    } else if (needsMandatoryPin) {
        MandatoryPinSetupDialog(
            user = user,
            onSetPin = { pin, cb -> mainViewModel.completeMandatoryPinSetup(pin, cb) },
            onLogout = { mainViewModel.logout() }
        )
    }

    if (showBiometricOptIn && !user.mustChangePassword && !needsMandatoryPin) {
        BiometricOptInDialog(
            user = user,
            onEnable = { mainViewModel.setCurrentUserBiometricEnabled(true) },
            onDismiss = { mainViewModel.dismissBiometricOptIn() }
        )
    }

    val dashboardViewModel: DashboardViewModel = viewModel(
        factory = DashboardViewModel.Factory(app.repository)
    )
    val posViewModel: PosViewModel = viewModel(
        factory = PosViewModel.Factory(app.repository)
    )

    var selectedTab by rememberSaveable { mutableStateOf(MainTab.DASHBOARD) }
    var accountsSubScreen by rememberSaveable { mutableStateOf(AccountsSubScreen.HUB) }
    var productInitialScan by remember { mutableStateOf(false) }
    var productInitialAdd by remember { mutableStateOf(false) }
    var stockInitialLowStockOnly by remember { mutableStateOf(false) }

    val strings = LocalAppStrings.current
    val toggleLang = {
        mainViewModel.setLanguage(
            if (settings.language == AppLanguage.BANGLA) AppLanguage.ENGLISH else AppLanguage.BANGLA
        )
    }

    val navItems = listOf(
        Triple(MainTab.DASHBOARD, strings.navDashboard, Icons.Default.Dashboard),
        Triple(MainTab.POS, strings.navPos, Icons.Default.PointOfSale),
        Triple(MainTab.PRODUCTS, strings.navProducts, Icons.Default.Inventory),
        Triple(MainTab.ACCOUNTS, strings.navAccounts, Icons.Default.AccountBalanceWallet),
        Triple(MainTab.PROFILE, strings.navProfile, Icons.Default.Person)
    )

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 700.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                bottomBar = {
                    if (!useRail && accountsSubScreen == AccountsSubScreen.HUB) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            navItems.forEach { (tab, label, icon) ->
                                NavigationBarItem(
                                    selected = selectedTab == tab,
                                    onClick = {
                                        selectedTab = tab
                                        if (tab != MainTab.ACCOUNTS) accountsSubScreen = AccountsSubScreen.HUB
                                    },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = {
                                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = PrimaryBlue,
                                        selectedTextColor = PrimaryBlue,
                                        indicatorColor = BrandYellowSoft
                                    ),
                                    modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(bottom = innerPadding.calculateBottomPadding())
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            navItems.forEach { (tab, label, icon) ->
                                NavigationRailItem(
                                    selected = selectedTab == tab,
                                    onClick = {
                                        selectedTab = tab
                                        accountsSubScreen = AccountsSubScreen.HUB
                                    },
                                    icon = { Icon(icon, contentDescription = label) },
                                    label = { Text(label, maxLines = 1) },
                                    modifier = Modifier.testTag("rail_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }

                    when (selectedTab) {
                        MainTab.DASHBOARD -> {
                            val dashboardMetrics by dashboardViewModel.metrics.collectAsStateWithLifecycle()
                            val dashboardFilter by dashboardViewModel.filter.collectAsStateWithLifecycle()
                            val alerts by mainViewModel.alerts.collectAsStateWithLifecycle()
                            val unreadAlerts by mainViewModel.unreadAlertsCount.collectAsStateWithLifecycle()
                            DashboardScreen(
                                user = user,
                                settings = settings,
                                metrics = dashboardMetrics,
                                filter = dashboardFilter,
                                isOnline = isOnline,
                                syncSummary = syncSummary,
                                alerts = alerts,
                                unreadAlerts = unreadAlerts,
                                unreadNotices = unreadNoticesCount,
                                canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                canManageProducts = mainViewModel.hasPermission(AppPermission.MANAGE_PRODUCTS),
                                onSelectPeriod = { dashboardViewModel.selectPeriod(it) },
                                onSelectCustomRange = { s, e -> dashboardViewModel.selectCustomRange(s, e) },
                                onToggleLanguage = toggleLang,
                                onSyncNow = { mainViewModel.triggerSyncNow() },
                                onMarkAlertsRead = { mainViewModel.markAlertsRead() },
                                onNoticesClick = { showNoticesDialog = true },
                                onDismissLowStockBanner = { sig -> mainViewModel.dismissDashboardLowStockBanner(sig) },
                                onUpdateThresholdSettings = { threshold, useGlobal, notifyLow, applyAll, onDone ->
                                    mainViewModel.updateInventoryThresholdSettings(
                                        defaultThreshold = threshold,
                                        useGlobalThreshold = useGlobal,
                                        notifyLowStock = notifyLow,
                                        applyToAllProducts = applyAll,
                                        onDone = onDone
                                    )
                                },
                                onNavigateToPos = { selectedTab = MainTab.POS },
                                onNavigateToScanProduct = {
                                    productInitialScan = true
                                    selectedTab = MainTab.PRODUCTS
                                },
                                onNavigateToAddProduct = {
                                    productInitialAdd = true
                                    selectedTab = MainTab.PRODUCTS
                                },
                                onNavigateToExpenses = {
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.EXPENSES
                                },
                                onNavigateToStock = {
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.STOCK
                                },
                                onNavigateToLowStock = {
                                    stockInitialLowStockOnly = true
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.STOCK
                                },
                                onNavigateToCustomers = {
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.CUSTOMERS
                                },
                                onNavigateToTallyKhata = {
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.TALLY_KHATA
                                },
                                onNavigateToAiAssistant = {
                                    selectedTab = MainTab.ACCOUNTS
                                    accountsSubScreen = AccountsSubScreen.AI_ASSISTANT
                                }
                            )
                        }
                        MainTab.POS -> {
                            val products by mainViewModel.products.collectAsStateWithLifecycle()
                            val customers by mainViewModel.customers.collectAsStateWithLifecycle()
                            val sales by mainViewModel.sales.collectAsStateWithLifecycle()
                            val posUiState by posViewModel.uiState.collectAsStateWithLifecycle()
                            SalesPosScreen(
                                user = user,
                                settings = settings,
                                products = products,
                                customers = customers,
                                sales = sales,
                                posViewModel = posViewModel,
                                posUiState = posUiState,
                                repository = app.repository,
                                isOnline = isOnline,
                                syncSummary = syncSummary,
                                unreadNotices = unreadNoticesCount,
                                canCreateSales = mainViewModel.hasPermission(AppPermission.CREATE_SALES),
                                canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                onToggleLanguage = toggleLang,
                                onSetInvoiceLanguage = { lang -> mainViewModel.setInvoiceLanguage(lang) },
                                onSyncNow = { mainViewModel.triggerSyncNow() },
                                onNoticesClick = { showNoticesDialog = true }
                            )
                        }
                        MainTab.PRODUCTS -> {
                            val products by mainViewModel.products.collectAsStateWithLifecycle()
                            val suppliers by mainViewModel.suppliers.collectAsStateWithLifecycle()
                            ProductsScreen(
                                user = user,
                                settings = settings,
                                products = products,
                                suppliers = suppliers,
                                repository = app.repository,
                                isOnline = isOnline,
                                syncSummary = syncSummary,
                                unreadNotices = unreadNoticesCount,
                                canManageProducts = mainViewModel.hasPermission(AppPermission.MANAGE_PRODUCTS),
                                canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                initialOpenScanner = productInitialScan,
                                initialOpenAdd = productInitialAdd,
                                onConsumedInitialAction = {
                                    productInitialScan = false
                                    productInitialAdd = false
                                },
                                onToggleLanguage = toggleLang,
                                onSyncNow = { mainViewModel.triggerSyncNow() },
                                onNoticesClick = { showNoticesDialog = true }
                            )
                        }
                        MainTab.ACCOUNTS -> {
                            when (accountsSubScreen) {
                                AccountsSubScreen.HUB -> AccountsHubScreen(
                                    isOnline = isOnline,
                                    syncSummary = syncSummary,
                                    canViewReports = mainViewModel.hasPermission(AppPermission.VIEW_REPORTS),
                                    unreadNotices = unreadNoticesCount,
                                    onToggleLanguage = toggleLang,
                                    onSyncNow = { mainViewModel.triggerSyncNow() },
                                    onNoticesClick = { showNoticesDialog = true },
                                    onOpenSubScreen = { accountsSubScreen = it }
                                )
                                AccountsSubScreen.STOCK -> {
                                    val products by mainViewModel.products.collectAsStateWithLifecycle()
                                    val suppliers by mainViewModel.suppliers.collectAsStateWithLifecycle()
                                    val stockMovements by mainViewModel.stockMovements.collectAsStateWithLifecycle()
                                    StockScreen(
                                        user = user,
                                        settings = settings,
                                        products = products,
                                        suppliers = suppliers,
                                        movements = stockMovements,
                                        repository = app.repository,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canManageStock = mainViewModel.hasPermission(AppPermission.MANAGE_STOCK),
                                        canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                        initialLowStockOnly = stockInitialLowStockOnly,
                                        onConsumedInitialLowStock = { stockInitialLowStockOnly = false },
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.AUDIT -> {
                                    val products by mainViewModel.products.collectAsStateWithLifecycle()
                                    val sales by mainViewModel.sales.collectAsStateWithLifecycle()
                                    val stockMovements by mainViewModel.stockMovements.collectAsStateWithLifecycle()
                                    val expenses by mainViewModel.expenses.collectAsStateWithLifecycle()
                                    val isBackingUpToDrive by mainViewModel.isBackingUpToDrive.collectAsStateWithLifecycle()
                                    val driveActionMessage by mainViewModel.driveActionMessage.collectAsStateWithLifecycle()
                                    AuditScreen(
                                        settings = settings,
                                        products = products,
                                        sales = sales,
                                        stockMovements = stockMovements,
                                        expenses = expenses,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        unreadNotices = unreadNoticesCount,
                                        canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                        isBackingUpToDrive = isBackingUpToDrive,
                                        driveActionMessage = driveActionMessage,
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onNoticesClick = { showNoticesDialog = true },
                                        onSyncMonthlyAuditDrive = { onConsent ->
                                            mainViewModel.syncMonthlyAuditReportsToDrive(context, onConsent)
                                        },
                                        onDriveConsentResult = { act, data ->
                                            mainViewModel.handleDriveConsentResult(act, data)
                                        },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.EXPENSES -> {
                                    val expenses by mainViewModel.expenses.collectAsStateWithLifecycle()
                                    ExpensesScreen(
                                        user = user,
                                        expenses = expenses,
                                        repository = app.repository,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canManageExpenses = mainViewModel.hasPermission(AppPermission.MANAGE_EXPENSES),
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.CASH_DUE -> {
                                    val cashBookEntries by mainViewModel.cashBookEntries.collectAsStateWithLifecycle()
                                    val customers by mainViewModel.customers.collectAsStateWithLifecycle()
                                    val suppliers by mainViewModel.suppliers.collectAsStateWithLifecycle()
                                    val payments by mainViewModel.payments.collectAsStateWithLifecycle()
                                    CashBookAndDueScreen(
                                        user = user,
                                        settings = settings,
                                        cashBookEntries = cashBookEntries,
                                        customers = customers,
                                        suppliers = suppliers,
                                        payments = payments,
                                        repository = app.repository,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canManagePayments = mainViewModel.hasPermission(AppPermission.MANAGE_PAYMENTS),
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.CUSTOMERS -> {
                                    val customers by mainViewModel.customers.collectAsStateWithLifecycle()
                                    val suppliers by mainViewModel.suppliers.collectAsStateWithLifecycle()
                                    val sales by mainViewModel.sales.collectAsStateWithLifecycle()
                                    val payments by mainViewModel.payments.collectAsStateWithLifecycle()
                                    CustomersSuppliersScreen(
                                        user = user,
                                        customers = customers,
                                        suppliers = suppliers,
                                        sales = sales,
                                        payments = payments,
                                        repository = app.repository,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canManageCustomers = mainViewModel.hasPermission(AppPermission.MANAGE_CUSTOMERS),
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.REPORTS -> {
                                    val sales by mainViewModel.sales.collectAsStateWithLifecycle()
                                    val saleItems by mainViewModel.saleItems.collectAsStateWithLifecycle()
                                    val expenses by mainViewModel.expenses.collectAsStateWithLifecycle()
                                    val products by mainViewModel.products.collectAsStateWithLifecycle()
                                    val customers by mainViewModel.customers.collectAsStateWithLifecycle()
                                    val cashBookEntries by mainViewModel.cashBookEntries.collectAsStateWithLifecycle()
                                    ReportsScreen(
                                        settings = settings,
                                        sales = sales,
                                        saleItems = saleItems,
                                        expenses = expenses,
                                        products = products,
                                        customers = customers,
                                        cashBookEntries = cashBookEntries,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canViewProfit = mainViewModel.hasPermission(AppPermission.VIEW_PROFIT),
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.TALLY_KHATA -> {
                                    val tallyPersons by mainViewModel.tallyPersons.collectAsStateWithLifecycle()
                                    val tallyEntries by mainViewModel.tallyEntries.collectAsStateWithLifecycle()
                                    TallyKhataScreen(
                                        persons = tallyPersons,
                                        entries = tallyEntries,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        canEdit = mainViewModel.hasPermission(AppPermission.MANAGE_CUSTOMERS) ||
                                            mainViewModel.hasPermission(AppPermission.MANAGE_PAYMENTS),
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onSavePerson = { uuid, name, phone, address, photoData, notes, cb ->
                                            mainViewModel.saveTallyPerson(uuid, name, phone, address, photoData, notes, cb)
                                        },
                                        onDeletePerson = { uuid, cb ->
                                            mainViewModel.deleteTallyPerson(uuid, cb)
                                        },
                                        onAddEntry = { pUuid, type, amt, purpose, notes, date, cb ->
                                            mainViewModel.addTallyEntry(pUuid, type, amt, purpose, notes, date, cb)
                                        },
                                        onDeleteEntry = { entry, cb ->
                                            mainViewModel.deleteTallyEntry(entry, cb)
                                        },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                                AccountsSubScreen.AI_ASSISTANT -> {
                                    val sales by mainViewModel.sales.collectAsStateWithLifecycle()
                                    val expenses by mainViewModel.expenses.collectAsStateWithLifecycle()
                                    val customers by mainViewModel.customers.collectAsStateWithLifecycle()
                                    val tallyPersons by mainViewModel.tallyPersons.collectAsStateWithLifecycle()
                                    val aiMessages by mainViewModel.aiMessages.collectAsStateWithLifecycle()
                                    val aiStreamingText by mainViewModel.aiStreamingText.collectAsStateWithLifecycle()
                                    val isAiGenerating by mainViewModel.isAiGenerating.collectAsStateWithLifecycle()
                                    val aiError by mainViewModel.aiError.collectAsStateWithLifecycle()
                                    AiAssistantScreen(
                                        sales = sales,
                                        expenses = expenses,
                                        customers = customers,
                                        tallyPersons = tallyPersons,
                                        messages = aiMessages,
                                        streamingText = aiStreamingText,
                                        isGenerating = isAiGenerating,
                                        errorMessage = aiError,
                                        isOnline = isOnline,
                                        syncSummary = syncSummary,
                                        onAskQuestion = { q -> mainViewModel.askBusinessAi(q) },
                                        onClearChat = { mainViewModel.clearAiConversation() },
                                        onToggleLanguage = toggleLang,
                                        onSyncNow = { mainViewModel.triggerSyncNow() },
                                        onBack = { accountsSubScreen = AccountsSubScreen.HUB }
                                    )
                                }
                            }
                        }
                        MainTab.PROFILE -> {
                            val syncQueue by mainViewModel.syncQueue.collectAsStateWithLifecycle()
                            val driveBackups by mainViewModel.driveBackups.collectAsStateWithLifecycle()
                            val isTestingConnection by mainViewModel.isTestingConnection.collectAsStateWithLifecycle()
                            val connectionTestResult by mainViewModel.connectionTestResult.collectAsStateWithLifecycle()
                            val isBackingUpToDrive by mainViewModel.isBackingUpToDrive.collectAsStateWithLifecycle()
                            val driveProgress by mainViewModel.driveProgress.collectAsStateWithLifecycle()
                            val driveActionMessage by mainViewModel.driveActionMessage.collectAsStateWithLifecycle()
                            val cloudTestMessage by mainViewModel.cloudTestMessage.collectAsStateWithLifecycle()
                            val preparedRestore by mainViewModel.preparedRestore.collectAsStateWithLifecycle()
                            ProfileSettingsScreen(
                                user = user,
                                users = users,
                                settings = settings,
                                syncSummary = syncSummary,
                                syncQueue = syncQueue,
                                driveBackups = driveBackups,
                                isOnline = isOnline,
                                isTestingConnection = isTestingConnection,
                                connectionResult = connectionTestResult,
                                isBackingUpToDrive = isBackingUpToDrive,
                                driveProgress = driveProgress,
                                driveActionMessage = driveActionMessage,
                                cloudTestMessage = cloudTestMessage,
                                preparedRestore = preparedRestore,
                                nextScheduledBackupMs = mainViewModel.getNextScheduledBackupTimeMs(),
                                repository = app.repository,
                                canConfigureSheets = mainViewModel.hasPermission(AppPermission.CONFIGURE_SHEETS),
                                canManageUsers = mainViewModel.hasPermission(AppPermission.MANAGE_USERS),
                                canBackupRestore = mainViewModel.hasPermission(AppPermission.BACKUP_RESTORE),
                                canChangeSettings = mainViewModel.hasPermission(AppPermission.CHANGE_SETTINGS),
                                onSetLanguage = { mainViewModel.setLanguage(it) },
                                onSetThemeMode = { mainViewModel.setThemeMode(it) },
                                onSaveAndTestSheets = { url, id -> mainViewModel.saveAndTestGoogleSheets(url, id) },
                                onDisconnectSheets = { mainViewModel.disconnectGoogleSheets() },
                                onSyncNow = { mainViewModel.triggerSyncNow() },
                                onConnectFirebase = { act -> mainViewModel.connectFirebase(act) },
                                onDisconnectFirebase = { mainViewModel.disconnectFirebase() },
                                onConnectDrive = { act, onConsent -> mainViewModel.connectGoogleDrive(act, onConsent) },
                                onDriveConsentResult = { act, data -> mainViewModel.handleDriveConsentResult(act, data) },
                                onDisconnectDrive = { mainViewModel.disconnectGoogleDrive(context) },
                                onSaveDriveSettings = { auto, fmt, pass -> mainViewModel.saveDriveBackupSettings(auto, fmt, pass) },
                                onManualDriveBackup = { onConsent -> mainViewModel.triggerManualDriveBackup(context, null, onConsent) },
                                onRefreshDriveBackups = { onConsent -> mainViewModel.refreshDriveBackups(context, onConsent) },
                                onPrepareRestoreDriveBackup = { rec, pass, onConsent ->
                                    mainViewModel.prepareRestoreDriveBackup(context, rec, pass, onConsent)
                                },
                                onCommitPreparedRestore = { mainViewModel.commitPreparedRestore() },
                                onCancelPreparedRestore = { mainViewModel.cancelPreparedRestore() },
                                onTestCloudConnection = { onConsent -> mainViewModel.testAllCloudConnections(context, onConsent) },
                                onToggleBackupProtected = { rec -> mainViewModel.toggleBackupProtected(rec) },
                                onDeleteDriveBackup = { rec, onConsent -> mainViewModel.deleteDriveBackup(context, rec, onConsent) },
                                onSaveRecoveryPassphrase = { pass, syncCloud, cb ->
                                    mainViewModel.saveRecoveryPassphraseAndSyncVault(pass, syncCloud, cb)
                                },
                                onExportRecoveryKeyJson = { pass -> mainViewModel.exportRecoveryKeyBundleJson(pass) },
                                onImportRecoveryKeyJson = { json, pass, cb ->
                                    mainViewModel.importRecoveryKeyBundleJson(json, pass, cb)
                                },
                                onRecoverKeyFromFirebase = { pass, cb ->
                                    mainViewModel.recoverKeyFromFirebaseVault(pass, cb)
                                },
                                onSetCurrentUserBiometric = { enabled, cb ->
                                    mainViewModel.setCurrentUserBiometricEnabled(enabled, cb)
                                },
                                onUpdateSecurityPreferences = { bio, pin, lockSec ->
                                    mainViewModel.updateSecurityPreferences(bio, pin, lockSec)
                                },
                                onSetUserPin = { uuid, pin, cb -> mainViewModel.setUserPin(uuid, pin, cb) },
                                onChangeOwnPin = { curPin, newPin, cb ->
                                    mainViewModel.changeOwnPin(curPin, newPin, cb)
                                },
                                onVerifyEmailForForgotPin = { act, expectedEmail, cb ->
                                    mainViewModel.verifyEmailForForgotPin(act, expectedEmail, cb)
                                },
                                onResetPinAfterEmailVerification = { targetUuid, newPin, cb ->
                                    mainViewModel.resetPinAfterEmailVerification(targetUuid, newPin, cb)
                                },
                                onRevokeUserSessions = { uuid, cb -> mainViewModel.revokeUserSessions(uuid, cb) },
                                onChangeOwnPassword = { cur, newP, cb -> mainViewModel.changeOwnPassword(cur, newP, cb) },
                                unreadNotices = unreadNoticesCount,
                                onNoticesClick = { showNoticesDialog = true },
                                isAdminCloudOwner = isAdminCloudOwner,
                                currentDeviceId = currentDeviceId,
                                ownerStaffInvites = ownerStaffInvites,
                                ownerDevices = ownerDevices,
                                onInviteOrApproveStaff = { email, name, role, perms, status, pin, cb ->
                                    mainViewModel.inviteOrApproveStaff(email, name, role, perms, status, pin, cb)
                                },
                                onChangeStaffGmail = { oldInv, newEmail, name, role, perms, status, newPin, cb ->
                                    mainViewModel.changeStaffGmail(oldInv, newEmail, name, role, perms, status, newPin, cb)
                                },
                                onUpdateStaffPin = { inv, newPin, cb ->
                                    mainViewModel.updateStaffPinDirect(inv, newPin, cb)
                                },
                                onRemoveStaffAccess = { inv, cb ->
                                    mainViewModel.removeStaffAccess(inv, cb)
                                },
                                onUpdateCloudDeviceStatus = { devId, status, cb ->
                                    mainViewModel.updateCloudDeviceStatus(devId, status, cb)
                                },
                                onRenameCloudDevice = { devId, newName, cb ->
                                    mainViewModel.renameCloudDevice(devId, newName, cb)
                                },
                                onRemoveCloudDevice = { devId, cb ->
                                    mainViewModel.removeCloudDevice(devId, cb)
                                },
                                onSignOutCloudAndLogout = { mainViewModel.signOutCloudAndLogout() },
                                onLogout = { mainViewModel.logout() }
                            )
                        }
                    }
                }
            }
        }

        if (isSessionLocked) {
            BackHandler { /* Consume back navigation while session is locked */ }
            SessionLockScreen(
                user = user,
                settings = settings,
                isOnline = isOnline,
                onBiometricUnlocked = { mainViewModel.unlockSessionWithBiometricSuccess() },
                onUnlockWithPassword = { pass, cb -> mainViewModel.unlockSessionWithPassword(pass, cb) },
                onUnlockWithPin = { pin, cb -> mainViewModel.unlockSessionWithPin(pin, cb) },
                onVerifyGmailForForgotPin = { act, expectedEmail, cb ->
                    mainViewModel.verifyEmailForForgotPin(act, expectedEmail, cb)
                },
                onResetPinAfterGmailVerify = { targetUuid, newPin, cb ->
                    mainViewModel.resetPinAfterEmailVerification(targetUuid, newPin, cb)
                },
                onLogout = { mainViewModel.logout() }
            )
        }

        if (showNoticesDialog) {
            NoticeCenterDialog(
                isAdmin = isAdminCloudOwner || mainViewModel.hasPermission(AppPermission.MANAGE_USERS),
                notices = visibleNotices,
                readNoticeUuids = settings.readNoticeUuids,
                onMarkAllRead = { mainViewModel.markVisibleNoticesRead() },
                onPublishNotice = { title, message, targetRole, cb ->
                    mainViewModel.publishNotice(title, message, targetRole, cb)
                },
                onDeleteNotice = { notice -> mainViewModel.deleteNotice(notice) },
                onDismiss = { showNoticesDialog = false }
            )
        }
    }
}
