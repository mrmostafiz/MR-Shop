/**
 * MR Shop - Google Apps Script Configuration
 * Automatically defines all 15 required accounting & backup spreadsheet tabs.
 */
var MR_SHOP_CONFIG = {
  APP_NAME: "MR Shop",
  API_VERSION: "1.0.0",
  SPREADSHEET_ID: "", // Optional: leave blank when script is bound directly to your Spreadsheet
  REQUIRED_SHEETS: [
    "Users",
    "Products",
    "Sales",
    "SaleItems",
    "Payments",
    "Expenses",
    "Customers",
    "Suppliers",
    "Stock",
    "StockHistory",
    "DueAccounts",
    "CashBook",
    "Transactions",
    "AppSettings",
    "AuditLogs"
  ],
  HEADERS: {
    Users: ["uuid", "username", "fullName", "role", "isActive", "createdAt", "updatedAt"],
    Products: ["uuid", "name", "sku", "barcode", "category", "brand", "modelNumber", "purchasePrice", "sellingPrice", "wholesalePrice", "currentStock", "minStockAlert", "supplierName", "warrantyPeriod", "serialOrImei", "status", "updatedAt"],
    Sales: ["uuid", "invoiceNumber", "customerUuid", "customerName", "customerPhone", "subtotal", "discountAmount", "grandTotal", "paidAmount", "dueAmount", "totalPurchaseCost", "grossProfit", "paymentMethod", "userId", "userName", "saleDate", "updatedAt"],
    SaleItems: ["uuid", "saleUuid", "productUuid", "productName", "sku", "quantity", "unitPrice", "purchasePrice", "discount", "lineTotal", "lineProfit", "warrantyPeriod", "serialOrImei"],
    Payments: ["uuid", "referenceType", "referenceUuid", "partyType", "partyName", "amount", "paymentMethod", "direction", "notes", "userId", "paymentDate"],
    Expenses: ["uuid", "title", "category", "amount", "expenseDate", "paymentMethod", "description", "userId", "updatedAt"],
    Customers: ["uuid", "name", "phone", "address", "totalPurchase", "totalPaid", "totalDue", "isActive", "updatedAt"],
    Suppliers: ["uuid", "name", "phone", "address", "companyName", "totalPurchased", "totalPaid", "totalDue", "updatedAt"],
    Stock: ["uuid", "name", "sku", "currentStock", "minStockAlert", "purchasePrice", "sellingPrice", "updatedAt"],
    StockHistory: ["uuid", "productUuid", "productName", "movementType", "quantityDelta", "stockBefore", "stockAfter", "unitCost", "referenceUuid", "notes", "userId", "createdAt"],
    DueAccounts: ["uuid", "partyType", "name", "phone", "totalDue", "updatedAt"],
    CashBook: ["uuid", "entryType", "sourceType", "referenceUuid", "description", "amount", "balanceAfter", "entryDate", "userId"],
    Transactions: ["eventUuid", "entityType", "entityUuid", "operation", "userId", "createdAt", "syncedAt"],
    AppSettings: ["key", "value", "updatedAt"],
    AuditLogs: ["uuid", "userId", "username", "action", "entityType", "entityUuid", "details", "createdAt"]
  }
};
