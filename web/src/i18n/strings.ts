import type { LanguageCode } from '../types';

export interface WebStrings {
  appName: string;
  tagline: string;
  online: string;
  offline: string;
  pendingSync: string;
  syncNow: string;
  navDashboard: string;
  navPos: string;
  navProducts: string;
  navStock: string;
  navAccounts: string;
  navTallyKhata: string;
  navExpenses: string;
  navReports: string;
  navAudit: string;
  navSettings: string;
  todaySales: string;
  netProfit: string;
  totalDue: string;
  lowStockAlerts: string;
  cashBalance: string;
  quickActions: string;
  newSale: string;
  addProduct: string;
  addExpense: string;
  collectDue: string;
  salesVsExpense7d: string;
  recentSales: string;
  lowStockProducts: string;
  noSalesYet: string;
  noLowStock: string;
  searchProductsOrBarcode: string;
  allCategories: string;
  wholesaleMode: string;
  retailMode: string;
  cart: string;
  emptyCart: string;
  customer: string;
  discount: string;
  paidAmount: string;
  dueAmount: string;
  paymentMethod: string;
  notes: string;
  completeSale: string;
  printInvoice: string;
  invoice: string;
  stock: string;
  price: string;
  wholesalePrice: string;
  purchasePrice: string;
  warranty: string;
  serialImei: string;
  sku: string;
  barcode: string;
  category: string;
  brand: string;
  model: string;
  minAlert: string;
  supplier: string;
  save: string;
  cancel: string;
  delete: string;
  edit: string;
  exportCsv: string;
  stockIn: string;
  stockOut: string;
  adjustment: string;
  damaged: string;
  movementHistory: string;
  customers: string;
  suppliers: string;
  cashBook: string;
  addCustomer: string;
  addSupplier: string;
  paySupplier: string;
  cashIn: string;
  cashOut: string;
  openingBalance: string;
  expenseTitle: string;
  amount: string;
  dateFilterToday: string;
  dateFilter7Days: string;
  dateFilterMonth: string;
  dateFilterAll: string;
  grossProfit: string;
  totalExpenses: string;
  totalSales: string;
  purchaseCost: string;
  firebaseCloudSync: string;
  googleSignIn: string;
  signOut: string;
  pullFromCloud: string;
  pushToCloud: string;
  googleSheetsSync: string;
  appsScriptUrl: string;
  spreadsheetId: string;
  testConnection: string;
  backupAndRestore: string;
  downloadJsonBackup: string;
  restoreJsonBackup: string;
  decryptAndroidBackup: string;
  shopSettings: string;
  shopName: string;
  shopPhone: string;
  shopAddress: string;
  pinLock: string;
  enablePin: string;
  enterPin: string;
  unlock: string;
  lockNow: string;
  cameraScan: string;
  stopCamera: string;
  notificationsTitle: string;
  inventoryWarningTitle: string;
  inventoryCriticalTitle: string;
  inventoryWarningSummary: string;
  configureThreshold: string;
  thresholdSettingsTitle: string;
  defaultMinThresholdLabel: string;
  thresholdRuleHint: string;
  useGlobalThresholdLabel: string;
  applyThresholdToAllLabel: string;
  enableDashboardStockAlerts: string;
  restockAction: string;
  inspectAllAlerts: string;
  dismissWarning: string;
  outOfStockBadge: string;
  lowStockBadge: string;
  activeThresholdAlertsHeader: string;
  thresholdUpdatedMsg: string;
  continuousScanLabel: string;
  scanReadyHint: string;
  doneAndViewCart: string;
  addedToCartPrefix: string;
  outOfStockMsg: string;
  stockLimitReachedMsg: string;
  productNotFoundMsg: string;
  switchCameraLabel: string;
  close: string;
  tallyKhataTitle: string;
  tallyKhataSubtitle: string;
  addTallyPerson: string;
  editTallyPerson: string;
  tallyPersonNameHint: string;
  tallySearchHint: string;
  totalReceivableLabel: string;
  totalPayableAdvanceLabel: string;
  totalGivenLabel: string;
  totalReceivedLabel: string;
  netBalanceLabel: string;
  giveCreditLabel: string;
  receivePaymentLabel: string;
  addTallyEntry: string;
  entryPurposeLabel: string;
  entryPurposeHint: string;
  entryDateLabel: string;
  entryTimeLabel: string;
  transactionHistory: string;
  tallyNoPersonsMsg: string;
  tallyNoEntriesMsg: string;
  tallySelectPersonHint: string;
  receivableBadge: string;
  advanceBadge: string;
  settledBadge: string;
  deletePersonConfirmMsg: string;
  tallyAddressLabel: string;
  tallyPhotoLabel: string;
  tallyChoosePhoto: string;
  tallyRemovePhoto: string;
  scanProductLabel: string;
  torchLabel: string;
  aiAssistantTitle: string;
  aiAssistantSubtitle: string;
  aiInputHint: string;
  aiAskButton: string;
  aiAnalyzingMsg: string;
  aiClearChat: string;
  aiExpandLabel: string;
  aiPromptTodayProfit: string;
  aiPromptWhoOwesMost: string;
  aiPromptLowStock: string;
  aiPromptTallySummary: string;
  aiTodaySalesShort: string;
  aiTodayProfitShort: string;
  aiDueShort: string;
  aiTallyShort: string;
  aiLowStockShort: string;
  aiWelcomeHint: string;
  aiRetryLabel: string;
  aiSetupRequiredTitle: string;
  aiSetupRequiredDesc: string;
  aiGeminiKeyLabel: string;
  aiGeminiKeyPlaceholder: string;
  aiAppCheckDebugLabel: string;
  aiAppCheckDebugPlaceholder: string;
  aiRecaptchaSiteKeyLabel: string;
  aiSaveAndRetry: string;
  aiSettingsTitle: string;
  aiClearConfig: string;
  aiModeGeminiKey: string;
  aiModeFirebaseAi: string;
  aiConfigureLabel: string;
  aiShowAdvancedLabel: string;
  shopLogoLabel: string;
  chooseLogoLabel: string;
  removeLogoLabel: string;
  facebookPageUrlLabel: string;
  facebookPageQrLabel: string;
  invoiceLanguageLabel: string;
  invoiceSubtotalLabel: string;
  invoiceDiscountLabel: string;
  invoiceGrandTotalLabel: string;
  invoicePaidLabel: string;
  invoiceDueLabel: string;
  invoiceItemHeader: string;
  invoiceQtyHeader: string;
  invoicePriceHeader: string;
  invoiceTotalHeader: string;
  walkInCustomerLabel: string;
  walkInDropdownOption: string;
  walkInNamePlaceholder: string;
  thankYouInvoiceMsg: string;
  returnedLabel: string;
  loginTitle: string;
  loginSubtitle: string;
  usernameLabel: string;
  passwordLabel: string;
  passwordModeLabel: string;
  pinModeLabel: string;
  signInButton: string;
  keepSignedInLabel: string;
  forgotPasswordLabel: string;
  forgotPasswordHelpMsg: string;
  defaultAdminHintTitle: string;
  defaultAdminHintCreds: string;
  fillDefaultAdminLabel: string;
  invalidCredentialsMsg: string;
  accountDisabledMsg: string;
  defaultPasswordWarningBanner: string;
  changeNowLabel: string;
  accountSecurityTitle: string;
  signedInAsLabel: string;
  logoutAccountLabel: string;
  changePasswordTitle: string;
  currentPasswordLabel: string;
  newPasswordLabel: string;
  confirmPasswordLabel: string;
  optionalPinLabel: string;
  updatePasswordButton: string;
  passwordUpdatedMsg: string;
  passwordMismatchMsg: string;
  passwordTooShortMsg: string;
  staffAccountsTitle: string;
  addStaffAccountLabel: string;
  editStaffAccountLabel: string;
  fullNameLabel: string;
  roleLabel: string;
  roleAdminLabel: string;
  roleManagerLabel: string;
  roleCashierLabel: string;
  activeStatusLabel: string;
  disabledStatusLabel: string;
  usernameRequiredMsg: string;
  usernameTakenMsg: string;
  cannotDeleteSelfMsg: string;
  staffSavedMsg: string;
  continueWithGoogle: string;
  orContinueWith: string;
  googleLoginHint: string;
  googleLoginDesktopHint: string;
  googleLoginOfflineMsg: string;
  googleLoginFailedMsg: string;
  googlePersonalGmailHint: string;
  scannerAutoReadyLabel: string;
  auditReportTitle: string;
  auditSubtitle: string;
  auditLast30DaysLabel: string;
  auditCustomRangeLabel: string;
  auditFromDateLabel: string;
  auditToDateLabel: string;
  auditStockedTableTitle: string;
  auditColProductQty: string;
  auditColPurchasePrice: string;
  auditColTotalValue: string;
  auditTotalStockValueRow: string;
  auditNoStockMsg: string;
  auditTotalSalesLabel: string;
  auditTotalPurchaseLabel: string;
  auditGrossProfitLabel: string;
  auditNetProfitLabel: string;
  auditDownloadPdfBtn: string;
  auditUploadDriveBtn: string;
  auditDriveFolderHint: string;
  mandatoryPinTitle: string;
  mandatoryPinSubtitle: string;
  pinSixToEightHint: string;
  confirmPinLabel: string;
  pinFormatError: string;
  pinMismatchError: string;
  enableBiometricOnLoginLabel: string;
  savePinAndContinueBtn: string;
  forgotPinBtn: string;
  forgotPinVerifyTitle: string;
  forgotPinVerifyDesc: string;
  verifyWithGmailBtn: string;
  newPinLabel: string;
  updatePinBtn: string;
  biometricUnlockBtn: string;
  biometricSettingsTitle: string;
  biometricEnrolledBadge: string;
  biometricEnrollBtn: string;
  changePinSectionTitle: string;
  currentPinLabel: string;
  pinUpdatedSuccessMsg: string;
  staffNewPinLabel: string;
  staffSetPinBtn: string;
  staffChangeGmailBtn: string;
  staffNewGmailLabel: string;
  noticeCenterTitle: string;
  postNoticeTitle: string;
  noticeTitleLabel: string;
  noticeMessageLabel: string;
  noticeTargetRoleLabel: string;
  noticeTargetAll: string;
  noticeTargetManagers: string;
  noticeTargetSalesmen: string;
  publishNoticeBtn: string;
  noNoticesMsg: string;
  cloudAccessSectionTitle: string;
  cloudAllowBtn: string;
  cloudApproveBtn: string;
  cloudBlockBtn: string;
  cloudBlockedDesc: string;
  cloudBlockedTitle: string;
  cloudCancelRequestBtn: string;
  cloudConnectedAdminShopLabel: string;
  cloudConnectShopPromptBtn: string;
  cloudCopiedMsg: string;
  cloudCopyCodeBtn: string;
  cloudCreateOwnShopTab: string;
  cloudDeviceNameLabel: string;
  cloudDevicesTab: string;
  cloudFindShopBtn: string;
  cloudGrantAccessBtn: string;
  cloudInviteStaffGmailTitle: string;
  cloudJoinExistingShopTab: string;
  cloudLeaveAdminShopBtn: string;
  cloudNoDevicesMsg: string;
  cloudNoStaffInvitesMsg: string;
  cloudOwnerEmailOrCodeLabel: string;
  cloudOwnerShopBanner: string;
  cloudPendingApprovalDesc: string;
  cloudPendingApprovalTitle: string;
  cloudPermissionsLabel: string;
  cloudRefreshStatusBtn: string;
  cloudRemoveBtn: string;
  cloudRenameBtn: string;
  cloudRequestedRoleLabel: string;
  cloudRoleSalesmanLabel: string;
  cloudSendJoinRequestBtn: string;
  cloudShopCodeLabel: string;
  cloudShopNotFoundMsg: string;
  cloudShopSetupTitle: string;
  cloudStaffEmailLabel: string;
  cloudStaffTab: string;
  cloudStatusActive: string;
  cloudStatusBlocked: string;
  cloudStatusPending: string;
  cloudStatusRevoked: string;
  cloudSwitchGmailBtn: string;
  cloudThisDeviceBadge: string;
  permissionRestrictedNotice: string;
  customPaymentPlaceholder: string;
  noMatchingGmailPinResetMsg: string;
}

export const bnStrings: WebStrings = {
  appName: 'MR Shop',
  tagline: 'ইলেকট্রনিক্স রিটেইল ও হোলসেল ম্যানেজমেন্ট',
  online: 'অনলাইন',
  offline: 'অফলাইন',
  pendingSync: 'সিঙ্ক বাকি',
  syncNow: 'সিঙ্ক করুন',
  navDashboard: 'ড্যাশবোর্ড',
  navPos: 'বিক্রি / POS',
  navProducts: 'পণ্যসমূহ',
  navStock: 'স্টক',
  navAccounts: 'হিসাব ও বাকি',
  navTallyKhata: 'ট্যালি খাতা',
  navExpenses: 'খরচ',
  navReports: 'রিপোর্ট',
  navAudit: 'অডিট',
  navSettings: 'সেটিংস ও সিঙ্ক',
  todaySales: 'আজকের বিক্রি',
  netProfit: 'নিট লাভ',
  totalDue: 'মোট বাকি',
  lowStockAlerts: 'লো স্টক অ্যালার্ট',
  cashBalance: 'ক্যাশ ব্যালেন্স',
  quickActions: 'দ্রুত কাজ',
  newSale: 'নতুন বিক্রি',
  addProduct: 'পণ্য যোগ',
  addExpense: 'খরচ যোগ',
  collectDue: 'বাকি আদায়',
  salesVsExpense7d: 'গত ৭ দিনের বিক্রি ও খরচ',
  recentSales: 'সাম্প্রতিক বিক্রি',
  lowStockProducts: 'কম স্টক পণ্য',
  noSalesYet: 'এখনো কোনো বিক্রি রেকর্ড হয়নি।',
  noLowStock: 'সব পণ্যের স্টক স্বাভাবিক রয়েছে।',
  searchProductsOrBarcode: 'পণ্যের নাম, SKU বা বারকোড লিখুন/স্ক্যান করুন...',
  allCategories: 'সব ক্যাটাগরি',
  wholesaleMode: 'পাইকারি দর',
  retailMode: 'খুচরা দর',
  cart: 'বিক্রির তালিকা (কার্ট)',
  emptyCart: 'কার্টে কোনো পণ্য নেই। বাম পাশ থেকে পণ্য যোগ করুন।',
  customer: 'ক্রেতা',
  discount: 'ছাড় (৳)',
  paidAmount: 'জমা টাকা (৳)',
  dueAmount: 'বাকি (৳)',
  paymentMethod: 'পেমেন্ট মাধ্যম',
  notes: 'নোট / মন্তব্য',
  completeSale: 'বিক্রি সম্পন্ন করুন',
  printInvoice: 'রিসিট প্রিন্ট',
  invoice: 'ইনভয়েস',
  stock: 'স্টক',
  price: 'বিক্রয় মূল্য',
  wholesalePrice: 'পাইকারি মূল্য',
  purchasePrice: 'ক্রয় মূল্য',
  warranty: 'ওয়ারেন্টি',
  serialImei: 'সিরিয়াল / IMEI',
  sku: 'SKU কোড',
  barcode: 'বারকোড',
  category: 'ক্যাটাগরি',
  brand: 'ব্র্যান্ড',
  model: 'মডেল',
  minAlert: 'সর্বনিম্ন স্টক অ্যালার্ট',
  supplier: 'সাপ্লায়ার',
  save: 'সংরক্ষণ করুন',
  cancel: 'বাতিল',
  delete: 'মুছুন',
  edit: 'সম্পাদনা',
  exportCsv: 'CSV এক্সপোর্ট',
  stockIn: 'স্টক ইন',
  stockOut: 'স্টক আউট',
  adjustment: 'সমন্বয়',
  damaged: 'নষ্ট/ক্ষতি',
  movementHistory: 'স্টক মুভমেন্ট হিস্ট্রি',
  customers: 'ক্রেতারা',
  suppliers: 'সাপ্লায়ার',
  cashBook: 'ক্যাশ বুক',
  addCustomer: 'নতুন ক্রেতা',
  addSupplier: 'নতুন সাপ্লায়ার',
  paySupplier: 'সাপ্লায়ার পেমেন্ট',
  cashIn: 'ক্যাশ জমা',
  cashOut: 'ক্যাশ খরচ',
  openingBalance: 'ওপেনিং ব্যালেন্স',
  expenseTitle: 'খরচের বিবরণ',
  amount: 'পরিমাণ (৳)',
  dateFilterToday: 'আজ',
  dateFilter7Days: '৭ দিন',
  dateFilterMonth: 'এই মাস',
  dateFilterAll: 'সব সময়',
  grossProfit: 'গ্রস লাভ',
  totalExpenses: 'মোট খরচ',
  totalSales: 'মোট বিক্রি',
  purchaseCost: 'ক্রয় খরচ',
  firebaseCloudSync: 'Firebase ক্লাউড সিঙ্ক (Android-এর সাথে যুক্ত)',
  googleSignIn: 'Google দিয়ে সাইন-ইন',
  signOut: 'সাইন আউট',
  pullFromCloud: 'ক্লাউড থেকে ডাটা আনুন',
  pushToCloud: 'ক্লাউডে পাঠান',
  googleSheetsSync: 'Google Sheets (Apps Script) সিঙ্ক',
  appsScriptUrl: 'Apps Script Web App URL',
  spreadsheetId: 'Google Spreadsheet ID',
  testConnection: 'কানেকশন পরীক্ষা',
  backupAndRestore: 'ব্যাকআপ ও রিস্টোর',
  downloadJsonBackup: 'JSON ব্যাকআপ ডাউনলোড',
  restoreJsonBackup: 'JSON ব্যাকআপ রিস্টোর',
  decryptAndroidBackup: 'Android এনক্রিপ্টেড ব্যাকআপ রিস্টোর (.enc/.json)',
  shopSettings: 'দোকানের তথ্য ও সেটিংস',
  shopName: 'দোকানের নাম',
  shopPhone: 'ফোন নম্বর',
  shopAddress: 'ঠিকানা',
  pinLock: 'PIN লক নিরাপত্তা',
  enablePin: 'PIN লক সেট/পরিবর্তন',
  enterPin: 'আপনার ৪-৮ ডিজিটের PIN দিন',
  unlock: 'আনলক করুন',
  lockNow: 'লক করুন',
  cameraScan: 'ক্যামেরা স্ক্যান',
  stopCamera: 'ক্যামেরা বন্ধ',
  notificationsTitle: 'নোটিফিকেশন ও অ্যালার্ট',
  inventoryWarningTitle: 'স্টক সীমা সতর্কতা',
  inventoryCriticalTitle: 'জরুরি স্টক সতর্কতা',
  inventoryWarningSummary: 'নিচের পণ্যগুলোর স্টক নির্ধারিত সর্বনিম্ন সীমার নিচে বা সমান নেমে এসেছে',
  configureThreshold: 'সীমা সেট করুন',
  thresholdSettingsTitle: 'সর্বনিম্ন স্টক সীমা সেটিংস',
  defaultMinThresholdLabel: 'সর্বনিম্ন স্টক সীমা',
  thresholdRuleHint: 'স্টক এই সংখ্যার সমান বা কম হলে ড্যাশবোর্ডে সতর্কতা দেখাবে।',
  useGlobalThresholdLabel: 'সব পণ্যের জন্য এই সর্বজনীন সীমা ব্যবহার করুন',
  applyThresholdToAllLabel: 'সকল সক্রিয় পণ্যের সীমা এখনই আপডেট করুন',
  enableDashboardStockAlerts: 'ড্যাশবোর্ড ও লো-স্টক সতর্কতা চালু রাখুন',
  restockAction: 'স্টক বাড়ান',
  inspectAllAlerts: 'সবগুলো দেখুন',
  dismissWarning: 'বন্ধ করুন',
  outOfStockBadge: 'স্টক শেষ',
  lowStockBadge: 'কম স্টক',
  activeThresholdAlertsHeader: 'সক্রিয় স্টক সীমা সতর্কতা',
  thresholdUpdatedMsg: 'স্টক সীমা সেটিংস সংরক্ষিত হয়েছে',
  continuousScanLabel: 'টানা স্ক্যান',
  scanReadyHint: 'ক্যামেরার ফ্রেমে QR কোড বা বারকোড ধরুন',
  doneAndViewCart: 'কার্ট দেখুন',
  addedToCartPrefix: 'কার্টে যোগ হয়েছে',
  outOfStockMsg: 'স্টক শেষ',
  stockLimitReachedMsg: 'সর্বোচ্চ স্টক সীমা পূর্ণ',
  productNotFoundMsg: 'কোনো পণ্য পাওয়া যায়নি',
  switchCameraLabel: 'ক্যামেরা বদলান',
  close: 'বন্ধ করুন',
  tallyKhataTitle: 'ট্যালি খাতা',
  tallyKhataSubtitle: 'যেকোনো ব্যক্তির বাকি ও জমার বিস্তারিত হিসাব',
  addTallyPerson: 'নতুন ব্যক্তি যোগ',
  editTallyPerson: 'ব্যক্তির তথ্য সম্পাদনা',
  tallyPersonNameHint: 'ব্যক্তির নাম *',
  tallySearchHint: 'ব্যক্তির নাম বা ফোন দিয়ে খুঁজুন...',
  totalReceivableLabel: 'মোট পাবো (বাকি)',
  totalPayableAdvanceLabel: 'মোট দেবো / আগাম',
  totalGivenLabel: 'মোট দিলাম / বাকি',
  totalReceivedLabel: 'মোট পেলাম / জমা',
  netBalanceLabel: 'নিট ব্যালেন্স',
  giveCreditLabel: 'দিলাম (বাকি)',
  receivePaymentLabel: 'পেলাম (জমা)',
  addTallyEntry: 'টাকা যোগ করুন',
  entryPurposeLabel: 'পারপাস / কি কারণে',
  entryPurposeHint: 'যেমন: চার্জার বাকি, নগদ ধার, মেরামত...',
  entryDateLabel: 'তারিখ',
  entryTimeLabel: 'সময়',
  transactionHistory: 'লেনদেনের বিবরণ',
  tallyNoPersonsMsg: 'এখনো কোনো ব্যক্তি যোগ করা হয়নি।',
  tallyNoEntriesMsg: 'এই ব্যক্তির এখনো কোনো লেনদেন নেই।',
  tallySelectPersonHint: 'বিস্তারিত তারিখ, সময় ও পারপাস দেখতে বাম পাশ থেকে একজন ব্যক্তি নির্বাচন করুন।',
  receivableBadge: 'পাবো',
  advanceBadge: 'দেবো',
  settledBadge: 'পরিশোধ',
  deletePersonConfirmMsg: 'এই ব্যক্তি এবং তাঁর সব লেনদেন মুছে ফেলবেন?',
  tallyAddressLabel: 'ঠিকানা',
  tallyPhotoLabel: 'গ্রাহকের ছবি',
  tallyChoosePhoto: 'ছবি নির্বাচন',
  tallyRemovePhoto: 'ছবি মুছুন',
  scanProductLabel: 'স্ক্যান',
  torchLabel: 'ফ্ল্যাশ',
  aiAssistantTitle: 'MR Shop AI',
  aiAssistantSubtitle: 'লাইভ ব্যবসার বিশ্লেষণ',
  aiInputHint: 'ব্যবসা নিয়ে যে কোনো প্রশ্ন লিখুন...',
  aiAskButton: 'জিজ্ঞাসা',
  aiAnalyzingMsg: 'বিশ্লেষণ হচ্ছে...',
  aiClearChat: 'মুছুন',
  aiExpandLabel: 'বড় করুন',
  aiPromptTodayProfit: 'আজকের বিক্রি ও লাভ কত?',
  aiPromptWhoOwesMost: 'কার কাছে কত বাকি আছে?',
  aiPromptLowStock: 'কোন পণ্যগুলো স্টক কম?',
  aiPromptTallySummary: 'ট্যালি খাতার সব হিসাব দেখাও',
  aiTodaySalesShort: 'আজ বিক্রি',
  aiTodayProfitShort: 'নিট লাভ',
  aiDueShort: 'বাকি',
  aiTallyShort: 'ট্যালি',
  aiLowStockShort: 'লো স্টক',
  aiWelcomeHint: 'আপনার দোকানের বিক্রি, লাভ, স্টক, বাকি বা ট্যালি খাতা সম্পর্কে যেকোনো প্রশ্ন করুন।',
  aiRetryLabel: 'আবার চেষ্টা',
  aiSetupRequiredTitle: 'পিসি / ওয়েব AI সেটআপ প্রয়োজন',
  aiSetupRequiredDesc: 'Firebase App Check ওয়েব/পিসির জন্য চালু নেই। সাথে সাথে AI চালাতে Google AI Studio থেকে ফ্রি Gemini API Key অথবা Firebase Web App Check Debug Token দিন:',
  aiGeminiKeyLabel: 'Gemini API Key (দ্রুত সমাধান)',
  aiGeminiKeyPlaceholder: 'AIzaSy... (aistudio.google.com থেকে)',
  aiAppCheckDebugLabel: 'Firebase Web App Check Debug Token (ঐচ্ছিক)',
  aiAppCheckDebugPlaceholder: 'উদাঃ xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx',
  aiRecaptchaSiteKeyLabel: 'Web reCAPTCHA Site Key (ঐচ্ছিক)',
  aiSaveAndRetry: 'সংরক্ষণ করে আবার চেষ্টা করুন',
  aiSettingsTitle: 'MR Shop AI কানেকশন (পিসি ও ওয়েব)',
  aiClearConfig: 'রিসেট করুন',
  aiModeGeminiKey: 'Gemini Key সক্রিয়',
  aiModeFirebaseAi: 'Firebase AI',
  aiConfigureLabel: 'AI সেটআপ',
  aiShowAdvancedLabel: 'Firebase App Check অপশন',
  shopLogoLabel: 'দোকানের লোগো',
  chooseLogoLabel: 'লোগো আপলোড',
  removeLogoLabel: 'লোগো মুছুন',
  facebookPageUrlLabel: 'ফেসবুক পেজ লিংক / URL',
  facebookPageQrLabel: 'ফেসবুক পেজ',
  invoiceLanguageLabel: 'ইনভয়েসের ভাষা',
  invoiceSubtotalLabel: 'সাবটোটাল',
  invoiceDiscountLabel: 'ছাড়',
  invoiceGrandTotalLabel: 'সর্বমোট',
  invoicePaidLabel: 'পরিশোধ',
  invoiceDueLabel: 'বাকি',
  invoiceItemHeader: 'পণ্য',
  invoiceQtyHeader: 'পরিমাণ',
  invoicePriceHeader: 'দর',
  invoiceTotalHeader: 'মোট',
  walkInCustomerLabel: 'সাধারণ ক্রেতা',
  walkInDropdownOption: 'সাধারণ ক্রেতা (ম্যানুয়াল নাম)',
  walkInNamePlaceholder: 'ক্রেতার নাম লিখুন (ফাঁকা = সাধারণ ক্রেতা)',
  thankYouInvoiceMsg: 'কেনাকাটার জন্য ধন্যবাদ!',
  returnedLabel: 'ফেরত',
  loginTitle: 'MR Shop লগইন',
  loginSubtitle: 'আপনার দোকান ম্যানেজমেন্ট অ্যাকাউন্টে প্রবেশ করুন',
  usernameLabel: 'ইউজারনেম',
  passwordLabel: 'পাসওয়ার্ড',
  passwordModeLabel: 'পাসওয়ার্ড',
  pinModeLabel: 'কুইক PIN',
  signInButton: 'লগইন করুন',
  keepSignedInLabel: 'লগইন ধরে রাখুন (Keep signed in)',
  forgotPasswordLabel: 'পাসওয়ার্ড ভুলে গেছেন?',
  forgotPasswordHelpMsg: 'স্টাফ অ্যাকাউন্টের পাসওয়ার্ড ভুলে গেলে অ্যাডমিনিস্ট্রেটর "সেটিংস ও সিঙ্ক > অ্যাকাউন্ট ও নিরাপত্তা" থেকে নতুন পাসওয়ার্ড সেট করে দিতে পারবেন।',
  defaultAdminHintTitle: 'প্রথমবার লগইন তথ্য',
  defaultAdminHintCreds: 'ইউজারনেম: admin • পাসওয়ার্ড: ChangeMe123!',
  fillDefaultAdminLabel: 'বসান',
  invalidCredentialsMsg: 'ইউজারনেম বা পাসওয়ার্ড/PIN সঠিক নয়।',
  accountDisabledMsg: 'এই অ্যাকাউন্টটি নিষ্ক্রিয় করা হয়েছে।',
  defaultPasswordWarningBanner: 'নিরাপত্তার জন্য ডিফল্ট অ্যাডমিন পাসওয়ার্ডটি পরিবর্তন করুন।',
  changeNowLabel: 'পরিবর্তন করুন',
  accountSecurityTitle: 'অ্যাকাউন্ট ও নিরাপত্তা (লগইন)',
  signedInAsLabel: 'লগইন করা অ্যাকাউন্ট',
  logoutAccountLabel: 'লগ আউট',
  changePasswordTitle: 'পাসওয়ার্ড ও কুইক PIN পরিবর্তন',
  currentPasswordLabel: 'বর্তমান পাসওয়ার্ড',
  newPasswordLabel: 'নতুন পাসওয়ার্ড (কমপক্ষে ৬ অক্ষর)',
  confirmPasswordLabel: 'নতুন পাসওয়ার্ড নিশ্চিত করুন',
  optionalPinLabel: 'কুইক PIN (ঐচ্ছিক, ৬-৮ ডিজিট)',
  updatePasswordButton: 'পাসওয়ার্ড আপডেট করুন',
  passwordUpdatedMsg: 'পাসওয়ার্ড সফলভাবে পরিবর্তন হয়েছে।',
  passwordMismatchMsg: 'নতুন পাসওয়ার্ড দুটি মেলেনি।',
  passwordTooShortMsg: 'পাসওয়ার্ড কমপক্ষে ৬ অক্ষরের হতে হবে।',
  staffAccountsTitle: 'স্টাফ অ্যাকাউন্ট ব্যবস্থাপনা',
  addStaffAccountLabel: 'নতুন অ্যাকাউন্ট যোগ করুন',
  editStaffAccountLabel: 'অ্যাকাউন্ট সম্পাদনা',
  fullNameLabel: 'পূর্ণ নাম',
  roleLabel: 'পদবি / ভূমিকা',
  roleAdminLabel: 'অ্যাডমিনিস্ট্রেটর',
  roleManagerLabel: 'ম্যানেজার',
  roleCashierLabel: 'ক্যাশিয়ার',
  activeStatusLabel: 'সক্রিয়',
  disabledStatusLabel: 'নিষ্ক্রিয়',
  usernameRequiredMsg: 'ইউজারনেম ও নাম আবশ্যক।',
  usernameTakenMsg: 'এই ইউজারনেমটি আগে থেকেই আছে।',
  cannotDeleteSelfMsg: 'বর্তমানে লগইন করা অ্যাকাউন্ট মুছা যাবে না।',
  staffSavedMsg: 'অ্যাকাউন্ট সংরক্ষিত হয়েছে।',
  continueWithGoogle: 'Google দিয়ে লগইন করুন',
  orContinueWith: 'অথবা',
  googleLoginHint: 'Google দিয়ে লগইন করলে ক্লাউড সিঙ্কও সাথে সাথে চালু হবে',
  googleLoginDesktopHint: 'ব্রাউজারে Google লগইন খুলবে এবং সম্পন্ন হলে স্বয়ংক্রিয়ভাবে অ্যাপে ফিরে আসবে',
  googleLoginOfflineMsg: 'Google দিয়ে লগইন করতে ইন্টারনেট সংযোগ প্রয়োজন।',
  googleLoginFailedMsg: 'Google লগইন সম্পন্ন হয়নি। আবার চেষ্টা করুন।',
  googlePersonalGmailHint: 'আপনার ব্যক্তিগত Gmail দিয়ে সাইন-ইন করলে অ্যাডমিন বা স্টাফ হিসেবে দোকান ও ক্লাউড সিঙ্ক যুক্ত হবে',
  scannerAutoReadyLabel: 'USB/Bluetooth বারকোড স্ক্যানার অটো-রেডি',
  auditReportTitle: 'দোকান অডিট রিপোর্ট',
  auditSubtitle: 'স্টক মূল্যায়ন, মোট বিক্রি, ক্রয় ও নিট লাভের পূর্ণ অডিট',
  auditLast30DaysLabel: 'গত ১ মাস',
  auditCustomRangeLabel: 'তারিখ অনুযায়ী',
  auditFromDateLabel: 'শুরুর তারিখ',
  auditToDateLabel: 'শেষ তারিখ',
  auditStockedTableTitle: 'স্টকে থাকা পণ্যের মূল্যায়ন তালিকা',
  auditColProductQty: 'পণ্য ও স্টক পরিমাণ',
  auditColPurchasePrice: 'ক্রয়মূল্য',
  auditColTotalValue: 'মোট মূল্য',
  auditTotalStockValueRow: 'মোট স্টক মূল্য',
  auditNoStockMsg: 'এই মুহূর্তে স্টকে কোনো পণ্য নেই।',
  auditTotalSalesLabel: 'মোট বিক্রি',
  auditTotalPurchaseLabel: 'মোট ক্রয়',
  auditGrossProfitLabel: 'গ্রস লাভ',
  auditNetProfitLabel: 'নিট লাভ',
  auditDownloadPdfBtn: 'PDF ডাউনলোড',
  auditUploadDriveBtn: 'Google Drive সিঙ্ক',
  auditDriveFolderHint: 'প্রতি মাসের ১ থেকে শেষ তারিখের অডিট PDF স্বয়ংক্রিয়ভাবে Google Drive-এর Reports / <Month Year> ফোল্ডারে সেভ হয়',
  mandatoryPinTitle: 'আপনার ৬-৮ ডিজিটের PIN সেট করুন',
  mandatoryPinSubtitle: 'অনলাইন ও অফলাইনে দ্রুত লগইনের জন্য প্রথমবার Gmail লগইনের পর ৬ থেকে ৮ সংখ্যার PIN সেট করা বাধ্যতামূলক।',
  pinSixToEightHint: '৬-৮ সংখ্যার PIN লিখুন',
  confirmPinLabel: 'PIN নিশ্চিত করুন',
  pinFormatError: 'PIN অবশ্যই ৬ থেকে ৮ সংখ্যার (শুধু ডিজিট) হতে হবে।',
  pinMismatchError: 'দুটি PIN মেলেনি। আবার লিখুন।',
  enableBiometricOnLoginLabel: 'ফিঙ্গারপ্রিন্ট / বায়োমেট্রিক দিয়ে দ্রুত আনলক চালু করুন',
  savePinAndContinueBtn: 'PIN সংরক্ষণ করে চালিয়ে যান',
  forgotPinBtn: 'PIN ভুলে গেছেন?',
  forgotPinVerifyTitle: 'Gmail যাচাই করে PIN রিসেট',
  forgotPinVerifyDesc: 'নতুন ৬-৮ ডিজিটের PIN সেট করতে প্রথমে আপনার ব্যক্তিগত Gmail ভেরিফাই করুন।',
  verifyWithGmailBtn: 'Gmail দিয়ে যাচাই করুন',
  newPinLabel: 'নতুন ৬-৮ ডিজিটের PIN',
  updatePinBtn: 'PIN আপডেট করুন',
  biometricUnlockBtn: 'ফিঙ্গারপ্রিন্ট / বায়োমেট্রিক দিয়ে খুলুন',
  biometricSettingsTitle: 'ফিঙ্গারপ্রিন্ট / বায়োমেট্রিক আনলক',
  biometricEnrolledBadge: 'বায়োমেট্রিক সক্রিয়',
  biometricEnrollBtn: 'বায়োমেট্রিক যুক্ত করুন',
  changePinSectionTitle: 'অ্যাকাউন্ট PIN পরিবর্তন (৬-৮ ডিজিট)',
  currentPinLabel: 'বর্তমান PIN',
  pinUpdatedSuccessMsg: 'PIN সফলভাবে আপডেট হয়েছে।',
  staffNewPinLabel: 'স্টাফের নতুন ৬-৮ ডিজিটের PIN',
  staffSetPinBtn: 'PIN পরিবর্তন',
  staffChangeGmailBtn: 'Gmail বদলান',
  staffNewGmailLabel: 'নতুন ব্যক্তিগত Gmail',
  noticeCenterTitle: 'দোকান নোটিশ বোর্ড',
  postNoticeTitle: 'স্টাফদের জন্য নতুন নোটিশ পাঠান',
  noticeTitleLabel: 'নোটিশের শিরোনাম',
  noticeMessageLabel: 'নোটিশের বিস্তারিত বার্তা লিখুন...',
  noticeTargetRoleLabel: 'যাদের জন্য',
  noticeTargetAll: 'সবাই (সকল স্টাফ)',
  noticeTargetManagers: 'শুধু ম্যানেজার',
  noticeTargetSalesmen: 'শুধু সেলসম্যান',
  publishNoticeBtn: 'নোটিশ প্রকাশ করুন',
  noNoticesMsg: 'এখনো কোনো নোটিশ প্রকাশ করা হয়নি।',
  cloudAccessSectionTitle: 'টিম Gmail অ্যাক্সেস ও ডিভাইস ম্যানেজমেন্ট',
  cloudAllowBtn: 'অনুমতি দিন',
  cloudApproveBtn: 'অ্যাপ্রুভ করুন',
  cloudBlockBtn: 'ব্লক করুন',
  cloudBlockedDesc: 'অ্যাডমিনিস্ট্রেটর এই ডিভাইস বা Gmail অ্যাকাউন্টের অ্যাক্সেস সাময়িকভাবে বন্ধ করেছেন।',
  cloudBlockedTitle: 'দোকান অ্যাক্সেস ব্লক বা বাতিল করা হয়েছে',
  cloudCancelRequestBtn: 'অনুরোধ বাতিল করুন',
  cloudConnectedAdminShopLabel: 'অ্যাডমিন দোকানের সাথে যুক্ত',
  cloudConnectShopPromptBtn: 'দোকান পরিবর্তন / যুক্ত করুন',
  cloudCopiedMsg: 'কপি হয়েছে!',
  cloudCopyCodeBtn: 'কোড কপি',
  cloudCreateOwnShopTab: 'নিজের দোকান (Admin)',
  cloudDeviceNameLabel: 'এই ডিভাইসের নাম',
  cloudDevicesTab: 'যুক্ত ডিভাইস',
  cloudFindShopBtn: 'খুঁজুন',
  cloudGrantAccessBtn: 'অ্যাক্সেস দিন ও সংরক্ষণ করুন',
  cloudInviteStaffGmailTitle: 'ম্যানেজার বা সেলসম্যানের ব্যক্তিগত Gmail যুক্ত করুন ও পারমিশন ঠিক করুন',
  cloudJoinExistingShopTab: 'দোকানে যোগ দিন (স্টাফ)',
  cloudLeaveAdminShopBtn: 'এই দোকান থেকে বের হন',
  cloudNoDevicesMsg: 'এখনো কোনো ডিভাইস রেজিস্টার হয়নি।',
  cloudNoStaffInvitesMsg: 'এখনো কোনো স্টাফ Gmail যুক্ত বা অনুরোধ করেনি।',
  cloudOwnerEmailOrCodeLabel: 'অ্যাডমিনের Gmail অথবা শপ কোড',
  cloudOwnerShopBanner: 'আপনি এই দোকানের মূল অ্যাডমিন (মালিক)',
  cloudPendingApprovalDesc: 'আপনার যোগদানের অনুরোধ অ্যাডমিনের অনুমোদনের অপেক্ষায় রয়েছে। অ্যাডমিন অ্যাপ থেকে অ্যাপ্রুভ করলে স্ট্যাটাস রিফ্রেশ করুন।',
  cloudPendingApprovalTitle: 'অ্যাডমিন অনুমোদনের অপেক্ষায়',
  cloudPermissionsLabel: 'কাজের অনুমতি (Permissions)',
  cloudRefreshStatusBtn: 'স্ট্যাটাস রিফ্রেশ করুন',
  cloudRemoveBtn: 'মুছুন',
  cloudRenameBtn: 'নাম বদলান',
  cloudRequestedRoleLabel: 'কাজের পদবি',
  cloudRoleSalesmanLabel: 'সেলসম্যান',
  cloudSendJoinRequestBtn: 'যোগদানের অনুরোধ পাঠান',
  cloudShopCodeLabel: 'শপ কোড',
  cloudShopNotFoundMsg: 'এই Gmail বা শপ কোডে কোনো দোকান পাওয়া যায়নি।',
  cloudShopSetupTitle: 'দোকান নির্বাচন ও সংযোগ',
  cloudStaffEmailLabel: 'স্টাফের Gmail',
  cloudStaffTab: 'স্টাফ ও রোল',
  cloudStatusActive: 'সক্রিয়',
  cloudStatusBlocked: 'ব্লকড',
  cloudStatusPending: 'অপেক্ষমাণ',
  cloudStatusRevoked: 'বাতিল',
  cloudSwitchGmailBtn: 'অন্য Gmail দিয়ে সাইন ইন করুন',
  cloudThisDeviceBadge: 'এই ডিভাইস',
  permissionRestrictedNotice: 'আপনার রোলের জন্য এই সেকশনের অনুমতি নেই। প্রয়োজনে অ্যাডমিনের সাথে যোগাযোগ করুন।',
  customPaymentPlaceholder: 'কাস্টম পেমেন্ট মাধ্যম লিখুন...',
  noMatchingGmailPinResetMsg: 'এই Gmail-এর সাথে কোনো সক্রিয় অ্যাকাউন্ট মিলেনি।',
};

export const enStrings: WebStrings = {
  appName: 'MR Shop',
  tagline: 'Electronics Retail & Wholesale Management',
  online: 'Online',
  offline: 'Offline',
  pendingSync: 'Pending Sync',
  syncNow: 'Sync Now',
  navDashboard: 'Dashboard',
  navPos: 'POS / Sales',
  navProducts: 'Products',
  navStock: 'Stock',
  navAccounts: 'Accounts & Due',
  navTallyKhata: 'Tally Khata',
  navExpenses: 'Expenses',
  navReports: 'Reports',
  navAudit: 'Audit',
  navSettings: 'Settings & Sync',
  todaySales: "Today's Sales",
  netProfit: 'Net Profit',
  totalDue: 'Total Due',
  lowStockAlerts: 'Low Stock Alerts',
  cashBalance: 'Cash Balance',
  quickActions: 'Quick Actions',
  newSale: 'New Sale',
  addProduct: 'Add Product',
  addExpense: 'Add Expense',
  collectDue: 'Collect Due',
  salesVsExpense7d: 'Last 7 Days Sales vs Expense',
  recentSales: 'Recent Sales',
  lowStockProducts: 'Low Stock Products',
  noSalesYet: 'No sales recorded yet.',
  noLowStock: 'All products have healthy stock levels.',
  searchProductsOrBarcode: 'Search name, SKU, or scan barcode...',
  allCategories: 'All Categories',
  wholesaleMode: 'Wholesale',
  retailMode: 'Retail',
  cart: 'Sale Cart',
  emptyCart: 'Cart is empty. Select products to sell.',
  customer: 'Customer',
  discount: 'Discount (৳)',
  paidAmount: 'Paid (৳)',
  dueAmount: 'Due (৳)',
  paymentMethod: 'Payment Method',
  notes: 'Notes',
  completeSale: 'Complete Sale',
  printInvoice: 'Print Invoice',
  invoice: 'Invoice',
  stock: 'Stock',
  price: 'Selling Price',
  wholesalePrice: 'Wholesale Price',
  purchasePrice: 'Purchase Price',
  warranty: 'Warranty',
  serialImei: 'Serial / IMEI',
  sku: 'SKU',
  barcode: 'Barcode',
  category: 'Category',
  brand: 'Brand',
  model: 'Model',
  minAlert: 'Min Stock Alert',
  supplier: 'Supplier',
  save: 'Save',
  cancel: 'Cancel',
  delete: 'Delete',
  edit: 'Edit',
  exportCsv: 'Export CSV',
  stockIn: 'Stock In',
  stockOut: 'Stock Out',
  adjustment: 'Adjustment',
  damaged: 'Damaged',
  movementHistory: 'Stock Movement History',
  customers: 'Customers',
  suppliers: 'Suppliers',
  cashBook: 'Cash Book',
  addCustomer: 'Add Customer',
  addSupplier: 'Add Supplier',
  paySupplier: 'Pay Supplier',
  cashIn: 'Cash In',
  cashOut: 'Cash Out',
  openingBalance: 'Opening Balance',
  expenseTitle: 'Expense Title',
  amount: 'Amount (৳)',
  dateFilterToday: 'Today',
  dateFilter7Days: '7 Days',
  dateFilterMonth: 'This Month',
  dateFilterAll: 'All Time',
  grossProfit: 'Gross Profit',
  totalExpenses: 'Total Expenses',
  totalSales: 'Total Sales',
  purchaseCost: 'Purchase Cost',
  firebaseCloudSync: 'Firebase Cloud Sync (Shared with Android)',
  googleSignIn: 'Sign in with Google',
  signOut: 'Sign Out',
  pullFromCloud: 'Pull Cloud Data',
  pushToCloud: 'Push Pending',
  googleSheetsSync: 'Google Sheets (Apps Script) Sync',
  appsScriptUrl: 'Apps Script Web App URL',
  spreadsheetId: 'Google Spreadsheet ID',
  testConnection: 'Test Connection',
  backupAndRestore: 'Backup & Restore',
  downloadJsonBackup: 'Download JSON Backup',
  restoreJsonBackup: 'Restore JSON Backup',
  decryptAndroidBackup: 'Restore Encrypted Android Backup',
  shopSettings: 'Shop Info & Settings',
  shopName: 'Shop Name',
  shopPhone: 'Phone Number',
  shopAddress: 'Address',
  pinLock: 'PIN Lock Security',
  enablePin: 'Set / Change PIN',
  enterPin: 'Enter 4-8 digit PIN',
  unlock: 'Unlock',
  lockNow: 'Lock Now',
  cameraScan: 'Camera Scan',
  stopCamera: 'Stop Camera',
  notificationsTitle: 'Notifications & Alerts',
  inventoryWarningTitle: 'Inventory Threshold Warning',
  inventoryCriticalTitle: 'Critical Stock Alert',
  inventoryWarningSummary: 'Products below have dropped to or below their minimum stock threshold',
  configureThreshold: 'Set Threshold',
  thresholdSettingsTitle: 'Minimum Stock Threshold',
  defaultMinThresholdLabel: 'Minimum Stock Threshold',
  thresholdRuleHint: 'Warn on Dashboard when stock is at or below this quantity.',
  useGlobalThresholdLabel: 'Override per-product limits with this threshold',
  applyThresholdToAllLabel: 'Also update existing active products to this limit',
  enableDashboardStockAlerts: 'Enable Dashboard & Low Stock Alerts',
  restockAction: 'Restock',
  inspectAllAlerts: 'Inspect All',
  dismissWarning: 'Dismiss',
  outOfStockBadge: 'Out of Stock',
  lowStockBadge: 'Low Stock',
  activeThresholdAlertsHeader: 'Active Threshold Warnings',
  thresholdUpdatedMsg: 'Threshold settings saved',
  continuousScanLabel: 'Continuous',
  scanReadyHint: 'Point camera at a QR code or barcode',
  doneAndViewCart: 'View Cart',
  addedToCartPrefix: 'Added',
  outOfStockMsg: 'Out of stock',
  stockLimitReachedMsg: 'Max available stock reached',
  productNotFoundMsg: 'Product not found',
  switchCameraLabel: 'Switch Camera',
  close: 'Close',
  tallyKhataTitle: 'Tally Khata',
  tallyKhataSubtitle: 'Personal ledger with purpose, date & time',
  addTallyPerson: 'Add Person',
  editTallyPerson: 'Edit Person',
  tallyPersonNameHint: 'Person Name *',
  tallySearchHint: 'Search by name or phone...',
  totalReceivableLabel: 'Total Receivable',
  totalPayableAdvanceLabel: 'Total Payable / Advance',
  totalGivenLabel: 'Total Given',
  totalReceivedLabel: 'Total Received',
  netBalanceLabel: 'Net Balance',
  giveCreditLabel: 'Given (Due)',
  receivePaymentLabel: 'Received',
  addTallyEntry: 'Add Transaction',
  entryPurposeLabel: 'Purpose / Reason',
  entryPurposeHint: 'e.g. Charger credit, Cash loan, Repair...',
  entryDateLabel: 'Date',
  entryTimeLabel: 'Time',
  transactionHistory: 'Transaction Details',
  tallyNoPersonsMsg: 'No people added yet.',
  tallyNoEntriesMsg: 'No transactions recorded yet.',
  tallySelectPersonHint: 'Select a person to inspect full dates, times, and purposes.',
  receivableBadge: 'Receivable',
  advanceBadge: 'Payable',
  settledBadge: 'Settled',
  deletePersonConfirmMsg: 'Delete this person and all their ledger entries?',
  tallyAddressLabel: 'Address',
  tallyPhotoLabel: 'Customer Photo',
  tallyChoosePhoto: 'Choose Photo',
  tallyRemovePhoto: 'Remove Photo',
  scanProductLabel: 'Scan',
  torchLabel: 'Flash',
  aiAssistantTitle: 'MR Shop AI',
  aiAssistantSubtitle: 'Live Business Analyst',
  aiInputHint: 'Ask anything about your business...',
  aiAskButton: 'Ask',
  aiAnalyzingMsg: 'Analyzing...',
  aiClearChat: 'Clear',
  aiExpandLabel: 'Expand',
  aiPromptTodayProfit: "What is today's sales and net profit?",
  aiPromptWhoOwesMost: 'Who owes the most customer due?',
  aiPromptLowStock: 'Which products are low or out of stock?',
  aiPromptTallySummary: 'Summarize Tally Khata balances and recent entries',
  aiTodaySalesShort: 'Today',
  aiTodayProfitShort: 'Profit',
  aiDueShort: 'Due',
  aiTallyShort: 'Tally',
  aiLowStockShort: 'Low Stock',
  aiWelcomeHint: 'Ask any question about sales, profit, stock alerts, customer dues, or Tally Khata.',
  aiRetryLabel: 'Retry',
  aiSetupRequiredTitle: 'PC / Web AI Setup Required',
  aiSetupRequiredDesc: 'Firebase Web App Check is not registered for this domain yet. Enter a free Gemini API Key (from Google AI Studio) or a Firebase Web App Check Debug Token to enable AI:',
  aiGeminiKeyLabel: 'Gemini API Key (Recommended for PC)',
  aiGeminiKeyPlaceholder: 'AIzaSy... (from aistudio.google.com)',
  aiAppCheckDebugLabel: 'Firebase Web App Check Debug Token (Optional)',
  aiAppCheckDebugPlaceholder: 'e.g. xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx',
  aiRecaptchaSiteKeyLabel: 'Web reCAPTCHA Site Key (Optional)',
  aiSaveAndRetry: 'Save & Retry',
  aiSettingsTitle: 'MR Shop AI Connection (PC & Web)',
  aiClearConfig: 'Clear',
  aiModeGeminiKey: 'Gemini Key Active',
  aiModeFirebaseAi: 'Firebase AI',
  aiConfigureLabel: 'AI Setup',
  aiShowAdvancedLabel: 'Firebase App Check Options',
  shopLogoLabel: 'Shop Logo',
  chooseLogoLabel: 'Upload Logo',
  removeLogoLabel: 'Remove Logo',
  facebookPageUrlLabel: 'Facebook Page URL',
  facebookPageQrLabel: 'Facebook Page',
  invoiceLanguageLabel: 'Invoice Language',
  invoiceSubtotalLabel: 'Subtotal',
  invoiceDiscountLabel: 'Discount',
  invoiceGrandTotalLabel: 'Grand Total',
  invoicePaidLabel: 'Paid',
  invoiceDueLabel: 'Due',
  invoiceItemHeader: 'Item',
  invoiceQtyHeader: 'Qty',
  invoicePriceHeader: 'Price',
  invoiceTotalHeader: 'Total',
  walkInCustomerLabel: 'Walk-in Customer',
  walkInDropdownOption: 'Walk-in Customer (Manual)',
  walkInNamePlaceholder: 'Customer name (blank = Walk-in Customer)',
  thankYouInvoiceMsg: 'Thank you for shopping with us!',
  returnedLabel: 'Returned',
  loginTitle: 'MR Shop Sign In',
  loginSubtitle: 'Sign in to manage your shop, sales & Tally Khata',
  usernameLabel: 'Username',
  passwordLabel: 'Password',
  passwordModeLabel: 'Password',
  pinModeLabel: 'Quick PIN',
  signInButton: 'Sign In',
  keepSignedInLabel: 'Keep me signed in',
  forgotPasswordLabel: 'Forgot password?',
  forgotPasswordHelpMsg: 'If a staff password is forgotten, an Administrator can reset it under Settings & Sync > Account & Security.',
  defaultAdminHintTitle: 'First-time Default Admin',
  defaultAdminHintCreds: 'Username: admin • Password: ChangeMe123!',
  fillDefaultAdminLabel: 'Fill',
  invalidCredentialsMsg: 'Invalid username or password/PIN.',
  accountDisabledMsg: 'This account has been disabled.',
  defaultPasswordWarningBanner: 'For security, please change the default administrator password.',
  changeNowLabel: 'Change Now',
  accountSecurityTitle: 'Account & Security (App Login)',
  signedInAsLabel: 'Signed in as',
  logoutAccountLabel: 'Log Out',
  changePasswordTitle: 'Change Password & Quick PIN',
  currentPasswordLabel: 'Current Password',
  newPasswordLabel: 'New Password (min 6 chars)',
  confirmPasswordLabel: 'Confirm New Password',
  optionalPinLabel: 'Quick PIN (Optional, 6-8 digits)',
  updatePasswordButton: 'Update Password',
  passwordUpdatedMsg: 'Password updated successfully.',
  passwordMismatchMsg: 'New passwords do not match.',
  passwordTooShortMsg: 'Password must be at least 6 characters.',
  staffAccountsTitle: 'Staff Account Management',
  addStaffAccountLabel: 'Add Staff Account',
  editStaffAccountLabel: 'Edit Account',
  fullNameLabel: 'Full Name',
  roleLabel: 'Role',
  roleAdminLabel: 'Administrator',
  roleManagerLabel: 'Manager',
  roleCashierLabel: 'Cashier',
  activeStatusLabel: 'Active',
  disabledStatusLabel: 'Disabled',
  usernameRequiredMsg: 'Username and full name are required.',
  usernameTakenMsg: 'Username is already taken.',
  cannotDeleteSelfMsg: 'Cannot delete the currently signed-in account.',
  staffSavedMsg: 'Account saved.',
  continueWithGoogle: 'Sign in with Google',
  orContinueWith: 'OR',
  googleLoginHint: 'Signing in with Google also connects cloud sync automatically',
  googleLoginDesktopHint: 'Opens Google Sign-In in your browser and returns to the app automatically',
  googleLoginOfflineMsg: 'Internet connection is required to sign in with Google.',
  googleLoginFailedMsg: 'Google Sign-In could not be completed. Please try again.',
  googlePersonalGmailHint: 'Sign in with your personal Gmail as Shop Owner (Admin) or team member to sync data & devices',
  scannerAutoReadyLabel: 'USB/Bluetooth Barcode Scanner Auto-Ready',
  auditReportTitle: 'Shop Audit Report',
  auditSubtitle: 'Stocked inventory valuation, period sales, purchases & net profit',
  auditLast30DaysLabel: 'Last 1 Month',
  auditCustomRangeLabel: 'Date to Date',
  auditFromDateLabel: 'From Date',
  auditToDateLabel: 'To Date',
  auditStockedTableTitle: 'In-Stock Products Valuation',
  auditColProductQty: 'Product & Stock Qty',
  auditColPurchasePrice: 'Purchase Price',
  auditColTotalValue: 'Total Value',
  auditTotalStockValueRow: 'Total Stock Value',
  auditNoStockMsg: 'No products currently in stock.',
  auditTotalSalesLabel: 'Total Sales',
  auditTotalPurchaseLabel: 'Total Purchase',
  auditGrossProfitLabel: 'Gross Profit',
  auditNetProfitLabel: 'Net Profit',
  auditDownloadPdfBtn: 'Download PDF',
  auditUploadDriveBtn: 'Sync to Google Drive',
  auditDriveFolderHint: 'Completed monthly Audit PDFs (1st to last day) auto-archive to Google Drive > Reports / <Month Year>',
  mandatoryPinTitle: 'Set Your 6–8 Digit PIN',
  mandatoryPinSubtitle: 'A 6 to 8 digit PIN is required after first Gmail sign-in so you can unlock both online and offline.',
  pinSixToEightHint: 'Enter 6–8 digit PIN',
  confirmPinLabel: 'Confirm PIN',
  pinFormatError: 'PIN must be 6 to 8 numeric digits.',
  pinMismatchError: 'PINs do not match. Please try again.',
  enableBiometricOnLoginLabel: 'Enable fingerprint / biometric quick unlock',
  savePinAndContinueBtn: 'Save PIN & Continue',
  forgotPinBtn: 'Forgot PIN?',
  forgotPinVerifyTitle: 'Verify Gmail to Reset PIN',
  forgotPinVerifyDesc: 'Verify your personal Gmail first to set a new 6–8 digit PIN.',
  verifyWithGmailBtn: 'Verify with Gmail',
  newPinLabel: 'New 6–8 digit PIN',
  updatePinBtn: 'Update PIN',
  biometricUnlockBtn: 'Unlock with Fingerprint / Biometric',
  biometricSettingsTitle: 'Fingerprint / Biometric Unlock',
  biometricEnrolledBadge: 'Biometric Active',
  biometricEnrollBtn: 'Enroll Biometric',
  changePinSectionTitle: 'Change Account PIN (6–8 digits)',
  currentPinLabel: 'Current PIN',
  pinUpdatedSuccessMsg: 'PIN updated successfully.',
  staffNewPinLabel: 'New 6–8 digit PIN for staff',
  staffSetPinBtn: 'Change PIN',
  staffChangeGmailBtn: 'Change Gmail',
  staffNewGmailLabel: 'New personal Gmail',
  noticeCenterTitle: 'Shop Notice Board',
  postNoticeTitle: 'Send Notice to Staff',
  noticeTitleLabel: 'Notice title',
  noticeMessageLabel: 'Write notice message for your team...',
  noticeTargetRoleLabel: 'Audience',
  noticeTargetAll: 'All Staff',
  noticeTargetManagers: 'Managers Only',
  noticeTargetSalesmen: 'Salesmen Only',
  publishNoticeBtn: 'Publish Notice',
  noNoticesMsg: 'No notices posted yet.',
  cloudAccessSectionTitle: 'Team Gmail Access & Device Management',
  cloudAllowBtn: 'Allow',
  cloudApproveBtn: 'Approve',
  cloudBlockBtn: 'Block',
  cloudBlockedDesc: 'The Shop Owner has blocked or revoked access for this Gmail account or device.',
  cloudBlockedTitle: 'Shop Access Blocked or Revoked',
  cloudCancelRequestBtn: 'Cancel Request',
  cloudConnectedAdminShopLabel: 'Connected to Admin Shop',
  cloudConnectShopPromptBtn: 'Switch / Connect Shop',
  cloudCopiedMsg: 'Copied!',
  cloudCopyCodeBtn: 'Copy Code',
  cloudCreateOwnShopTab: 'Own Shop (Admin)',
  cloudDeviceNameLabel: 'This Device Name',
  cloudDevicesTab: 'Devices',
  cloudFindShopBtn: 'Find Shop',
  cloudGrantAccessBtn: 'Grant Access & Save',
  cloudInviteStaffGmailTitle: 'Add personal Gmail for a Manager or Salesman and control permissions',
  cloudJoinExistingShopTab: 'Join Shop (Staff)',
  cloudLeaveAdminShopBtn: 'Leave Connected Shop',
  cloudNoDevicesMsg: 'No devices registered yet.',
  cloudNoStaffInvitesMsg: 'No staff Gmail invites or requests yet.',
  cloudOwnerEmailOrCodeLabel: 'Admin Gmail or Shop Code',
  cloudOwnerShopBanner: 'You are the Shop Owner (Administrator)',
  cloudPendingApprovalDesc: 'Your join request is waiting for the Shop Owner to approve. Tap Refresh once approved.',
  cloudPendingApprovalTitle: 'Waiting for Admin Approval',
  cloudPermissionsLabel: 'Allowed Permissions',
  cloudRefreshStatusBtn: 'Refresh Status',
  cloudRemoveBtn: 'Remove',
  cloudRenameBtn: 'Rename',
  cloudRequestedRoleLabel: 'Requested Role',
  cloudRoleSalesmanLabel: 'Salesman',
  cloudSendJoinRequestBtn: 'Send Join Request',
  cloudShopCodeLabel: 'Shop Code',
  cloudShopNotFoundMsg: 'No shop found for this Gmail or Shop Code.',
  cloudShopSetupTitle: 'Shop Setup & Team Connection',
  cloudStaffEmailLabel: 'Staff Gmail',
  cloudStaffTab: 'Staff & Roles',
  cloudStatusActive: 'Active',
  cloudStatusBlocked: 'Blocked',
  cloudStatusPending: 'Pending',
  cloudStatusRevoked: 'Revoked',
  cloudSwitchGmailBtn: 'Switch / Sign in with another Gmail',
  cloudThisDeviceBadge: 'This Device',
  permissionRestrictedNotice: 'Your role does not have permission for this section. Contact the Shop Owner.',
  customPaymentPlaceholder: 'Custom payment method...',
  noMatchingGmailPinResetMsg: 'No active account matches this verified Gmail.',
};

export function getStrings(lang: LanguageCode): WebStrings {
  return lang === 'bn' ? bnStrings : enStrings;
}

export function formatBdt(amount: number): string {
  const safe = Number.isFinite(amount) ? amount : 0;
  return `৳${safe.toLocaleString('en-BD', {
    minimumFractionDigits: safe % 1 === 0 ? 0 : 2,
    maximumFractionDigits: 2,
  })}`;
}

export function formatDate(ts: number, lang: LanguageCode): string {
  return new Date(ts).toLocaleDateString(lang === 'bn' ? 'bn-BD' : 'en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  });
}

export function formatTime(ts: number, lang: LanguageCode): string {
  return new Date(ts).toLocaleTimeString(lang === 'bn' ? 'bn-BD' : 'en-US', {
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function formatDateTime(ts: number, lang: LanguageCode): string {
  return new Date(ts).toLocaleString(lang === 'bn' ? 'bn-BD' : 'en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}

export function localizeInvoiceCustomerName(rawName: string, lang: LanguageCode): string {
  const lower = (rawName ?? '').trim().toLowerCase();
  const isWalkIn =
    !lower ||
    lower === 'walk-in' ||
    lower === 'walk in' ||
    lower === 'walk-in customer' ||
    lower === 'general customer' ||
    lower.includes('সাধারণ ক্রেতা') ||
    lower.includes('সাধারন ক্রেতা') ||
    lower.includes('সাধারণ কাষ্টমার') ||
    lower.includes('সাধারন কাষ্টমার') ||
    lower.includes('general customer (');
  if (isWalkIn) {
    return lang === 'bn' ? 'সাধারণ ক্রেতা' : 'Walk-in Customer';
  }
  return rawName;
}

export function localizePaymentMethod(
  method: string,
  customMethod: string,
  lang: LanguageCode
): string {
  const upper = (method ?? '').trim().toUpperCase();
  if ((upper === 'CUSTOM' || upper === 'OTHER') && customMethod.trim()) {
    return customMethod.trim();
  }
  if (lang === 'bn') {
    switch (upper) {
      case 'CASH':
        return 'ক্যাশ';
      case 'BKASH':
        return 'বিকাশ';
      case 'NAGAD':
        return 'নগদ';
      case 'ROCKET':
        return 'রকেট';
      case 'BANK':
      case 'BANK_TRANSFER':
        return 'ব্যাংক';
      case 'CARD':
        return 'কার্ড';
      case 'CUSTOM':
      case 'OTHER':
        return customMethod.trim() || 'অন্যান্য';
      default:
        return customMethod.trim() || method || 'ক্যাশ';
    }
  }
  switch (upper) {
    case 'CASH':
      return 'Cash';
    case 'BKASH':
      return 'bKash';
    case 'NAGAD':
      return 'Nagad';
    case 'ROCKET':
      return 'Rocket';
    case 'BANK':
    case 'BANK_TRANSFER':
      return 'Bank';
    case 'CARD':
      return 'Card';
    case 'CUSTOM':
    case 'OTHER':
      return customMethod.trim() || 'Custom';
    default:
      return customMethod.trim() || method || 'Cash';
  }
}
