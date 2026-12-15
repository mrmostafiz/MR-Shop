package com.example.data.entities

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["username"], unique = true),
        Index(value = ["uuid"], unique = true)
    ]
)
data class UserEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val username: String,
    val fullName: String,
    val passwordHash: String,
    val role: String,
    val permissionsRaw: String,
    val mustChangePassword: Boolean = false,
    val isActive: Boolean = true,
    val pinHash: String = "",
    val biometricEnabled: Boolean = false,
    val sessionRevokedAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "products",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["name"]),
        Index(value = ["sku"]),
        Index(value = ["barcode"]),
        Index(value = ["category"]),
        Index(value = ["brand"])
    ]
)
data class ProductEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val sku: String = "",
    val barcode: String = "",
    val category: String = "",
    val brand: String = "",
    val modelNumber: String = "",
    val purchasePrice: Double = 0.0,
    val sellingPrice: Double = 0.0,
    val wholesalePrice: Double = 0.0,
    val currentStock: Int = 0,
    val minStockAlert: Int = 5,
    val imageUri: String = "",
    val description: String = "",
    val supplierId: Long? = null,
    val supplierName: String = "",
    val warrantyPeriod: String = "",
    val serialOrImei: String = "",
    val status: String = "ACTIVE", // ACTIVE, INACTIVE
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "customers",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["name"]),
        Index(value = ["phone"])
    ]
)
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val address: String = "",
    val totalPurchase: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalDue: Double = 0.0,
    val isDefault: Boolean = false,
    val isActive: Boolean = true,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "suppliers",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["name"])
    ]
)
data class SupplierEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val address: String = "",
    val companyName: String = "",
    val totalPurchased: Double = 0.0,
    val totalPaid: Double = 0.0,
    val totalDue: Double = 0.0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "sales",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["invoiceNumber"], unique = true),
        Index(value = ["saleDate"]),
        Index(value = ["customerId"])
    ]
)
data class SaleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val invoiceNumber: String,
    val customerId: Long? = null,
    val customerUuid: String = "",
    val customerName: String,
    val customerPhone: String = "",
    val subtotal: Double,
    val discountAmount: Double,
    val grandTotal: Double,
    val paidAmount: Double,
    val dueAmount: Double,
    val totalPurchaseCost: Double,
    val grossProfit: Double,
    val paymentMethod: String,
    val customPaymentMethod: String = "",
    val notes: String = "",
    val userId: String,
    val userName: String,
    val saleDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "sale_items",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["saleId"]),
        Index(value = ["productId"])
    ]
)
data class SaleItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val saleId: Long,
    val saleUuid: String,
    val productId: Long,
    val productUuid: String,
    val productName: String,
    val sku: String = "",
    val quantity: Int,
    val unitPrice: Double,
    val purchasePrice: Double,
    val discount: Double = 0.0,
    val lineTotal: Double,
    val lineProfit: Double,
    val warrantyPeriod: String = "",
    val serialOrImei: String = "",
    val returnedQuantity: Int = 0
)

@Entity(
    tableName = "payments",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["paymentDate"]),
        Index(value = ["partyId"])
    ]
)
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val referenceType: String, // SALE, DUE_COLLECTION, SUPPLIER_PAYMENT, EXPENSE, REFUND
    val referenceUuid: String,
    val partyType: String, // CUSTOMER, SUPPLIER, EXPENSE
    val partyId: Long? = null,
    val partyName: String,
    val amount: Double,
    val paymentMethod: String,
    val customPaymentMethod: String = "",
    val direction: String, // IN, OUT
    val notes: String = "",
    val userId: String,
    val paymentDate: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "expenses",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["expenseDate"]),
        Index(value = ["category"])
    ]
)
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val title: String,
    val category: String,
    val amount: Double,
    val expenseDate: Long = System.currentTimeMillis(),
    val paymentMethod: String,
    val customPaymentMethod: String = "",
    val description: String = "",
    val receiptImageUri: String = "",
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["productId"]),
        Index(value = ["createdAt"])
    ]
)
data class StockMovementEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val productId: Long,
    val productUuid: String,
    val productName: String,
    val movementType: String, // OPENING, STOCK_IN, STOCK_OUT, ADJUSTMENT, PURCHASE, SALE, RETURN, DAMAGED
    val quantityDelta: Int,
    val stockBefore: Int,
    val stockAfter: Int,
    val unitCost: Double,
    val referenceUuid: String = "",
    val notes: String = "",
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "cash_book_entries",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["entryDate"])
    ]
)
data class CashBookEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val entryType: String, // OPENING, CASH_IN, CASH_OUT
    val sourceType: String, // SALE, DUE_COLLECTION, EXPENSE, SUPPLIER_PAYMENT, MANUAL
    val referenceUuid: String = "",
    val description: String,
    val amount: Double,
    val balanceAfter: Double,
    val entryDate: Long = System.currentTimeMillis(),
    val userId: String,
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "sync_queue",
    indices = [
        Index(value = ["eventUuid"], unique = true),
        Index(value = ["status"]),
        Index(value = ["createdAt"])
    ]
)
data class SyncQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val eventUuid: String = UUID.randomUUID().toString(),
    val entityType: String, // USERS, PRODUCTS, SALES, SALE_ITEMS, PAYMENTS, EXPENSES, CUSTOMERS, SUPPLIERS, STOCK_HISTORY, CASH_BOOK, AUDIT_LOGS, SETTINGS
    val entityUuid: String,
    val operation: String, // UPSERT, DELETE
    val payloadJson: String,
    val userId: String,
    val status: String = "PENDING", // PENDING, SYNCING, SYNCED, FAILED
    val retryCount: Int = 0,
    val lastError: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "audit_logs",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["createdAt"])
    ]
)
data class AuditLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val userId: String,
    val username: String,
    val action: String,
    val entityType: String,
    val entityUuid: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "app_alerts",
    indices = [Index(value = ["alertKey"], unique = true)]
)
data class AppAlertEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val alertKey: String,
    val title: String,
    val message: String,
    val type: String, // LOW_STOCK, SALE, SYNC, DUE, BACKUP
    val isRead: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "drive_backups",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["createdAt"])
    ]
)
data class DriveBackupRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val driveFileId: String = "",
    val fileName: String,
    val tier: String, // DAILY, WEEKLY, MONTHLY, MANUAL
    val format: String, // JSON, ZIP
    val periodKey: String = "", // yyyy-MM-dd, yyyy-Www, yyyy-MM
    val fileSizeBytes: Long = 0L,
    val encrypted: Boolean = true,
    val status: String = "COMPLETED", // COMPLETED, FAILED, RESTORED
    val errorMessage: String = "",
    val isProtected: Boolean = false,
    val sha256Checksum: String = "",
    val keyFingerprint: String = "",
    val recordCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tally_persons",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["name"])
    ]
)
data class TallyPersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val name: String,
    val phone: String = "",
    val address: String = "",
    val photoData: String = "",
    val notes: String = "",
    val totalGiven: Double = 0.0,
    val totalReceived: Double = 0.0,
    val netBalance: Double = 0.0,
    val lastEntryAt: Long = System.currentTimeMillis(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "tally_entries",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["personId"]),
        Index(value = ["personUuid"]),
        Index(value = ["entryDate"])
    ]
)
data class TallyEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val personId: Long,
    val personUuid: String,
    val personName: String,
    val entryType: String, // GIVEN (বাকি / দিলাম), RECEIVED (জমা / পেলাম)
    val amount: Double,
    val purpose: String, // কি পারপাসে বাকি বা জমা
    val notes: String = "",
    val entryDate: Long = System.currentTimeMillis(),
    val userId: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val syncStatus: String = "PENDING"
)

@Entity(
    tableName = "notices",
    indices = [
        Index(value = ["uuid"], unique = true),
        Index(value = ["createdAt"])
    ]
)
data class ShopNoticeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uuid: String = UUID.randomUUID().toString(),
    val ownerUid: String = "",
    val title: String,
    val message: String,
    val targetRole: String = "ALL", // ALL, MANAGER, SALES_STAFF
    val senderName: String = "",
    val senderEmail: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
