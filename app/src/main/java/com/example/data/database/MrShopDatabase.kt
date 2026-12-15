package com.example.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.dao.AppAlertDao
import com.example.data.dao.AuditLogDao
import com.example.data.dao.CashBookDao
import com.example.data.dao.CustomerDao
import com.example.data.dao.DriveBackupDao
import com.example.data.dao.ExpenseDao
import com.example.data.dao.NoticeDao
import com.example.data.dao.PaymentDao
import com.example.data.dao.ProductDao
import com.example.data.dao.SaleDao
import com.example.data.dao.StockMovementDao
import com.example.data.dao.SupplierDao
import com.example.data.dao.SyncQueueDao
import com.example.data.dao.TallyEntryDao
import com.example.data.dao.TallyPersonDao
import com.example.data.dao.UserDao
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
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.entities.UserEntity

@Database(
    entities = [
        UserEntity::class,
        ProductEntity::class,
        CustomerEntity::class,
        SupplierEntity::class,
        SaleEntity::class,
        SaleItemEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        StockMovementEntity::class,
        CashBookEntryEntity::class,
        SyncQueueEntity::class,
        AuditLogEntity::class,
        AppAlertEntity::class,
        DriveBackupRecordEntity::class,
        TallyPersonEntity::class,
        TallyEntryEntity::class,
        ShopNoticeEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class MrShopDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun productDao(): ProductDao
    abstract fun customerDao(): CustomerDao
    abstract fun supplierDao(): SupplierDao
    abstract fun saleDao(): SaleDao
    abstract fun paymentDao(): PaymentDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun stockMovementDao(): StockMovementDao
    abstract fun cashBookDao(): CashBookDao
    abstract fun syncQueueDao(): SyncQueueDao
    abstract fun auditLogDao(): AuditLogDao
    abstract fun appAlertDao(): AppAlertDao
    abstract fun driveBackupDao(): DriveBackupDao
    abstract fun tallyPersonDao(): TallyPersonDao
    abstract fun tallyEntryDao(): TallyEntryDao
    abstract fun noticeDao(): NoticeDao

    suspend fun clearBusinessDataForShopSwitch() {
        withTransaction {
            val sql = openHelper.writableDatabase
            val tables = listOf(
                "sale_items",
                "sales",
                "payments",
                "stock_movements",
                "cash_book_entries",
                "tally_entries",
                "tally_persons",
                "expenses",
                "products",
                "customers",
                "suppliers",
                "sync_queue",
                "audit_logs",
                "app_alerts",
                "notices"
            )
            tables.forEach { table ->
                sql.execSQL("DELETE FROM `$table`")
            }
        }
        invalidationTracker.refreshVersionsAsync()
    }

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `drive_backups` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uuid` TEXT NOT NULL,
                        `driveFileId` TEXT NOT NULL,
                        `fileName` TEXT NOT NULL,
                        `tier` TEXT NOT NULL,
                        `format` TEXT NOT NULL,
                        `periodKey` TEXT NOT NULL,
                        `fileSizeBytes` INTEGER NOT NULL,
                        `encrypted` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_drive_backups_uuid` ON `drive_backups` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_drive_backups_createdAt` ON `drive_backups` (`createdAt`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `users` ADD COLUMN `pinHash` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `users` ADD COLUMN `biometricEnabled` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `users` ADD COLUMN `sessionRevokedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `drive_backups` ADD COLUMN `isProtected` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `drive_backups` ADD COLUMN `sha256Checksum` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `drive_backups` ADD COLUMN `keyFingerprint` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `drive_backups` ADD COLUMN `recordCount` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tally_persons` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uuid` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `phone` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `totalGiven` REAL NOT NULL,
                        `totalReceived` REAL NOT NULL,
                        `netBalance` REAL NOT NULL,
                        `lastEntryAt` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tally_persons_uuid` ON `tally_persons` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tally_persons_name` ON `tally_persons` (`name`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tally_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uuid` TEXT NOT NULL,
                        `personId` INTEGER NOT NULL,
                        `personUuid` TEXT NOT NULL,
                        `personName` TEXT NOT NULL,
                        `entryType` TEXT NOT NULL,
                        `amount` REAL NOT NULL,
                        `purpose` TEXT NOT NULL,
                        `notes` TEXT NOT NULL,
                        `entryDate` INTEGER NOT NULL,
                        `userId` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        `syncStatus` TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_tally_entries_uuid` ON `tally_entries` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tally_entries_personId` ON `tally_entries` (`personId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tally_entries_personUuid` ON `tally_entries` (`personUuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tally_entries_entryDate` ON `tally_entries` (`entryDate`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tally_persons` ADD COLUMN `address` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `tally_persons` ADD COLUMN `photoData` TEXT NOT NULL DEFAULT ''")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `notices` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `uuid` TEXT NOT NULL,
                        `ownerUid` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `message` TEXT NOT NULL,
                        `targetRole` TEXT NOT NULL,
                        `senderName` TEXT NOT NULL,
                        `senderEmail` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_notices_uuid` ON `notices` (`uuid`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_notices_createdAt` ON `notices` (`createdAt`)")
            }
        }

        @Volatile
        private var INSTANCE: MrShopDatabase? = null

        fun getInstance(context: Context): MrShopDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    MrShopDatabase::class.java,
                    "mr_shop_offline.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
