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
  navExpenses: string;
  navReports: string;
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
  navExpenses: 'খরচ',
  navReports: 'রিপোর্ট',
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
  navExpenses: 'Expenses',
  navReports: 'Reports',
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

export function formatDateTime(ts: number, lang: LanguageCode): string {
  return new Date(ts).toLocaleString(lang === 'bn' ? 'bn-BD' : 'en-GB', {
    day: '2-digit',
    month: 'short',
    year: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  });
}
