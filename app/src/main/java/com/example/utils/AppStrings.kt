package com.example.utils

interface AppStrings {
    // App & Auth
    val appName: String
    val appTagline: String
    val loginTitle: String
    val loginSubtitle: String
    val username: String
    val password: String
    val signIn: String
    val continueWithGoogle: String
    val orContinueWith: String
    val googleLoginHint: String
    val googleLoginOfflineMsg: String
    val googleLoginFailedMsg: String
    val invalidCredentials: String
    val accountDisabled: String
    val forcePasswordChangeTitle: String
    val forcePasswordChangeMsg: String
    val currentPassword: String
    val newPassword: String
    val confirmPassword: String
    val updatePassword: String
    val passwordMismatch: String
    val passwordTooShort: String
    val passwordSameAsDefault: String
    val logout: String

    // Status & Sync
    val online: String
    val offline: String
    val syncing: String
    val synced: String
    val pendingSync: String
    val failedSync: String
    val syncNow: String
    val lastSync: String
    val neverSynced: String
    val offlineBannerMsg: String

    // Bottom Navigation & Tabs
    val navDashboard: String
    val navPos: String
    val navProducts: String
    val navAccounts: String
    val navProfile: String

    // Dashboard
    val welcomeBack: String
    val filterToday: String
    val filterLast7Days: String
    val filterLast30Days: String
    val filterThisMonth: String
    val filterCustom: String
    val salesLabel: String
    val expensesLabel: String
    val dueLabel: String
    val profitLabel: String
    val totalStockQty: String
    val stockPurchaseValue: String
    val stockSaleValue: String
    val totalCustomers: String
    val totalProducts: String
    val salesVsExpenses: String
    val profitTrend: String
    val bestSellingProducts: String
    val lowStockProducts: String
    val quickActions: String
    val newSale: String
    val scanBarcode: String
    val addProduct: String
    val addExpense: String
    val noDataYet: String

    // Products
    val productsTitle: String
    val searchProductsHint: String
    val allCategories: String
    val allBrands: String
    val editProduct: String
    val productDetails: String
    val productName: String
    val sku: String
    val barcode: String
    val category: String
    val brand: String
    val modelNumber: String
    val purchasePrice: String
    val sellingPrice: String
    val wholesalePrice: String
    val currentStock: String
    val minStockAlert: String
    val supplier: String
    val warrantyPeriod: String
    val serialOrImei: String
    val productStatus: String
    val description: String
    val pickImage: String
    val duplicateBarcodeWarning: String
    val deleteProduct: String
    val deleteBlockedHasHistory: String
    val importCsv: String
    val exportCsv: String
    val bulkImportSuccess: String
    val activeStatus: String
    val inactiveStatus: String
    val lowStockBadge: String
    val outOfStockBadge: String

    // Stock Management
    val stockTitle: String
    val totalItems: String
    val stockIn: String
    val stockOut: String
    val stockAdjustment: String
    val purchaseEntry: String
    val productReturn: String
    val damagedProduct: String
    val openingStock: String
    val stockHistory: String
    val quantity: String
    val unitCost: String
    val notes: String
    val negativeStockBlocked: String

    // Sales & POS
    val posTitle: String
    val cartTitle: String
    val emptyCartTip: String
    val retailPriceMode: String
    val wholesalePriceMode: String
    val subtotal: String
    val discount: String
    val grandTotal: String
    val paidAmount: String
    val dueAmount: String
    val grossProfit: String
    val selectCustomer: String
    val generalCustomer: String
    val walkInManualOption: String
    val walkInNamePlaceholder: String
    val manualCustomerEntry: String
    val customerName: String
    val phoneNumber: String
    val address: String
    val paymentMethod: String
    val customPaymentMethodHint: String
    val fullPayment: String
    val partialPayment: String
    val duePayment: String
    val completeSale: String
    val salesHistory: String
    val invoiceTitle: String
    val invoiceNo: String
    val dateAndTime: String
    val unitPrice: String
    val lineTotal: String
    val printInvoice: String
    val downloadPdf: String
    val sharePdf: String
    val returnItems: String
    val searchInvoiceHint: String

    // Accounts Hub & Sub-modules
    val accountsTitle: String
    val expensesTitle: String
    val expenseTitleField: String
    val expenseCategory: String
    val customCategory: String
    val amount: String
    val receiptImage: String
    val expenseBreakdown: String
    val cashBookTitle: String
    val openingCash: String
    val cashIn: String
    val cashOut: String
    val closingCash: String
    val setOpeningCash: String
    val dueManagementTitle: String
    val customerDue: String
    val supplierDue: String
    val collectDue: String
    val payDue: String
    val paymentLedger: String
    val customersTitle: String
    val suppliersTitle: String
    val addCustomer: String
    val editCustomer: String
    val addSupplier: String
    val companyName: String
    val totalPurchase: String
    val totalPaid: String
    val totalDue: String
    val transactionHistory: String

    // Reports
    val reportsTitle: String
    val dailySalesReport: String
    val monthlySalesReport: String
    val expenseReport: String
    val profitReport: String
    val stockReport: String
    val productProfitReport: String
    val bestSellingReport: String
    val lowStockReport: String
    val customerDueReport: String
    val cashFlowReport: String
    val netProfit: String
    val exportPdf: String
    val exportExcel: String

    // Profile & Settings
    val profileTitle: String
    val shopProfile: String
    val shopName: String
    val ownerName: String
    val shopAddress: String
    val email: String
    val invoiceFooter: String
    val googleSheetsTitle: String
    val spreadsheetId: String
    val appsScriptUrl: String
    val testConnection: String
    val connectionConnected: String
    val connectionNotConfigured: String
    val setupWizard: String
    val disconnect: String
    val syncHistory: String
    val userManagement: String
    val addUser: String
    val roleLabel: String
    val permissionsLabel: String
    val changePassword: String
    val languageLabel: String
    val themeLabel: String
    val themeLight: String
    val themeDark: String
    val themeSystem: String
    val allowNegativeStock: String
    val notificationsTitle: String
    val dataBackupRestore: String
    val backupNow: String
    val restoreBackup: String
    val aboutApp: String

    // Common Actions
    val save: String
    val cancel: String
    val delete: String
    val edit: String
    val close: String
    val confirm: String
    val retry: String
    val permissionDenied: String
    val cameraPermissionRationale: String
    val grantPermission: String
    val manualBarcodeHint: String

    // Google Drive Automatic Backup
    val googleDriveBackupTitle: String
    val connectGoogleDrive: String
    val disconnectGoogleDrive: String
    val driveConnectedAs: String
    val driveNotConnected: String
    val driveFolderLabel: String
    val driveStorageUsage: String
    val autoBackupLabel: String
    val autoBackupScheduleNote: String
    val backupFormatLabel: String
    val backupPassphraseOptional: String
    val manualBackupNow: String
    val backingUpNow: String
    val backupSuccessMsg: String
    val backupFailedMsg: String
    val backupHistoryTitle: String
    val backupDateLabel: String
    val backupSizeLabel: String
    val backupStatusLabel: String
    val restoreFromDrive: String
    val retentionPolicyNote: String

    // Backup & Recovery Dashboard + Firebase + Key Vault
    val backupDashboardTitle: String
    val openBackupDashboard: String
    val firebaseStatusLabel: String
    val driveStatusLabel: String
    val lastCloudSyncLabel: String
    val lastSuccessfulBackupLabel: String
    val totalBackupFilesLabel: String
    val totalBackupSizeLabel: String
    val nextScheduledBackupLabel: String
    val connectFirebase: String
    val disconnectFirebase: String
    val testCloudConnection: String
    val recoveryKeyTitle: String
    val recoveryKeySubtitle: String
    val exportRecoveryKey: String
    val importRecoveryKey: String
    val syncKeyVaultCloud: String
    val recoverKeyFromCloud: String
    val newerRecordsWarningTitle: String
    val newerRecordsWarningBody: String
    val backupProtectedPin: String
    val unpinProtection: String
    val adminVerifyTitle: String
    val adminVerifyMsg: String

    // Biometric, PIN & Session Security
    val fingerprintLogin: String
    val biometricEnrollTitle: String
    val biometricEnrollMsg: String
    val biometricEnableNow: String
    val biometricChangedMsg: String
    val pinLogin: String
    val pinCodeHint: String
    val setupPinTitle: String
    val securitySettingsTitle: String
    val enableBiometricGlobal: String
    val enablePinGlobal: String
    val autoLockTimeoutLabel: String
    val sessionLockedTitle: String
    val sessionLockedSubtitle: String
    val unlockWithFingerprint: String
    val unlockWithPassword: String
    val forgotPassword: String
    val forgotPasswordHelp: String
    val revokeSessions: String

    // Inventory Threshold Notification & Settings
    val inventoryWarningTitle: String
    val inventoryCriticalTitle: String
    val inventoryWarningSummary: String
    val configureThreshold: String
    val thresholdSettingsTitle: String
    val defaultMinThresholdLabel: String
    val thresholdRuleHint: String
    val useGlobalThresholdLabel: String
    val applyThresholdToAllLabel: String
    val enableDashboardStockAlerts: String
    val restockAction: String
    val inspectAllAlerts: String
    val dismissWarning: String
    val allStockHealthyMsg: String
    val activeThresholdAlertsHeader: String
    val recentNotificationHistory: String
    val markAllRead: String
    val thresholdUpdatedMsg: String

    // POS QR & Barcode Scanner
    val continuousScanLabel: String
    val scanReadyHint: String
    val doneAndViewCart: String
    val addedToCartPrefix: String
    val outOfStockMsg: String
    val stockLimitReachedMsg: String
    val cameraInitErrorMsg: String

    // Tally Khata (ট্যালি খাতা)
    val tallyKhataTitle: String
    val tallyKhataSubtitle: String
    val addTallyPerson: String
    val editTallyPerson: String
    val tallyPersonNameHint: String
    val tallySearchHint: String
    val totalReceivableLabel: String
    val totalPayableAdvanceLabel: String
    val totalGivenLabel: String
    val totalReceivedLabel: String
    val netBalanceLabel: String
    val giveCreditLabel: String
    val receivePaymentLabel: String
    val addTallyEntry: String
    val entryPurposeLabel: String
    val entryPurposeHint: String
    val entryDateLabel: String
    val entryTimeLabel: String
    val tallyNoPersonsMsg: String
    val tallyNoEntriesMsg: String
    val deletePersonConfirmMsg: String
    val entryPurposeRequiredMsg: String
    val settledBadge: String
    val receivableBadge: String
    val advanceBadge: String
    val tallyPhotoLabel: String
    val tallyChooseGallery: String
    val tallyTakePhoto: String
    val tallyRemovePhoto: String
    val tapToFocusHint: String
    val scannerZoomLabel: String

    // Business AI Assistant
    val businessAiTitle: String
    val businessAiSubtitle: String
    val aiAskPlaceholder: String
    val aiSend: String
    val aiClearChat: String
    val aiThinking: String
    val aiEmptyWelcome: String
    val aiPromptTodaySummary: String
    val aiPromptDueReport: String
    val aiPromptLowStock: String
    val aiPromptProfitExpense: String
    val aiOfflineWarning: String

    // Shop Logo, Facebook QR & Full Invoice Localization
    val facebookPageUrlLabel: String
    val shopLogoLabel: String
    val removeLogoLabel: String
    val invoiceLanguageLabel: String
    val facebookPageQrLabel: String
    val thankYouInvoiceMsg: String
    val returnedLabel: String
    val walkInCustomerLabel: String
    val invoiceItemHeader: String
    val invoiceQtyHeader: String
    val invoicePriceHeader: String
    val invoiceTotalHeader: String
    val invoicePaidLabel: String

    val mandatoryPinTitle: String
    val mandatoryPinSubtitle: String
    val confirmPinLabel: String
    val pinLengthError: String
    val pinMismatchError: String
    val currentPinLabel: String
    val invalidCurrentPinError: String
    val changePinTitle: String
    val forgotPin: String
    val forgotPinSubtitle: String
    val verifyWithGmail: String
    val setNewPinTitle: String
    val gmailOnlyOnboardingHint: String
    val pinUnlockHint: String

    val noticesTitle: String
    val noNoticesMsg: String
    val sendNotice: String
    val noticeTitleLabel: String
    val noticeMessageLabel: String
    val noticeTargetLabel: String
    val noticeTargetAll: String
    val noticeTargetManager: String
    val noticeTargetSalesman: String
    val noticeSentMsg: String

    val auditTitle: String
    val auditSubtitle: String
    val last1Month: String
    val dateToDate: String
    val stockedProductsCol: String
    val purchasePriceCol: String
    val totalCostCol: String
    val stockedTotalRowLabel: String
    val totalSalesLabel: String
    val totalPurchaseLabel: String
    val totalProfitLabel: String
    val uploadMonthlyAuditDrive: String
    val downloadAuditPdf: String
    val noStockedProductsMsg: String

    val directPinChangeTitle: String
    val optionalInitialPinLabel: String
}

object BanglaStrings : AppStrings {
    override val appName = "MR Shop"
    override val appTagline = "সম্পূর্ণ ইলেকট্রনিক্স ব্যবসা ব্যবস্থাপনা"
    override val loginTitle = "লগইন করুন"
    override val loginSubtitle = "অফলাইন ও অনলাইন ব্যবসার হিসাব এক সাথে"
    override val username = "ইউজারনেম"
    override val password = "পাসওয়ার্ড"
    override val signIn = "প্রবেশ করুন"
    override val continueWithGoogle = "Google দিয়ে লগইন করুন"
    override val orContinueWith = "অথবা"
    override val googleLoginHint = "Google দিয়ে লগইন করলে ক্লাউড সিঙ্কও সাথে সাথে চালু হবে"
    override val googleLoginOfflineMsg = "Google দিয়ে লগইন করতে ইন্টারনেট সংযোগ প্রয়োজন"
    override val googleLoginFailedMsg = "Google লগইন সম্পন্ন হয়নি। আবার চেষ্টা করুন।"
    override val invalidCredentials = "ভুল ইউজারনেম বা পাসওয়ার্ড"
    override val accountDisabled = "এই অ্যাকাউন্টটি নিষ্ক্রিয় করা হয়েছে"
    override val forcePasswordChangeTitle = "নিরাপত্তার জন্য পাসওয়ার্ড পরিবর্তন করুন"
    override val forcePasswordChangeMsg = "প্রথমবার অ্যাডমিন লগইনে ডিফল্ট পাসওয়ার্ড পরিবর্তন করা বাধ্যতামূলক।"
    override val currentPassword = "বর্তমান পাসওয়ার্ড"
    override val newPassword = "নতুন পাসওয়ার্ড"
    override val confirmPassword = "পাসওয়ার্ড নিশ্চিত করুন"
    override val updatePassword = "পাসওয়ার্ড আপডেট করুন"
    override val passwordMismatch = "নতুন পাসওয়ার্ড দুটি মেলেনি"
    override val passwordTooShort = "পাসওয়ার্ড কমপক্ষে ৮ অক্ষরের হতে হবে"
    override val passwordSameAsDefault = "নতুন পাসওয়ার্ড ডিফল্ট পাসওয়ার্ডের চেয়ে আলাদা হতে হবে"
    override val logout = "লগআউট"

    override val online = "অনলাইন"
    override val offline = "অফলাইন"
    override val syncing = "সিঙ্ক হচ্ছে..."
    override val synced = "সিঙ্ক সম্পন্ন"
    override val pendingSync = "পেন্ডিং সিঙ্ক"
    override val failedSync = "ব্যর্থ সিঙ্ক"
    override val syncNow = "এখনই সিঙ্ক করুন"
    override val lastSync = "সর্বশেষ সিঙ্ক"
    override val neverSynced = "এখনও সিঙ্ক হয়নি"
    override val offlineBannerMsg = "অফলাইন মোড সক্রিয় — সকল লেনদেন নিরাপদে সংরক্ষিত হচ্ছে"

    override val navDashboard = "ড্যাশবোর্ড"
    override val navPos = "বিক্রয় (POS)"
    override val navProducts = "পণ্য"
    override val navAccounts = "হিসাব"
    override val navProfile = "প্রোফাইল"

    override val welcomeBack = "স্বাগতম"
    override val filterToday = "আজ"
    override val filterLast7Days = "৭ দিন"
    override val filterLast30Days = "৩০ দিন"
    override val filterThisMonth = "এই মাস"
    override val filterCustom = "তারিখ নির্বাচন"
    override val salesLabel = "বিক্রয়"
    override val expensesLabel = "খরচ"
    override val dueLabel = "বাকি"
    override val profitLabel = "লাভ"
    override val totalStockQty = "মোট স্টক পরিমাণ"
    override val stockPurchaseValue = "স্টক ক্রয় মূল্য"
    override val stockSaleValue = "স্টক বিক্রয় মূল্য"
    override val totalCustomers = "মোট ক্রেতা"
    override val totalProducts = "মোট পণ্য"
    override val salesVsExpenses = "বিক্রয় বনাম খরচ"
    override val profitTrend = "লাভের ধারা"
    override val bestSellingProducts = "সর্বাধিক বিক্রিত পণ্য"
    override val lowStockProducts = "কম স্টক সতর্কতা"
    override val quickActions = "দ্রুত কার্যক্রম"
    override val newSale = "নতুন বিক্রয়"
    override val scanBarcode = "বারকোড স্ক্যান"
    override val addProduct = "পণ্য যোগ"
    override val addExpense = "খরচ যোগ"
    override val noDataYet = "এই সময়ে কোনো তথ্য পাওয়া যায়নি"

    override val productsTitle = "পণ্য ব্যবস্থাপনা"
    override val searchProductsHint = "নাম, SKU, বারকোড বা মডেল দিয়ে খুঁজুন..."
    override val allCategories = "সব ক্যাটাগরি"
    override val allBrands = "সব ব্র্যান্ড"
    override val editProduct = "পণ্য সম্পাদনা"
    override val productDetails = "পণ্যের বিস্তারিত"
    override val productName = "পণ্যের নাম"
    override val sku = "SKU কোড"
    override val barcode = "বারকোড"
    override val category = "ক্যাটাগরি"
    override val brand = "ব্র্যান্ড"
    override val modelNumber = "মডেল নম্বর"
    override val purchasePrice = "ক্রয় মূল্য (৳)"
    override val sellingPrice = "বিক্রয় মূল্য (৳)"
    override val wholesalePrice = "পাইকারি মূল্য (৳)"
    override val currentStock = "বর্তমান স্টক"
    override val minStockAlert = "সর্বনিম্ন স্টক সতর্কতা"
    override val supplier = "সরবরাহকারী"
    override val warrantyPeriod = "ওয়ারেন্টি সময়কাল"
    override val serialOrImei = "সিরিয়াল / IMEI নম্বর"
    override val productStatus = "পণ্যের অবস্থা"
    override val description = "বিবরণ"
    override val pickImage = "ছবি নির্বাচন করুন"
    override val duplicateBarcodeWarning = "সতর্কতা: এই বারকোডটি অন্য পণ্যে ব্যবহৃত হয়েছে!"
    override val deleteProduct = "পণ্য মুছুন"
    override val deleteBlockedHasHistory = "লেনদেনের ইতিহাস থাকায় পণ্যটি মুছে ফেলা যাবে না (নিষ্ক্রিয় করা হয়েছে)।"
    override val importCsv = "CSV ইমপোর্ট"
    override val exportCsv = "CSV এক্সপোর্ট"
    override val bulkImportSuccess = "পণ্যগুলো সফলভাবে ইমপোর্ট হয়েছে"
    override val activeStatus = "সক্রিয়"
    override val inactiveStatus = "নিষ্ক্রিয়"
    override val lowStockBadge = "কম স্টক"
    override val outOfStockBadge = "স্টক শেষ"

    override val stockTitle = "স্টক ব্যবস্থাপনা"
    override val totalItems = "মোট আইটেম"
    override val stockIn = "স্টক ইন"
    override val stockOut = "স্টক আউট"
    override val stockAdjustment = "স্টক সমন্বয়"
    override val purchaseEntry = "ক্রয় এন্ট্রি"
    override val productReturn = "পণ্য ফেরত"
    override val damagedProduct = "নষ্ট পণ্য"
    override val openingStock = "প্রারম্ভিক স্টক"
    override val stockHistory = "স্টক ইতিহাস"
    override val quantity = "পরিমাণ"
    override val unitCost = "একক মূল্য (৳)"
    override val notes = "মন্তব্য / নোট"
    override val negativeStockBlocked = "পর্যাপ্ত স্টক নেই (নেগেটিভ স্টক বন্ধ আছে)"

    override val posTitle = "বিক্রয় ও পিওএস"
    override val cartTitle = "বিক্রয় কার্ট"
    override val emptyCartTip = "কার্টে পণ্য যোগ করতে সার্চ করুন বা বারকোড স্ক্যান করুন"
    override val retailPriceMode = "খুচরা"
    override val wholesalePriceMode = "পাইকারি"
    override val subtotal = "উপ-মোট"
    override val discount = "ছাড় (৳)"
    override val grandTotal = "সর্বমোট"
    override val paidAmount = "পরিশোধিত টাকা"
    override val dueAmount = "বাকি টাকা"
    override val grossProfit = "মোট লাভ"
    override val selectCustomer = "ক্রেতা নির্বাচন"
    override val generalCustomer = "সাধারণ ক্রেতা"
    override val walkInManualOption = "সাধারণ ক্রেতা (ম্যানুয়াল নাম)"
    override val walkInNamePlaceholder = "ক্রেতার নাম লিখুন (ফাঁকা = সাধারণ ক্রেতা)"
    override val manualCustomerEntry = "নতুন / ম্যানুয়াল ক্রেতা"
    override val customerName = "ক্রেতার নাম"
    override val phoneNumber = "মোবাইল নম্বর"
    override val address = "ঠিকানা"
    override val paymentMethod = "পেমেন্ট মাধ্যম"
    override val customPaymentMethodHint = "অন্যান্য পেমেন্ট মাধ্যমের নাম লিখুন"
    override val fullPayment = "নগদ / পূর্ণ"
    override val partialPayment = "আংশিক"
    override val duePayment = "বাকি"
    override val completeSale = "বিক্রয় সম্পন্ন করুন"
    override val salesHistory = "বিক্রয় ও ইনভয়েস ইতিহাস"
    override val invoiceTitle = "বিক্রয় রসিদ / ইনভয়েস"
    override val invoiceNo = "ইনভয়েস নং"
    override val dateAndTime = "তারিখ ও সময়"
    override val unitPrice = "একক দর"
    override val lineTotal = "মোট"
    override val printInvoice = "প্রিন্ট করুন"
    override val downloadPdf = "PDF ডাউনলোড"
    override val sharePdf = "PDF শেয়ার"
    override val returnItems = "পণ্য ফেরত"
    override val searchInvoiceHint = "ইনভয়েস নং বা ক্রেতার নাম খুঁজুন..."

    override val accountsTitle = "হিসাব ও রিপোর্ট কেন্দ্র"
    override val expensesTitle = "খরচ ব্যবস্থাপনা"
    override val expenseTitleField = "খরচের শিরোনাম"
    override val expenseCategory = "খরচের খাত"
    override val customCategory = "কাস্টম খাতের নাম"
    override val amount = "পরিমাণ (৳)"
    override val receiptImage = "রসিদের ছবি"
    override val expenseBreakdown = "খরচের শতকরা বিশ্লেষণ"
    override val cashBookTitle = "ক্যাশ বুক (নগদ হিসাব)"
    override val openingCash = "প্রারম্ভিক ক্যাশ"
    override val cashIn = "নগদ জমা (Cash In)"
    override val cashOut = "নগদ খরচ (Cash Out)"
    override val closingCash = "সমাপনী ক্যাশ"
    override val setOpeningCash = "প্রারম্ভিক ক্যাশ সেট করুন"
    override val dueManagementTitle = "বাকি ও পাওনা ব্যবস্থাপনা"
    override val customerDue = "ক্রেতার বাকি"
    override val supplierDue = "সাপ্লায়ার পাওনা"
    override val collectDue = "বাকি আদায়"
    override val payDue = "বাকি পরিশোধ"
    override val paymentLedger = "পেমেন্ট লেজার"
    override val customersTitle = "ক্রেতা তালিকা"
    override val suppliersTitle = "সাপ্লায়ার তালিকা"
    override val addCustomer = "নতুন ক্রেতা"
    override val editCustomer = "ক্রেতা সম্পাদনা"
    override val addSupplier = "নতুন সাপ্লায়ার"
    override val companyName = "কোম্পানির নাম"
    override val totalPurchase = "মোট ক্রয়"
    override val totalPaid = "মোট পরিশোধ"
    override val totalDue = "মোট বাকি"
    override val transactionHistory = "লেনদেনের ইতিহাস"

    override val reportsTitle = "ব্যবসায়িক রিপোর্ট"
    override val dailySalesReport = "দৈনিক বিক্রয় রিপোর্ট"
    override val monthlySalesReport = "মাসিক বিক্রয় রিপোর্ট"
    override val expenseReport = "খরচের রিপোর্ট"
    override val profitReport = "লাভ-ক্ষতি রিপোর্ট"
    override val stockReport = "স্টক রিপোর্ট"
    override val productProfitReport = "পণ্যভিত্তিক লাভ"
    override val bestSellingReport = "সেরা বিক্রিত পণ্য"
    override val lowStockReport = "কম স্টক রিপোর্ট"
    override val customerDueReport = "ক্রেতা বাকি রিপোর্ট"
    override val cashFlowReport = "ক্যাশ ফ্লো রিপোর্ট"
    override val netProfit = "নিট লাভ"
    override val exportPdf = "PDF এক্সপোর্ট"
    override val exportExcel = "Excel / CSV এক্সপোর্ট"

    override val profileTitle = "প্রোফাইল ও সেটিংস"
    override val shopProfile = "দোকানের তথ্য"
    override val shopName = "দোকানের নাম"
    override val ownerName = "মালিকের নাম"
    override val shopAddress = "দোকানের ঠিকানা"
    override val email = "ইমেইল"
    override val invoiceFooter = "ইনভয়েস ফুটার নোট"
    override val googleSheetsTitle = "Google Sheets সংযোগ"
    override val spreadsheetId = "Spreadsheet ID (ঐচ্ছিক)"
    override val appsScriptUrl = "Apps Script Web App URL (/exec)"
    override val testConnection = "সংযোগ পরীক্ষা করুন"
    override val connectionConnected = "সংযুক্ত আছে"
    override val connectionNotConfigured = "সংযুক্ত নয়"
    override val setupWizard = "সেটআপ গাইড"
    override val disconnect = "সংযোগ বিচ্ছিন্ন"
    override val syncHistory = "সিঙ্ক ইতিহাস ও কিউ"
    override val userManagement = "ইউজার ও পারমিশন ব্যবস্থাপনা"
    override val addUser = "নতুন ইউজার যোগ করুন"
    override val roleLabel = "পদবী / রোল"
    override val permissionsLabel = "অনুমতিসমূহ"
    override val changePassword = "পাসওয়ার্ড পরিবর্তন"
    override val languageLabel = "ভাষা (Language)"
    override val themeLabel = "থিম"
    override val themeLight = "লাইট"
    override val themeDark = "ডার্ক"
    override val themeSystem = "সিস্টেম"
    override val allowNegativeStock = "নেগেটিভ স্টক অনুমোদন (অ্যাডমিন)"
    override val notificationsTitle = "বিজ্ঞপ্তি কেন্দ্র"
    override val dataBackupRestore = "ব্যাকআপ ও রিস্টোর"
    override val backupNow = "ব্যাকআপ তৈরি করুন"
    override val restoreBackup = "ব্যাকআপ রিস্টোর করুন"
    override val aboutApp = "অ্যাপ সম্পর্কে ও নিরাপত্তা"

    override val save = "সংরক্ষণ করুন"
    override val cancel = "বাতিল"
    override val delete = "মুছুন"
    override val edit = "সম্পাদনা"
    override val close = "বন্ধ করুন"
    override val confirm = "নিশ্চিত করুন"
    override val retry = "পুনরায় চেষ্টা"
    override val permissionDenied = "এই কাজের জন্য আপনার অনুমতি নেই"
    override val cameraPermissionRationale = "বারকোড স্ক্যান করতে ক্যামেরার অনুমতি প্রয়োজন।"
    override val grantPermission = "অনুমতি দিন"
    override val manualBarcodeHint = "বারকোড হাতে লিখুন..."

    override val googleDriveBackupTitle = "Google Drive অটো ব্যাকআপ"
    override val connectGoogleDrive = "Google Drive সংযুক্ত করুন"
    override val disconnectGoogleDrive = "Drive সংযোগ বিচ্ছিন্ন"
    override val driveConnectedAs = "সংযুক্ত অ্যাকাউন্ট"
    override val driveNotConnected = "Google Drive সংযুক্ত নয়"
    override val driveFolderLabel = "ফোল্ডার: MR Shop Backup"
    override val driveStorageUsage = "Drive স্টোরেজ"
    override val autoBackupLabel = "স্বয়ংক্রিয় ব্যাকআপ (দৈনিক / সাপ্তাহিক / মাসিক)"
    override val autoBackupScheduleNote = "সর্বশেষ ৩০টি দৈনিক ও ১২টি মাসিক এনক্রিপ্টেড ব্যাকআপ সংরক্ষিত থাকে"
    override val backupFormatLabel = "ব্যাকআপ ফরম্যাট"
    override val backupPassphraseOptional = "এনক্রিপশন পাসফ্রেজ (ঐচ্ছিক)"
    override val manualBackupNow = "এখনই ম্যানুয়াল ব্যাকআপ নিন"
    override val backingUpNow = "এনক্রিপ্টেড ব্যাকআপ আপলোড হচ্ছে..."
    override val backupSuccessMsg = "Google Drive ব্যাকআপ সম্পন্ন হয়েছে"
    override val backupFailedMsg = "Google Drive ব্যাকআপ ব্যর্থ হয়েছে"
    override val backupHistoryTitle = "Drive ব্যাকআপ ইতিহাস"
    override val backupDateLabel = "তারিখ"
    override val backupSizeLabel = "ফাইল সাইজ"
    override val backupStatusLabel = "স্ট্যাটাস"
    override val restoreFromDrive = "রিস্টোর"
    override val retentionPolicyNote = "স্টোরেজ সাপেক্ষে সর্বশেষ ৩০টি দৈনিক ও ১২টি মাসিক ব্যাকআপ রাখা হয়"

    override val backupDashboardTitle = "ব্যাকআপ ও রিকভারি ড্যাশবোর্ড"
    override val openBackupDashboard = "ব্যাকআপ ও রিকভারি ড্যাশবোর্ড খুলুন"
    override val firebaseStatusLabel = "Firebase সংযোগ"
    override val driveStatusLabel = "Google Drive সংযোগ"
    override val lastCloudSyncLabel = "সর্বশেষ ক্লাউড সিঙ্ক"
    override val lastSuccessfulBackupLabel = "সর্বশেষ সফল ব্যাকআপ"
    override val totalBackupFilesLabel = "মোট ব্যাকআপ ফাইল"
    override val totalBackupSizeLabel = "মোট ব্যাকআপ সাইজ"
    override val nextScheduledBackupLabel = "পরবর্তী অটো ব্যাকআপ"
    override val connectFirebase = "Google দিয়ে Firebase সংযুক্ত করুন"
    override val disconnectFirebase = "Firebase বিচ্ছিন্ন করুন"
    override val testCloudConnection = "ক্লাউড সংযোগ পরীক্ষা"
    override val recoveryKeyTitle = "নতুন ডিভাইস রিকভারি কী"
    override val recoveryKeySubtitle = "অ্যাপ আনইনস্টল বা নতুন ফোনে এনক্রিপ্টেড ব্যাকআপ আনলক করতে রিকভারি কী ও পাসফ্রেজ ব্যবহার করুন"
    override val exportRecoveryKey = "রিকভারি কী এক্সপোর্ট"
    override val importRecoveryKey = "রিকভারি কী ইমপোর্ট"
    override val syncKeyVaultCloud = "Firebase-এ কী সংরক্ষণ"
    override val recoverKeyFromCloud = "Firebase থেকে কী উদ্ধার"
    override val newerRecordsWarningTitle = "নতুন ডেটা সতর্কতা"
    override val newerRecordsWarningBody = "এই ব্যাকআপের পর স্থানীয় ডেটাবেসে আরও নতুন লেনদেন রয়েছে। আপনি কি নিশ্চিতভাবে রিস্টোর করতে চান? (রিস্টোরের আগে স্বয়ংক্রিয় নিরাপত্তা কপি সংরক্ষিত হবে)"
    override val backupProtectedPin = "সুরক্ষিত (পিন করা)"
    override val unpinProtection = "সুরক্ষা সরান"
    override val adminVerifyTitle = "অ্যাডমিন অনুমোদন প্রয়োজন"
    override val adminVerifyMsg = "এই সংবেদনশীল কাজটি নিশ্চিত করতে অ্যাডমিনের পাসওয়ার্ড বা ফিঙ্গারপ্রিন্ট দিন।"

    override val fingerprintLogin = "ফিঙ্গারপ্রিন্ট দিয়ে প্রবেশ"
    override val biometricEnrollTitle = "দ্রুত ফিঙ্গারপ্রিন্ট লগইন চালু করুন"
    override val biometricEnrollMsg = "পরবর্তী বার পাসওয়ার্ড ছাড়াই অফলাইনে ফিঙ্গারপ্রিন্ট বা ফেস আনলক দিয়ে প্রবেশ করতে চান?"
    override val biometricEnableNow = "চালু করুন"
    override val biometricChangedMsg = "নিরাপত্তার কারণে ডিভাইসের বায়োমেট্রিক পরিবর্তিত হয়েছে। পুনরায় পাসওয়ার্ড দিয়ে লগইন করুন।"
    override val pinLogin = "পিন (PIN) লগইন"
    override val pinCodeHint = "৬–৮ সংখ্যার পিন লিখুন"
    override val setupPinTitle = "লগইন পিন পরিবর্তন করুন"
    override val securitySettingsTitle = "নিরাপত্তা ও বায়োমেট্রিক সেটিংস"
    override val enableBiometricGlobal = "ফিঙ্গারপ্রিন্ট / বায়োমেট্রিক লগইন অনুমতি"
    override val enablePinGlobal = "পিন (PIN) লগইন সক্রিয় রাখুন"
    override val autoLockTimeoutLabel = "অ্যাপ অটো-লক সময়"
    override val sessionLockedTitle = "সেশন লক করা হয়েছে"
    override val sessionLockedSubtitle = "নিরাপত্তার জন্য পুনরায় আনলক করুন"
    override val unlockWithFingerprint = "ফিঙ্গারপ্রিন্ট আনলক"
    override val unlockWithPassword = "পাসওয়ার্ড দিয়ে আনলক"
    override val forgotPassword = "পাসওয়ার্ড ভুলে গেছেন?"
    override val forgotPasswordHelp = "অফলাইন নিরাপত্তার কারণে অ্যাডমিনের সাথে যোগাযোগ করুন অথবা অ্যাডমিন ইউজার ম্যানেজমেন্ট থেকে পাসওয়ার্ড রিসেট করুন।"
    override val revokeSessions = "সেশন ও বায়োমেট্রিক বাতিল"

    override val inventoryWarningTitle = "স্টক সীমা সতর্কতা"
    override val inventoryCriticalTitle = "জরুরি স্টক সতর্কতা"
    override val inventoryWarningSummary = "নিচে থাকা পণ্যের স্টক নির্ধারিত সর্বনিম্ন সীমার নিচে বা সমান নেমে গেছে"
    override val configureThreshold = "সীমা সেট করুন"
    override val thresholdSettingsTitle = "সর্বনিম্ন স্টক সীমা সেটিংস"
    override val defaultMinThresholdLabel = "সর্বনিম্ন স্টক সীমা (থ্রেশহোল্ড)"
    override val thresholdRuleHint = "স্টক এই সংখ্যা বা এর কম হলে ড্যাশবোর্ডে সতর্কবার্তা দেখাবে।"
    override val useGlobalThresholdLabel = "সব পণ্যে এই অভিন্ন সীমা প্রয়োগ করুন"
    override val applyThresholdToAllLabel = "বিদ্যমান সকল সক্রিয় পণ্যের সীমা আপডেট করুন"
    override val enableDashboardStockAlerts = "ড্যাশবোর্ড ও লো-স্টক বিজ্ঞপ্তি চালু রাখুন"
    override val restockAction = "স্টক যোগ করুন"
    override val inspectAllAlerts = "বিস্তারিত দেখুন"
    override val dismissWarning = "লুকান"
    override val allStockHealthyMsg = "সব পণ্যের স্টক নির্ধারিত সীমার উপরে আছে"
    override val activeThresholdAlertsHeader = "সক্রিয় স্টক সীমা সতর্কতা"
    override val recentNotificationHistory = "সাম্প্রতিক বিজ্ঞপ্তির ইতিহাস"
    override val markAllRead = "সব পঠিত চিহ্নিত করুন"
    override val thresholdUpdatedMsg = "স্টক সীমা সেটিংস সংরক্ষিত হয়েছে"

    override val continuousScanLabel = "টানা স্ক্যান"
    override val scanReadyHint = "ফ্রেমের ভেতরে QR কোড বা বারকোড ধরুন"
    override val doneAndViewCart = "কার্ট দেখুন"
    override val addedToCartPrefix = "কার্টে যোগ হয়েছে"
    override val outOfStockMsg = "স্টক শেষ"
    override val stockLimitReachedMsg = "সর্বোচ্চ স্টক সীমা পূর্ণ"
    override val cameraInitErrorMsg = "ক্যামেরা চালু করা যায়নি। নিচে ম্যানুয়ালি কোড দিন।"

    override val tallyKhataTitle = "ট্যালি খাতা"
    override val tallyKhataSubtitle = "ব্যক্তিগত বাকি ও জমার বিস্তারিত হিসাব (তারিখ, সময় ও কারণসহ)"
    override val addTallyPerson = "নতুন ব্যক্তি যোগ করুন"
    override val editTallyPerson = "ব্যক্তির তথ্য সম্পাদনা"
    override val tallyPersonNameHint = "ব্যক্তির পূর্ণ নাম লিখুন *"
    override val tallySearchHint = "নাম বা মোবাইল নম্বর দিয়ে খুঁজুন..."
    override val totalReceivableLabel = "মোট পাওনা (পাবো)"
    override val totalPayableAdvanceLabel = "মোট অগ্রিম / দেনা (দেবো)"
    override val totalGivenLabel = "মোট বাকি / দিলাম"
    override val totalReceivedLabel = "মোট জমা / পেলাম"
    override val netBalanceLabel = "নিট ব্যালেন্স"
    override val giveCreditLabel = "বাকি / দিলাম"
    override val receivePaymentLabel = "জমা / পেলাম"
    override val addTallyEntry = "টাকা অ্যাড / এন্ট্রি করুন"
    override val entryPurposeLabel = "পারপাস / কি কারণে"
    override val entryPurposeHint = "যেমন: মোবাইল সার্ভিসিং, ব্যাটারি বাকি, নগদ ধার, কিস্তি জমা..."
    override val entryDateLabel = "তারিখ"
    override val entryTimeLabel = "সময়"
    override val tallyNoPersonsMsg = "এখনো কোনো ব্যক্তির ট্যালি খাতা খোলা হয়নি। 'নতুন ব্যক্তি যোগ করুন' বাটনে চাপ দিন।"
    override val tallyNoEntriesMsg = "এই ব্যক্তির কোনো লেনদেন এখনো যোগ করা হয়নি।"
    override val deletePersonConfirmMsg = "এই ব্যক্তি এবং তার সকল হিসাব মুছে ফেলতে চান?"
    override val entryPurposeRequiredMsg = "অনুগ্রহ করে কি পারপাসে টাকা দেওয়া/নেওয়া হয়েছে তা লিখুন।"
    override val settledBadge = "সমান / পরিশোধিত"
    override val receivableBadge = "পাওনা"
    override val advanceBadge = "জমা / অগ্রিম"
    override val tallyPhotoLabel = "গ্রাহকের ছবি"
    override val tallyChooseGallery = "গ্যালারি"
    override val tallyTakePhoto = "ক্যামেরা"
    override val tallyRemovePhoto = "ছবি মুছুন"
    override val tapToFocusHint = "ফোকাস করতে স্ক্রিনে ট্যাপ করুন • জুম: পিন্চ বা বাটন"
    override val scannerZoomLabel = "জুম"

    override val businessAiTitle = "ব্যবসা AI বিশ্লেষক"
    override val businessAiSubtitle = "দোকানের লাইভ তথ্য বিশ্লেষণ করে তাৎক্ষণিক উত্তর"
    override val aiAskPlaceholder = "ব্যবসা সম্পর্কে যেকোনো প্রশ্ন করুন..."
    override val aiSend = "জিজ্ঞাসা করুন"
    override val aiClearChat = "চ্যাট মুছুন"
    override val aiThinking = "ব্যবসার ডেটা বিশ্লেষণ করছে..."
    override val aiEmptyWelcome = "আপনার দোকানের আজকের বিক্রি, লাভ, খরচ, স্টক, ক্রেতা বাকি এবং ট্যালি খাতার লাইভ ডেটা বিশ্লেষণ করে উত্তর দিতে আমি প্রস্তুত।"
    override val aiPromptTodaySummary = "আজকের ব্যবসার সারসংক্ষেপ ও লাভ বলো"
    override val aiPromptDueReport = "কার কাছে কত বাকি ও ট্যালি খাতার অবস্থা দেখাও"
    override val aiPromptLowStock = "কোন পণ্যগুলোর স্টক কম বা শেষ হয়ে যাচ্ছে?"
    override val aiPromptProfitExpense = "গত ৭ দিন ও এই মাসের বিক্রি, খরচ ও নিট লাভ বিশ্লেষণ করো"
    override val aiOfflineWarning = "AI বিশ্লেষণের জন্য ইন্টারনেট সংযোগ প্রয়োজন। অফলাইনে সকল লেনদেন স্বাভাবিকভাবে চলবে।"

    override val facebookPageUrlLabel = "ফেসবুক পেজ লিংক (ইনভয়েস QR কোডের জন্য)"
    override val shopLogoLabel = "দোকানের লোগো"
    override val removeLogoLabel = "লোগো সরান"
    override val invoiceLanguageLabel = "ইনভয়েসের ভাষা"
    override val facebookPageQrLabel = "ফেসবুক পেজ"
    override val thankYouInvoiceMsg = "কেনাকাটার জন্য ধন্যবাদ!"
    override val returnedLabel = "ফেরত"
    override val walkInCustomerLabel = "সাধারণ ক্রেতা"
    override val invoiceItemHeader = "পণ্য"
    override val invoiceQtyHeader = "পরিমাণ"
    override val invoicePriceHeader = "দর"
    override val invoiceTotalHeader = "মোট"
    override val invoicePaidLabel = "পরিশোধিত"

    override val mandatoryPinTitle = "নিরাপত্তা পিন সেট করুন"
    override val mandatoryPinSubtitle = "পরবর্তীতে অনলাইন বা অফলাইনে দ্রুত লগইনের জন্য ৬ থেকে ৮ সংখ্যার পিন সেট করা বাধ্যতামূলক।"
    override val confirmPinLabel = "পিন নিশ্চিত করুন"
    override val pinLengthError = "পিন অবশ্যই ৬ থেকে ৮ সংখ্যার হতে হবে"
    override val pinMismatchError = "পিন দুটি মেলেনি"
    override val currentPinLabel = "বর্তমান পিন"
    override val invalidCurrentPinError = "বর্তমান পিন সঠিক নয়"
    override val changePinTitle = "পিন পরিবর্তন করুন"
    override val forgotPin = "পিন ভুলে গেছেন?"
    override val forgotPinSubtitle = "নিরাপত্তার জন্য আপনার Gmail অ্যাকাউন্ট ভেরিফাই করে নতুন ৬–৮ সংখ্যার পিন সেট করুন।"
    override val verifyWithGmail = "Gmail দিয়ে ভেরিফাই করুন"
    override val setNewPinTitle = "নতুন পিন সেট করুন"
    override val gmailOnlyOnboardingHint = "শুরু করতে আপনার ব্যক্তিগত Gmail দিয়ে লগইন করুন। এরপর ৬–৮ সংখ্যার পিন ও ফিঙ্গারপ্রিন্ট দিয়ে অফলাইন/অনলাইন লগইন করা যাবে।"
    override val pinUnlockHint = "অনলাইন ও অফলাইন লগইনের জন্য ৬–৮ সংখ্যার পিন বা ফিঙ্গারপ্রিন্ট ব্যবহার করুন"

    override val noticesTitle = "দোকান নোটিশ বোর্ড"
    override val noNoticesMsg = "এখনো কোনো নোটিশ নেই।"
    override val sendNotice = "নতুন নোটিশ পাঠান"
    override val noticeTitleLabel = "নোটিশের শিরোনাম *"
    override val noticeMessageLabel = "বিস্তারিত বার্তা *"
    override val noticeTargetLabel = "যাদের জন্য নোটিশ"
    override val noticeTargetAll = "সব স্টাফ"
    override val noticeTargetManager = "ম্যানেজার"
    override val noticeTargetSalesman = "সেলসম্যান"
    override val noticeSentMsg = "নোটিশ পাঠানো হয়েছে"

    override val auditTitle = "অডিট রিপোর্ট"
    override val auditSubtitle = "স্টক ক্রয়মূল্য ও নির্দিষ্ট সময়ের হিসাব"
    override val last1Month = "গত ১ মাস"
    override val dateToDate = "তারিখ থেকে তারিখ"
    override val stockedProductsCol = "স্টক পণ্য ও পরিমাণ"
    override val purchasePriceCol = "ক্রয়মূল্য"
    override val totalCostCol = "মোট টাকা"
    override val stockedTotalRowLabel = "সর্বমোট স্টক মূল্য"
    override val totalSalesLabel = "মোট বিক্রি"
    override val totalPurchaseLabel = "মোট ক্রয়"
    override val totalProfitLabel = "মোট লাভ"
    override val uploadMonthlyAuditDrive = "মাসিক PDF Drive-এ সেভ করুন"
    override val downloadAuditPdf = "অডিট PDF ডাউনলোড"
    override val noStockedProductsMsg = "বর্তমানে স্টকে কোনো পণ্য নেই।"

    override val directPinChangeTitle = "স্টাফের পিন পরিবর্তন"
    override val optionalInitialPinLabel = "৬–৮ সংখ্যার পিন (ঐচ্ছিক)"
}

object EnglishStrings : AppStrings {
    override val appName = "MR Shop"
    override val appTagline = "Complete Electronics Business Management"
    override val loginTitle = "Sign In"
    override val loginSubtitle = "Offline-first retail & wholesale management"
    override val username = "Username"
    override val password = "Password"
    override val signIn = "Sign In"
    override val continueWithGoogle = "Sign in with Google"
    override val orContinueWith = "OR"
    override val googleLoginHint = "Signing in with Google also connects cloud sync automatically"
    override val googleLoginOfflineMsg = "Internet connection is required to sign in with Google"
    override val googleLoginFailedMsg = "Google Sign-In could not be completed. Please try again."
    override val invalidCredentials = "Invalid username or password"
    override val accountDisabled = "This account has been deactivated"
    override val forcePasswordChangeTitle = "Change Default Password"
    override val forcePasswordChangeMsg = "For security, the administrator must change the default password on first login."
    override val currentPassword = "Current Password"
    override val newPassword = "New Password"
    override val confirmPassword = "Confirm Password"
    override val updatePassword = "Update Password"
    override val passwordMismatch = "Passwords do not match"
    override val passwordTooShort = "Password must be at least 8 characters"
    override val passwordSameAsDefault = "New password must differ from the default password"
    override val logout = "Sign Out"

    override val online = "Online"
    override val offline = "Offline"
    override val syncing = "Syncing..."
    override val synced = "Synced"
    override val pendingSync = "Pending Sync"
    override val failedSync = "Failed Sync"
    override val syncNow = "Sync Now"
    override val lastSync = "Last Sync"
    override val neverSynced = "Never synced"
    override val offlineBannerMsg = "Offline mode active — all transactions are saved safely locally"

    override val navDashboard = "Dashboard"
    override val navPos = "Sales POS"
    override val navProducts = "Products"
    override val navAccounts = "Accounts"
    override val navProfile = "Profile"

    override val welcomeBack = "Welcome back"
    override val filterToday = "Today"
    override val filterLast7Days = "7 Days"
    override val filterLast30Days = "30 Days"
    override val filterThisMonth = "This Month"
    override val filterCustom = "Custom Range"
    override val salesLabel = "Sales"
    override val expensesLabel = "Expenses"
    override val dueLabel = "Due"
    override val profitLabel = "Profit"
    override val totalStockQty = "Total Stock Qty"
    override val stockPurchaseValue = "Stock Purchase Value"
    override val stockSaleValue = "Stock Sale Value"
    override val totalCustomers = "Total Customers"
    override val totalProducts = "Total Products"
    override val salesVsExpenses = "Sales vs Expenses"
    override val profitTrend = "Profit Trend"
    override val bestSellingProducts = "Best-Selling Products"
    override val lowStockProducts = "Low Stock Alerts"
    override val quickActions = "Quick Actions"
    override val newSale = "New Sale"
    override val scanBarcode = "Scan Barcode"
    override val addProduct = "Add Product"
    override val addExpense = "Add Expense"
    override val noDataYet = "No transactions recorded in this period"

    override val productsTitle = "Product Management"
    override val searchProductsHint = "Search by name, SKU, barcode or model..."
    override val allCategories = "All Categories"
    override val allBrands = "All Brands"
    override val editProduct = "Edit Product"
    override val productDetails = "Product Details"
    override val productName = "Product Name"
    override val sku = "SKU"
    override val barcode = "Barcode"
    override val category = "Category"
    override val brand = "Brand"
    override val modelNumber = "Model Number"
    override val purchasePrice = "Purchase Price (৳)"
    override val sellingPrice = "Selling Price (৳)"
    override val wholesalePrice = "Wholesale Price (৳)"
    override val currentStock = "Current Stock"
    override val minStockAlert = "Minimum Stock Alert"
    override val supplier = "Supplier"
    override val warrantyPeriod = "Warranty Period"
    override val serialOrImei = "Serial Number / IMEI"
    override val productStatus = "Status"
    override val description = "Description"
    override val pickImage = "Choose Image"
    override val duplicateBarcodeWarning = "Warning: This barcode is already used by another product!"
    override val deleteProduct = "Delete Product"
    override val deleteBlockedHasHistory = "Product has transaction history so it was deactivated instead of deleted."
    override val importCsv = "Import CSV"
    override val exportCsv = "Export CSV"
    override val bulkImportSuccess = "Products imported successfully"
    override val activeStatus = "Active"
    override val inactiveStatus = "Inactive"
    override val lowStockBadge = "Low Stock"
    override val outOfStockBadge = "Out of Stock"

    override val stockTitle = "Stock Management"
    override val totalItems = "Total Items"
    override val stockIn = "Stock In"
    override val stockOut = "Stock Out"
    override val stockAdjustment = "Stock Adjustment"
    override val purchaseEntry = "Purchase Entry"
    override val productReturn = "Product Return"
    override val damagedProduct = "Damaged Product"
    override val openingStock = "Opening Stock"
    override val stockHistory = "Stock History"
    override val quantity = "Quantity"
    override val unitCost = "Unit Cost (৳)"
    override val notes = "Notes"
    override val negativeStockBlocked = "Insufficient stock (negative stock is disabled)"

    override val posTitle = "Point of Sale"
    override val cartTitle = "Sale Cart"
    override val emptyCartTip = "Search products or scan a barcode to add items"
    override val retailPriceMode = "Retail"
    override val wholesalePriceMode = "Wholesale"
    override val subtotal = "Subtotal"
    override val discount = "Discount (৳)"
    override val grandTotal = "Grand Total"
    override val paidAmount = "Paid Amount"
    override val dueAmount = "Due Amount"
    override val grossProfit = "Gross Profit"
    override val selectCustomer = "Select Customer"
    override val generalCustomer = "General Customer"
    override val walkInManualOption = "Walk-in Customer (Manual)"
    override val walkInNamePlaceholder = "Customer name (blank = Walk-in Customer)"
    override val manualCustomerEntry = "Manual Customer Entry"
    override val customerName = "Customer Name"
    override val phoneNumber = "Phone Number"
    override val address = "Address"
    override val paymentMethod = "Payment Method"
    override val customPaymentMethodHint = "Enter payment method name"
    override val fullPayment = "Full"
    override val partialPayment = "Partial"
    override val duePayment = "Due"
    override val completeSale = "Complete Sale"
    override val salesHistory = "Sales & Invoice History"
    override val invoiceTitle = "Sales Invoice"
    override val invoiceNo = "Invoice No"
    override val dateAndTime = "Date & Time"
    override val unitPrice = "Unit Price"
    override val lineTotal = "Total"
    override val printInvoice = "Print"
    override val downloadPdf = "Download PDF"
    override val sharePdf = "Share PDF"
    override val returnItems = "Return Items"
    override val searchInvoiceHint = "Search invoice # or customer..."

    override val accountsTitle = "Accounts & Reports Hub"
    override val expensesTitle = "Expense Management"
    override val expenseTitleField = "Expense Title"
    override val expenseCategory = "Category"
    override val customCategory = "Custom Category Name"
    override val amount = "Amount (৳)"
    override val receiptImage = "Receipt Image"
    override val expenseBreakdown = "Category Breakdown"
    override val cashBookTitle = "Cash Book"
    override val openingCash = "Opening Cash"
    override val cashIn = "Cash In"
    override val cashOut = "Cash Out"
    override val closingCash = "Closing Cash"
    override val setOpeningCash = "Set Opening Cash"
    override val dueManagementTitle = "Due Management"
    override val customerDue = "Customer Due"
    override val supplierDue = "Supplier Due"
    override val collectDue = "Collect Due"
    override val payDue = "Pay Due"
    override val paymentLedger = "Payment Ledger"
    override val customersTitle = "Customers"
    override val suppliersTitle = "Suppliers"
    override val addCustomer = "Add Customer"
    override val editCustomer = "Edit Customer"
    override val addSupplier = "Add Supplier"
    override val companyName = "Company Name"
    override val totalPurchase = "Total Purchase"
    override val totalPaid = "Total Paid"
    override val totalDue = "Total Due"
    override val transactionHistory = "Transaction History"

    override val reportsTitle = "Business Reports"
    override val dailySalesReport = "Daily Sales Report"
    override val monthlySalesReport = "Monthly Sales Report"
    override val expenseReport = "Expense Report"
    override val profitReport = "Profit & Loss Report"
    override val stockReport = "Stock Report"
    override val productProfitReport = "Product-wise Profit"
    override val bestSellingReport = "Best-Selling Products"
    override val lowStockReport = "Low Stock Report"
    override val customerDueReport = "Customer Due Report"
    override val cashFlowReport = "Cash Flow Report"
    override val netProfit = "Net Profit"
    override val exportPdf = "Export PDF"
    override val exportExcel = "Export Excel / CSV"

    override val profileTitle = "Profile & Settings"
    override val shopProfile = "Shop Profile"
    override val shopName = "Shop Name"
    override val ownerName = "Owner Name"
    override val shopAddress = "Shop Address"
    override val email = "Email"
    override val invoiceFooter = "Invoice Footer Note"
    override val googleSheetsTitle = "Google Sheets Connection"
    override val spreadsheetId = "Spreadsheet ID (optional)"
    override val appsScriptUrl = "Apps Script Web App URL (/exec)"
    override val testConnection = "Test Connection"
    override val connectionConnected = "Connected"
    override val connectionNotConfigured = "Not Configured"
    override val setupWizard = "Setup Wizard"
    override val disconnect = "Disconnect"
    override val syncHistory = "Sync Queue & History"
    override val userManagement = "Users & Permissions"
    override val addUser = "Add User"
    override val roleLabel = "Role"
    override val permissionsLabel = "Permissions"
    override val changePassword = "Change Password"
    override val languageLabel = "Language"
    override val themeLabel = "Theme"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val themeSystem = "System"
    override val allowNegativeStock = "Allow Negative Stock (Admin)"
    override val notificationsTitle = "Notifications"
    override val dataBackupRestore = "Backup & Restore"
    override val backupNow = "Create Backup"
    override val restoreBackup = "Restore Backup"
    override val aboutApp = "About & Security"

    override val save = "Save"
    override val cancel = "Cancel"
    override val delete = "Delete"
    override val edit = "Edit"
    override val close = "Close"
    override val confirm = "Confirm"
    override val retry = "Retry"
    override val permissionDenied = "You do not have permission for this action"
    override val cameraPermissionRationale = "Camera permission is required to scan barcodes."
    override val grantPermission = "Grant Permission"
    override val manualBarcodeHint = "Enter barcode manually..."

    override val googleDriveBackupTitle = "Google Drive Auto Backup"
    override val connectGoogleDrive = "Connect Google Drive"
    override val disconnectGoogleDrive = "Disconnect Drive"
    override val driveConnectedAs = "Connected Account"
    override val driveNotConnected = "Google Drive not connected"
    override val driveFolderLabel = "Folder: MR Shop Backup"
    override val driveStorageUsage = "Drive Storage"
    override val autoBackupLabel = "Auto Backup (Daily / Weekly / Monthly)"
    override val autoBackupScheduleNote = "Keeps latest 30 daily & 12 monthly encrypted backups"
    override val backupFormatLabel = "Backup Format"
    override val backupPassphraseOptional = "Encryption Passphrase (Optional)"
    override val manualBackupNow = "Back Up Now"
    override val backingUpNow = "Encrypting & uploading to Google Drive..."
    override val backupSuccessMsg = "Google Drive backup completed"
    override val backupFailedMsg = "Google Drive backup failed"
    override val backupHistoryTitle = "Drive Backup History"
    override val backupDateLabel = "Date"
    override val backupSizeLabel = "File Size"
    override val backupStatusLabel = "Status"
    override val restoreFromDrive = "Restore"
    override val retentionPolicyNote = "Retains latest 30 daily and 12 monthly backups subject to available Drive storage"

    override val backupDashboardTitle = "Backup & Recovery Dashboard"
    override val openBackupDashboard = "Open Backup & Recovery Dashboard"
    override val firebaseStatusLabel = "Firebase Status"
    override val driveStatusLabel = "Google Drive Status"
    override val lastCloudSyncLabel = "Last Cloud Sync"
    override val lastSuccessfulBackupLabel = "Last Successful Backup"
    override val totalBackupFilesLabel = "Total Backup Files"
    override val totalBackupSizeLabel = "Total Backup Size"
    override val nextScheduledBackupLabel = "Next Scheduled Backup"
    override val connectFirebase = "Connect Firebase with Google"
    override val disconnectFirebase = "Disconnect Firebase"
    override val testCloudConnection = "Test Cloud Connection"
    override val recoveryKeyTitle = "Cross-Device Recovery Key"
    override val recoveryKeySubtitle = "Use your Recovery Passphrase or Key Bundle to decrypt backups after reinstall or on a new phone"
    override val exportRecoveryKey = "Export Recovery Key"
    override val importRecoveryKey = "Import Recovery Key"
    override val syncKeyVaultCloud = "Save Key to Firebase Vault"
    override val recoverKeyFromCloud = "Recover Key from Firebase"
    override val newerRecordsWarningTitle = "Newer Local Data Warning"
    override val newerRecordsWarningBody = "Your device contains records newer than this backup. Are you sure you want to restore? (A local safety backup will be created automatically first.)"
    override val backupProtectedPin = "Protected (Pinned)"
    override val unpinProtection = "Unpin Protection"
    override val adminVerifyTitle = "Administrator Verification"
    override val adminVerifyMsg = "Verify Administrator password or biometric to authorize this sensitive operation."

    override val fingerprintLogin = "Sign in with Fingerprint"
    override val biometricEnrollTitle = "Enable Fingerprint Sign-In?"
    override val biometricEnrollMsg = "Unlock MR Shop faster offline using your device fingerprint or biometric authentication."
    override val biometricEnableNow = "Enable Biometrics"
    override val biometricChangedMsg = "Device biometrics changed. Please sign in with your password to re-enroll securely."
    override val pinLogin = "PIN Sign-In"
    override val pinCodeHint = "Enter 6–8 digit PIN"
    override val setupPinTitle = "Change Security PIN"
    override val securitySettingsTitle = "Security & Biometrics"
    override val enableBiometricGlobal = "Allow Fingerprint / Biometric Login"
    override val enablePinGlobal = "Keep PIN Sign-In Active"
    override val autoLockTimeoutLabel = "Auto-Lock Timeout"
    override val sessionLockedTitle = "Session Locked"
    override val sessionLockedSubtitle = "Verify your identity to resume MR Shop"
    override val unlockWithFingerprint = "Unlock with Fingerprint"
    override val unlockWithPassword = "Unlock with Password"
    override val forgotPassword = "Forgot Password?"
    override val forgotPasswordHelp = "For offline security, ask the Shop Administrator to reset your password or PIN under Users & Permissions."
    override val revokeSessions = "Revoke Sessions & Biometrics"

    override val inventoryWarningTitle = "Inventory Threshold Warning"
    override val inventoryCriticalTitle = "Critical Stock Alert"
    override val inventoryWarningSummary = "Products below have dropped to or below their minimum stock threshold"
    override val configureThreshold = "Set Threshold"
    override val thresholdSettingsTitle = "Minimum Stock Threshold"
    override val defaultMinThresholdLabel = "Minimum Stock Threshold"
    override val thresholdRuleHint = "Warn on Dashboard when stock is at or below this quantity."
    override val useGlobalThresholdLabel = "Override per-product limits with this threshold"
    override val applyThresholdToAllLabel = "Also update existing active products to this limit"
    override val enableDashboardStockAlerts = "Enable Dashboard & Low Stock Alerts"
    override val restockAction = "Restock"
    override val inspectAllAlerts = "Inspect All"
    override val dismissWarning = "Dismiss"
    override val allStockHealthyMsg = "All active products are above their minimum threshold"
    override val activeThresholdAlertsHeader = "Active Threshold Warnings"
    override val recentNotificationHistory = "Notification History"
    override val markAllRead = "Mark All Read"
    override val thresholdUpdatedMsg = "Inventory threshold settings saved"

    override val continuousScanLabel = "Continuous"
    override val scanReadyHint = "Point camera at a QR code or barcode"
    override val doneAndViewCart = "View Cart"
    override val addedToCartPrefix = "Added"
    override val outOfStockMsg = "Out of stock"
    override val stockLimitReachedMsg = "Max available stock reached"
    override val cameraInitErrorMsg = "Camera unavailable. Enter code manually below."

    override val tallyKhataTitle = "Tally Khata"
    override val tallyKhataSubtitle = "Personal credit & payment ledger with exact date, time & purpose"
    override val addTallyPerson = "Add Person"
    override val editTallyPerson = "Edit Person"
    override val tallyPersonNameHint = "Enter full name *"
    override val tallySearchHint = "Search by name or phone..."
    override val totalReceivableLabel = "Total Receivable"
    override val totalPayableAdvanceLabel = "Total Advance / Payable"
    override val totalGivenLabel = "Total Given"
    override val totalReceivedLabel = "Total Received"
    override val netBalanceLabel = "Net Balance"
    override val giveCreditLabel = "Given (Credit)"
    override val receivePaymentLabel = "Received (Paid)"
    override val addTallyEntry = "Add Transaction"
    override val entryPurposeLabel = "Purpose / Reason"
    override val entryPurposeHint = "e.g., Charger credit, Repair bill, Cash loan, Installment..."
    override val entryDateLabel = "Date"
    override val entryTimeLabel = "Time"
    override val tallyNoPersonsMsg = "No persons in Tally Khata yet. Tap 'Add Person' to start."
    override val tallyNoEntriesMsg = "No transactions recorded for this person yet."
    override val deletePersonConfirmMsg = "Delete this person and all of their tally entries?"
    override val entryPurposeRequiredMsg = "Please enter the purpose for this transaction."
    override val settledBadge = "Settled"
    override val receivableBadge = "Receivable"
    override val advanceBadge = "Advance"
    override val tallyPhotoLabel = "Customer Photo"
    override val tallyChooseGallery = "Gallery"
    override val tallyTakePhoto = "Camera"
    override val tallyRemovePhoto = "Remove Photo"
    override val tapToFocusHint = "Tap screen to focus • Pinch or tap zoom"
    override val scannerZoomLabel = "Zoom"

    override val businessAiTitle = "Business AI Assistant"
    override val businessAiSubtitle = "Ask anything — analyzes your live shop data"
    override val aiAskPlaceholder = "Ask any question about your shop..."
    override val aiSend = "Ask AI"
    override val aiClearChat = "Clear Chat"
    override val aiThinking = "Analyzing live shop data..."
    override val aiEmptyWelcome = "Ask me anything about today's sales, profit, expenses, stock alerts, customer dues, or Tally Khata."
    override val aiPromptTodaySummary = "Summarize today's sales and profit"
    override val aiPromptDueReport = "Show customer dues and Tally Khata balances"
    override val aiPromptLowStock = "Which products are low or out of stock?"
    override val aiPromptProfitExpense = "Compare sales, expenses and net profit this month"
    override val aiOfflineWarning = "Internet connection is required for AI analysis. Offline shop operations continue normally."

    override val facebookPageUrlLabel = "Facebook Page URL (for Invoice QR)"
    override val shopLogoLabel = "Shop Logo"
    override val removeLogoLabel = "Remove Logo"
    override val invoiceLanguageLabel = "Invoice Language"
    override val facebookPageQrLabel = "Facebook Page"
    override val thankYouInvoiceMsg = "Thank you for shopping with us!"
    override val returnedLabel = "Returned"
    override val walkInCustomerLabel = "Walk-in Customer"
    override val invoiceItemHeader = "Item"
    override val invoiceQtyHeader = "Qty"
    override val invoicePriceHeader = "Price"
    override val invoiceTotalHeader = "Total"
    override val invoicePaidLabel = "Paid"

    override val mandatoryPinTitle = "Set Security PIN"
    override val mandatoryPinSubtitle = "Create a 6–8 digit PIN to unlock MR Shop anytime online or offline."
    override val confirmPinLabel = "Confirm PIN"
    override val pinLengthError = "PIN must be 6 to 8 digits"
    override val pinMismatchError = "PINs do not match"
    override val currentPinLabel = "Current PIN"
    override val invalidCurrentPinError = "Current PIN is incorrect"
    override val changePinTitle = "Change Security PIN"
    override val forgotPin = "Forgot PIN?"
    override val forgotPinSubtitle = "Verify your Gmail account first to reset your 6–8 digit security PIN."
    override val verifyWithGmail = "Verify with Gmail"
    override val setNewPinTitle = "Set New PIN"
    override val gmailOnlyOnboardingHint = "Sign in with your Gmail account first. Then set a 6–8 digit PIN & optional fingerprint for fast online/offline login."
    override val pinUnlockHint = "Sign in online or offline with your 6–8 digit PIN or Fingerprint"

    override val noticesTitle = "Shop Notices"
    override val noNoticesMsg = "No notices published yet."
    override val sendNotice = "Send Notice"
    override val noticeTitleLabel = "Notice Title *"
    override val noticeMessageLabel = "Message *"
    override val noticeTargetLabel = "Target Role"
    override val noticeTargetAll = "All Staff"
    override val noticeTargetManager = "Managers"
    override val noticeTargetSalesman = "Salesmen"
    override val noticeSentMsg = "Notice published"

    override val auditTitle = "Audit Report"
    override val auditSubtitle = "Stock Purchase Valuation & Period Profit"
    override val last1Month = "Last 1 Month"
    override val dateToDate = "Date to Date"
    override val stockedProductsCol = "Stocked Product & Qty"
    override val purchasePriceCol = "Purchase Price"
    override val totalCostCol = "Total Value"
    override val stockedTotalRowLabel = "Grand Total Stock Value"
    override val totalSalesLabel = "Total Sales"
    override val totalPurchaseLabel = "Total Purchase"
    override val totalProfitLabel = "Total Profit"
    override val uploadMonthlyAuditDrive = "Save Monthly PDF to Drive"
    override val downloadAuditPdf = "Download Audit PDF"
    override val noStockedProductsMsg = "No stocked products available."

    override val directPinChangeTitle = "Change Staff PIN"
    override val optionalInitialPinLabel = "6–8 digit PIN (optional)"
}

fun stringsFor(language: AppLanguage): AppStrings =
    if (language == AppLanguage.BANGLA) BanglaStrings else EnglishStrings
