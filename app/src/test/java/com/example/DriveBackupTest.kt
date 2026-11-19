package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MrShopDatabase
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ProductEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import com.example.sync.SyncManager
import com.example.sync.drive.DriveFileItem
import com.example.sync.drive.DriveRetentionPolicy
import com.example.utils.BackupHelper
import com.example.utils.SecurePreferences
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DriveBackupTest {

    private lateinit var context: Context
    private lateinit var db: MrShopDatabase
    private lateinit var prefs: SecurePreferences
    private lateinit var syncManager: SyncManager
    private lateinit var repository: ShopRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MrShopDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = SecurePreferences(context)
        syncManager = SyncManager(context)
        repository = ShopRepository(context, db, prefs, syncManager)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `encrypted JSON and ZIP backups round-trip and exclude password hashes`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val prod = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Sony Bravia 43\" TV",
                sku = "SONY-43X",
                barcode = "8809988776655",
                purchasePrice = 32000.0,
                sellingPrice = 38500.0,
                currentStock = 4
            )
        ).getOrThrow()

        val cust = repository.saveCustomer(
            actor = admin,
            customer = CustomerEntity(name = "Karim Electronics", phone = "01811000000")
        ).getOrThrow()

        repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, quantity = 1)),
            invoiceDiscount = 500.0,
            paidAmount = 38000.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = cust,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = "Warranty 2 years"
        ).getOrThrow()

        val json = BackupHelper.buildFullBackupJsonString(db)
        assertFalse("Password hash must never appear in backup JSON", json.contains("passwordHash"))
        assertTrue(json.contains("Sony Bravia"))
        assertTrue(json.contains("Karim Electronics"))

        val masterKey = ByteArray(32).also { SecureRandom().nextBytes(it) }

        // Test encrypted JSON round-trip with master key
        val encJson = BackupHelper.encryptBackupBytes(json.toByteArray(Charsets.UTF_8), masterKey, "")
        val decJson = BackupHelper.decryptBackupBytes(encJson, masterKey, "").getOrThrow().plainBytes.toString(Charsets.UTF_8)
        assertEquals(json, decJson)

        // Test encrypted ZIP round-trip with PBKDF2 passphrase
        val zipBytes = BackupHelper.createBackupZipBytes(json, tier = "DAILY", periodKey = "2026-11-19")
        val encZip = BackupHelper.encryptBackupBytes(zipBytes, masterKey, "ShopSecret#2026")
        assertTrue(BackupHelper.decryptBackupBytes(encZip, masterKey, "WrongPass").isFailure)
        val decZip = BackupHelper.decryptBackupBytes(encZip, masterKey, "ShopSecret#2026").getOrThrow().plainBytes
        val extractedJson = BackupHelper.extractBackupJsonFromZipBytes(decZip).getOrThrow()
        assertEquals(json, extractedJson)

        // Restore into a fresh database
        val restoreDb = Room.inMemoryDatabaseBuilder(context, MrShopDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        try {
            val restoredCount = BackupHelper.restoreFromJson(restoreDb, extractedJson).getOrThrow()
            assertTrue(restoredCount >= 4)
            assertEquals(1, restoreDb.productDao().getAll().size)
            assertEquals(1, restoreDb.saleDao().getAllSales().size)
            assertEquals(1, restoreDb.saleDao().getAllSaleItems().size)
            assertEquals(1, restoreDb.cashBookDao().getAll().size)
        } finally {
            restoreDb.close()
        }
    }

    @Test
    fun `retention policy keeps latest 30 daily and 12 monthly backups and respects quota`() {
        val dailyFiles = (1..33).map { idx ->
            DriveFileItem(
                id = "d_$idx",
                name = "mr_shop_backup_daily_$idx.zip.enc",
                sizeBytes = 100_000L,
                createdTimeMs = idx * 86_400_000L,
                tier = "DAILY",
                format = "ZIP",
                periodKey = "2026-10-$idx",
                encrypted = true
            )
        }
        val monthlyFiles = (1..14).map { idx ->
            DriveFileItem(
                id = "m_$idx",
                name = "mr_shop_backup_monthly_$idx.zip.enc",
                sizeBytes = 200_000L,
                createdTimeMs = idx * 2_592_000_000L,
                tier = "MONTHLY",
                format = "ZIP",
                periodKey = "2025-$idx",
                encrypted = true
            )
        }

        // Before uploading a new DAILY backup:
        // keep 29 existing DAILY (delete 33 - 29 = 4 oldest: d_1..d_4)
        // keep 12 existing MONTHLY (delete 14 - 12 = 2 oldest: m_1..m_2)
        val plan = DriveRetentionPolicy.evaluate(
            existingFiles = dailyFiles + monthlyFiles,
            incomingTier = "DAILY",
            incomingSizeBytes = 100_000L,
            quotaUsedBytes = 5_000_000L,
            quotaLimitBytes = 15_000_000_000L,
            reserveSlotForIncoming = true
        )
        assertFalse(plan.insufficientStorage)
        val deletedIds = plan.filesToDelete.map { it.id }.toSet()
        assertEquals(setOf("d_1", "d_2", "d_3", "d_4", "m_1", "m_2"), deletedIds)

        // When Drive storage quota is nearly full, flag insufficientStorage if freeing everything isn't enough
        val tightPlan = DriveRetentionPolicy.evaluate(
            existingFiles = listOf(dailyFiles.last()),
            incomingTier = "MANUAL",
            incomingSizeBytes = 500_000L,
            quotaUsedBytes = 1_000_000L,
            quotaLimitBytes = 1_200_000L,
            reserveSlotForIncoming = true
        )
        assertTrue(tightPlan.insufficientStorage)
    }
}
