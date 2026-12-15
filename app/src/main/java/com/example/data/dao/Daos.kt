package com.example.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.entities.AppAlertEntity
import com.example.data.entities.AuditLogEntity
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.DriveBackupRecordEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.ShopNoticeEntity
import com.example.data.entities.StockMovementEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.SyncQueueEntity
import com.example.data.entities.UserEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<UserEntity>>

    @Query("SELECT * FROM users")
    suspend fun getAll(): List<UserEntity>

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun findByUsername(username: String): UserEntity?

    @Query("SELECT * FROM users WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): UserEntity?

    @Query("SELECT COUNT(*) FROM users")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(user: UserEntity): Long

    @Query("DELETE FROM users WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface ProductDao {
    @Query("SELECT * FROM products ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<ProductEntity>>

    @Query("SELECT * FROM products")
    suspend fun getAll(): List<ProductEntity>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): ProductEntity?

    @Query("SELECT * FROM products WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): ProductEntity?

    @Query("SELECT * FROM products WHERE barcode = :barcode AND barcode != '' LIMIT 1")
    suspend fun findByBarcode(barcode: String): ProductEntity?

    @Query(
        """
        SELECT * FROM products
        WHERE status = 'ACTIVE'
          AND (
            (barcode != '' AND (LOWER(TRIM(barcode)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(barcode), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
            OR (sku != '' AND (LOWER(TRIM(sku)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(sku), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
            OR (serialOrImei != '' AND (LOWER(TRIM(serialOrImei)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(serialOrImei), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
          )
        LIMIT 1
        """
    )
    suspend fun findActiveByScanCode(code: String): ProductEntity?

    @Query(
        """
        SELECT * FROM products
        WHERE (barcode != '' AND (LOWER(TRIM(barcode)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(barcode), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
           OR (sku != '' AND (LOWER(TRIM(sku)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(sku), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
           OR (serialOrImei != '' AND (LOWER(TRIM(serialOrImei)) = LOWER(:code) OR LOWER(REPLACE(REPLACE(TRIM(serialOrImei), ' ', ''), '-', '')) = LOWER(REPLACE(REPLACE(TRIM(:code), ' ', ''), '-', ''))))
        ORDER BY CASE WHEN status = 'ACTIVE' THEN 0 ELSE 1 END
        LIMIT 1
        """
    )
    suspend fun findAnyByScanCode(code: String): ProductEntity?

    @Query("SELECT COUNT(*) FROM products WHERE barcode = :barcode AND barcode != '' AND id != :excludeId")
    suspend fun countDuplicateBarcode(barcode: String, excludeId: Long): Int

    @Query("SELECT * FROM products WHERE status = 'ACTIVE' AND currentStock <= minStockAlert ORDER BY currentStock ASC")
    fun observeLowStock(): Flow<List<ProductEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(product: ProductEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(products: List<ProductEntity>)

    @Query("DELETE FROM products WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM products WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("SELECT COUNT(*) FROM sale_items WHERE productId = :productId")
    suspend fun countSalesForProduct(productId: Long): Int

    @Query("SELECT COUNT(*) FROM stock_movements WHERE productId = :productId")
    suspend fun countMovementsForProduct(productId: Long): Int

    @Query("SELECT COUNT(*) FROM products WHERE updatedAt > :sinceMs")
    suspend fun countModifiedAfter(sinceMs: Long): Int
}

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers WHERE isActive = 1 ORDER BY isDefault DESC, name ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers")
    suspend fun getAll(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): CustomerEntity?

    @Query("SELECT * FROM customers WHERE isDefault = 1 LIMIT 1")
    suspend fun findDefault(): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(customer: CustomerEntity): Long

    @Query("UPDATE customers SET isActive = 0, updatedAt = :now WHERE id = :id")
    suspend fun softDelete(id: Long, now: Long)

    @Query("DELETE FROM customers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("SELECT COUNT(*) FROM sales WHERE customerId = :customerId")
    suspend fun countSalesForCustomer(customerId: Long): Int

    @Query("SELECT COUNT(*) FROM customers WHERE updatedAt > :sinceMs")
    suspend fun countModifiedAfter(sinceMs: Long): Int
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY name ASC")
    fun observeAll(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers")
    suspend fun getAll(): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): SupplierEntity?

    @Query("SELECT * FROM suppliers WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): SupplierEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(supplier: SupplierEntity): Long

    @Query("DELETE FROM suppliers WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM suppliers WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface SaleDao {
    @Query("SELECT * FROM sales ORDER BY saleDate DESC")
    fun observeAllSales(): Flow<List<SaleEntity>>

    @Query("SELECT * FROM sales")
    suspend fun getAllSales(): List<SaleEntity>

    @Query("SELECT * FROM sale_items ORDER BY id DESC")
    fun observeAllSaleItems(): Flow<List<SaleItemEntity>>

    @Query("SELECT * FROM sale_items")
    suspend fun getAllSaleItems(): List<SaleItemEntity>

    @Query("SELECT * FROM sale_items WHERE saleId = :saleId")
    suspend fun getItemsForSale(saleId: Long): List<SaleItemEntity>

    @Query("SELECT * FROM sales WHERE id = :saleId LIMIT 1")
    suspend fun findById(saleId: Long): SaleEntity?

    @Query("SELECT * FROM sales WHERE uuid = :uuid LIMIT 1")
    suspend fun findSaleByUuid(uuid: String): SaleEntity?

    @Query("SELECT * FROM sale_items WHERE uuid = :uuid LIMIT 1")
    suspend fun findSaleItemByUuid(uuid: String): SaleItemEntity?

    @Query("SELECT * FROM sales WHERE invoiceNumber = :invoiceNumber LIMIT 1")
    suspend fun findByInvoiceNumber(invoiceNumber: String): SaleEntity?

    @Query("SELECT COUNT(*) FROM sales WHERE updatedAt > :sinceMs")
    suspend fun countModifiedAfter(sinceMs: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSale(sale: SaleEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSaleItems(items: List<SaleItemEntity>)

    @Update
    suspend fun updateSaleItem(item: SaleItemEntity)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments ORDER BY paymentDate DESC")
    fun observeAll(): Flow<List<PaymentEntity>>

    @Query("SELECT * FROM payments")
    suspend fun getAll(): List<PaymentEntity>

    @Query("SELECT * FROM payments WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): PaymentEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(payment: PaymentEntity): Long

    @Query("SELECT COUNT(*) FROM payments WHERE createdAt > :sinceMs")
    suspend fun countCreatedAfter(sinceMs: Long): Int
}

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses ORDER BY expenseDate DESC")
    fun observeAll(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses")
    suspend fun getAll(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(expense: ExpenseEntity): Long

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM expenses WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("SELECT COUNT(*) FROM expenses WHERE updatedAt > :sinceMs")
    suspend fun countModifiedAfter(sinceMs: Long): Int
}

@Dao
interface StockMovementDao {
    @Query("SELECT * FROM stock_movements ORDER BY createdAt DESC LIMIT 500")
    fun observeRecent(): Flow<List<StockMovementEntity>>

    @Query("SELECT * FROM stock_movements")
    suspend fun getAll(): List<StockMovementEntity>

    @Query("SELECT * FROM stock_movements WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): StockMovementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(movement: StockMovementEntity): Long
}

@Dao
interface CashBookDao {
    @Query("SELECT * FROM cash_book_entries ORDER BY entryDate DESC, id DESC LIMIT 500")
    fun observeAll(): Flow<List<CashBookEntryEntity>>

    @Query("SELECT * FROM cash_book_entries")
    suspend fun getAll(): List<CashBookEntryEntity>

    @Query("SELECT * FROM cash_book_entries WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): CashBookEntryEntity?

    @Query("SELECT * FROM cash_book_entries ORDER BY id DESC LIMIT 1")
    suspend fun getLatest(): CashBookEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entry: CashBookEntryEntity): Long
}

@Dao
interface SyncQueueDao {
    @Query("SELECT * FROM sync_queue ORDER BY createdAt DESC LIMIT 300")
    fun observeAll(): Flow<List<SyncQueueEntity>>

    @Query("SELECT * FROM sync_queue WHERE status IN ('PENDING', 'FAILED') ORDER BY createdAt ASC LIMIT :limit")
    suspend fun getPendingBatch(limit: Int = 25): List<SyncQueueEntity>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'PENDING'")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('PENDING', 'FAILED')")
    fun observeUnsyncedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'SYNCING'")
    fun observeSyncingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'SYNCED'")
    fun observeSyncedCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status = 'FAILED'")
    fun observeFailedCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: SyncQueueEntity): Long

    @Query("UPDATE sync_queue SET status = :status, updatedAt = :now WHERE eventUuid IN (:eventUuids)")
    suspend fun updateStatusBatch(eventUuids: List<String>, status: String, now: Long)

    @Query("UPDATE sync_queue SET status = 'FAILED', retryCount = retryCount + 1, lastError = :error, updatedAt = :now WHERE eventUuid IN (:eventUuids)")
    suspend fun markFailedBatch(eventUuids: List<String>, error: String, now: Long)

    @Query("SELECT COUNT(*) FROM sync_queue WHERE status IN ('PENDING', 'FAILED')")
    suspend fun countUnsyncedTotal(): Int

    @Query("UPDATE sync_queue SET status = 'PENDING', updatedAt = :now WHERE status = 'FAILED'")
    suspend fun retryAllFailed(now: Long): Int

    @Query("UPDATE sync_queue SET status = 'PENDING', updatedAt = :now WHERE status = 'FAILED' AND (lastError LIKE '%401%' OR lastError LIKE '%403%' OR lastError LIKE '%Sheets%')")
    suspend fun retrySheetsAuthFailed(now: Long)

    @Query("SELECT COUNT(*) FROM sync_queue WHERE entityUuid = :entityUuid AND status IN ('PENDING', 'SYNCING', 'FAILED')")
    suspend fun countUnsyncedForEntity(entityUuid: String): Int

    @Query("UPDATE sync_queue SET status = 'PENDING', updatedAt = :now WHERE status = 'SYNCING'")
    suspend fun resetStuckSyncing(now: Long)
}

@Dao
interface AuditLogDao {
    @Query("SELECT * FROM audit_logs ORDER BY createdAt DESC LIMIT 200")
    fun observeRecent(): Flow<List<AuditLogEntity>>

    @Query("SELECT * FROM audit_logs")
    suspend fun getAll(): List<AuditLogEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AuditLogEntity): Long
}

@Dao
interface AppAlertDao {
    @Query("SELECT * FROM app_alerts ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<AppAlertEntity>>

    @Query("SELECT COUNT(*) FROM app_alerts WHERE isRead = 0")
    fun observeUnreadCount(): Flow<Int>

    @Query("SELECT * FROM app_alerts WHERE alertKey = :key LIMIT 1")
    suspend fun findByKey(key: String): AppAlertEntity?

    @Query("SELECT * FROM app_alerts WHERE type = 'LOW_STOCK'")
    suspend fun getAllLowStockAlerts(): List<AppAlertEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(alert: AppAlertEntity): Long

    @Update
    suspend fun update(alert: AppAlertEntity)

    @Query("UPDATE app_alerts SET isRead = 1")
    suspend fun markAllRead()

    @Query("DELETE FROM app_alerts WHERE type = 'LOW_STOCK'")
    suspend fun deleteAllLowStockAlerts()

    @Query("DELETE FROM app_alerts WHERE type = 'LOW_STOCK' AND alertKey NOT IN (:activeKeys)")
    suspend fun deleteLowStockAlertsNotIn(activeKeys: List<String>)
}

@Dao
interface DriveBackupDao {
    @Query("SELECT * FROM drive_backups ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<DriveBackupRecordEntity>>

    @Query("SELECT * FROM drive_backups ORDER BY createdAt DESC")
    suspend fun getAll(): List<DriveBackupRecordEntity>

    @Query("SELECT * FROM drive_backups WHERE tier = :tier AND periodKey = :periodKey AND status = 'COMPLETED' LIMIT 1")
    suspend fun findCompletedForPeriod(tier: String, periodKey: String): DriveBackupRecordEntity?

    @Query("SELECT * FROM drive_backups WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): DriveBackupRecordEntity?

    @Query("SELECT * FROM drive_backups WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun findByDriveFileId(driveFileId: String): DriveBackupRecordEntity?

    @Query("UPDATE drive_backups SET isProtected = :isProtected WHERE uuid = :uuid")
    suspend fun updateProtected(uuid: String, isProtected: Boolean)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(record: DriveBackupRecordEntity): Long

    @Query("DELETE FROM drive_backups WHERE driveFileId = :driveFileId")
    suspend fun deleteByDriveFileId(driveFileId: String)

    @Query("DELETE FROM drive_backups WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface TallyPersonDao {
    @Query("SELECT * FROM tally_persons ORDER BY lastEntryAt DESC, name ASC")
    fun observeAll(): Flow<List<com.example.data.entities.TallyPersonEntity>>

    @Query("SELECT * FROM tally_persons")
    suspend fun getAll(): List<com.example.data.entities.TallyPersonEntity>

    @Query("SELECT * FROM tally_persons WHERE id = :id LIMIT 1")
    suspend fun findById(id: Long): com.example.data.entities.TallyPersonEntity?

    @Query("SELECT * FROM tally_persons WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): com.example.data.entities.TallyPersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(person: com.example.data.entities.TallyPersonEntity): Long

    @Query("DELETE FROM tally_persons WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)
}

@Dao
interface TallyEntryDao {
    @Query("SELECT * FROM tally_entries ORDER BY entryDate DESC, id DESC")
    fun observeAll(): Flow<List<com.example.data.entities.TallyEntryEntity>>

    @Query("SELECT * FROM tally_entries WHERE personUuid = :personUuid ORDER BY entryDate DESC, id DESC")
    fun observeForPerson(personUuid: String): Flow<List<com.example.data.entities.TallyEntryEntity>>

    @Query("SELECT * FROM tally_entries WHERE personUuid = :personUuid ORDER BY entryDate ASC, id ASC")
    suspend fun getForPerson(personUuid: String): List<com.example.data.entities.TallyEntryEntity>

    @Query("SELECT * FROM tally_entries")
    suspend fun getAll(): List<com.example.data.entities.TallyEntryEntity>

    @Query("SELECT * FROM tally_entries WHERE uuid = :uuid LIMIT 1")
    suspend fun findByUuid(uuid: String): com.example.data.entities.TallyEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: com.example.data.entities.TallyEntryEntity): Long

    @Query("DELETE FROM tally_entries WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("DELETE FROM tally_entries WHERE personUuid = :personUuid")
    suspend fun deleteByPersonUuid(personUuid: String)
}

@Dao
interface NoticeDao {
    @Query("SELECT * FROM notices ORDER BY createdAt DESC LIMIT 100")
    fun observeAll(): Flow<List<ShopNoticeEntity>>

    @Query("SELECT * FROM notices ORDER BY createdAt DESC")
    suspend fun getAll(): List<ShopNoticeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(notices: List<ShopNoticeEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(notice: ShopNoticeEntity): Long

    @Query("DELETE FROM notices WHERE uuid = :uuid")
    suspend fun deleteByUuid(uuid: String)

    @Query("DELETE FROM notices")
    suspend fun clearAll()
}
