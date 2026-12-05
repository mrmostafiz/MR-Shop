export type LanguageCode = 'bn' | 'en';

export type NavTab =
  | 'dashboard'
  | 'pos'
  | 'products'
  | 'stock'
  | 'accounts'
  | 'tally'
  | 'expenses'
  | 'reports'
  | 'settings';

export type PaymentMethod = 'CASH' | 'BKASH' | 'NAGAD' | 'ROCKET' | 'BANK' | 'CARD' | 'CUSTOM';

export type EntityType =
  | 'PRODUCTS'
  | 'SALES'
  | 'SALE_ITEMS'
  | 'PAYMENTS'
  | 'EXPENSES'
  | 'CUSTOMERS'
  | 'SUPPLIERS'
  | 'STOCK_HISTORY'
  | 'CASH_BOOK'
  | 'TALLY_PERSONS'
  | 'TALLY_ENTRIES'
  | 'AUDIT_LOGS'
  | 'USERS'
  | 'SETTINGS';

export interface Product {
  uuid: string;
  name: string;
  sku: string;
  barcode: string;
  category: string;
  brand: string;
  modelNumber: string;
  purchasePrice: number;
  sellingPrice: number;
  wholesalePrice: number;
  currentStock: number;
  minStockAlert: number;
  supplierName: string;
  warrantyPeriod: string;
  serialOrImei: string;
  status: 'ACTIVE' | 'INACTIVE';
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface Customer {
  uuid: string;
  name: string;
  phone: string;
  address: string;
  totalPurchase: number;
  totalPaid: number;
  totalDue: number;
  isDefault: boolean;
  isActive: boolean;
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface Supplier {
  uuid: string;
  name: string;
  phone: string;
  address: string;
  companyName: string;
  totalPurchased: number;
  totalPaid: number;
  totalDue: number;
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface SaleItem {
  uuid: string;
  saleUuid: string;
  productUuid: string;
  productName: string;
  sku: string;
  quantity: number;
  unitPrice: number;
  purchasePrice: number;
  discount: number;
  lineTotal: number;
  lineProfit: number;
  warrantyPeriod: string;
  serialOrImei: string;
}

export interface Sale {
  uuid: string;
  invoiceNumber: string;
  customerUuid: string;
  customerName: string;
  customerPhone: string;
  subtotal: number;
  discountAmount: number;
  grandTotal: number;
  paidAmount: number;
  dueAmount: number;
  totalPurchaseCost: number;
  grossProfit: number;
  paymentMethod: PaymentMethod | string;
  customPaymentMethod: string;
  notes: string;
  userId: string;
  userName: string;
  saleDate: number;
  createdAt: number;
  updatedAt: number;
  items: SaleItem[];
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface Payment {
  uuid: string;
  referenceType: 'SALE' | 'DUE_COLLECTION' | 'SUPPLIER_PAYMENT' | 'EXPENSE' | 'REFUND';
  referenceUuid: string;
  partyType: 'CUSTOMER' | 'SUPPLIER' | 'EXPENSE';
  partyUuid: string;
  partyName: string;
  amount: number;
  paymentMethod: string;
  customPaymentMethod: string;
  direction: 'IN' | 'OUT';
  notes: string;
  userId: string;
  paymentDate: number;
  createdAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface Expense {
  uuid: string;
  title: string;
  category: string;
  amount: number;
  expenseDate: number;
  paymentMethod: string;
  customPaymentMethod: string;
  description: string;
  userId: string;
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface StockMovement {
  uuid: string;
  productUuid: string;
  productName: string;
  movementType: 'OPENING' | 'STOCK_IN' | 'STOCK_OUT' | 'ADJUSTMENT' | 'PURCHASE' | 'SALE' | 'RETURN' | 'DAMAGED';
  quantityDelta: number;
  stockBefore: number;
  stockAfter: number;
  unitCost: number;
  referenceUuid: string;
  notes: string;
  userId: string;
  createdAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface CashBookEntry {
  uuid: string;
  entryType: 'OPENING' | 'CASH_IN' | 'CASH_OUT';
  sourceType: 'SALE' | 'DUE_COLLECTION' | 'EXPENSE' | 'SUPPLIER_PAYMENT' | 'MANUAL';
  referenceUuid: string;
  description: string;
  amount: number;
  balanceAfter: number;
  entryDate: number;
  userId: string;
  createdAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface TallyPerson {
  uuid: string;
  name: string;
  phone: string;
  address: string;
  photoData?: string;
  notes: string;
  totalGiven: number;
  totalReceived: number;
  netBalance: number;
  lastEntryAt: number;
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface TallyEntry {
  uuid: string;
  personUuid: string;
  personName: string;
  entryType: 'GIVEN' | 'RECEIVED';
  amount: number;
  purpose: string;
  notes: string;
  entryDate: number;
  userId: string;
  createdAt: number;
  updatedAt: number;
  syncStatus: 'PENDING' | 'SYNCED' | 'FAILED';
}

export interface SyncQueueEvent {
  eventUuid: string;
  entityType: EntityType;
  entityUuid: string;
  operation: 'UPSERT' | 'DELETE';
  payloadJson: string;
  userId: string;
  status: 'PENDING' | 'SYNCED' | 'FAILED';
  retryCount: number;
  lastError: string;
  createdAt: number;
  updatedAt: number;
}

export interface ShopSettings {
  shopName: string;
  shopPhone: string;
  shopAddress: string;
  shopLogoData: string;
  facebookPageUrl: string;
  invoiceLanguage: LanguageCode;
  settingsUpdatedAt: number;
  language: LanguageCode;
  appsScriptUrl: string;
  spreadsheetId: string;
  pinEnabled: boolean;
  pinHash: string;
  operatorName: string;
  lastCloudSyncAt: number;
  defaultMinStockThreshold: number;
  useGlobalMinStockThreshold: boolean;
  notifyLowStock: boolean;
  dismissedLowStockSignature: string;
}

export type AccountRole = 'ADMINISTRATOR' | 'MANAGER' | 'CASHIER';

export interface ShopAccount {
  uuid: string;
  username: string;
  fullName: string;
  role: AccountRole;
  passwordHash: string;
  pinHash: string;
  mustChangePassword: boolean;
  isActive: boolean;
  createdAt: number;
  updatedAt: number;
}

export interface ShopState {
  products: Product[];
  customers: Customer[];
  suppliers: Supplier[];
  sales: Sale[];
  payments: Payment[];
  expenses: Expense[];
  stockMovements: StockMovement[];
  cashBook: CashBookEntry[];
  tallyPersons: TallyPerson[];
  tallyEntries: TallyEntry[];
  syncQueue: SyncQueueEvent[];
  accounts?: ShopAccount[];
  settings: ShopSettings;
}
