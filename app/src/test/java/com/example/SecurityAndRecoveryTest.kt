package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MrShopDatabase
import com.example.data.entities.ProductEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.domain.models.AppPermission
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import com.example.domain.models.UserRole
import com.example.sync.SyncManager
import com.example.sync.drive.DriveFileItem
import com.example.sync.drive.DriveRetentionPolicy
import com.example.utils.BackupHelper
import com.example.utils.SecurePreferences
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.security.SecureRandom

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityAndRecoveryTest {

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
    fun `cross-device recovery key bundle and ENC_V2 wrapped DEK decrypt on a brand new device`() {
        val originalDeviceKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val newDeviceKey = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val recoveryPassphrase = "MrShopRecovery#2026"
        val sampleJson = """{"products":[{"name":"OLED TV"}],"sales":[]}"""

        // Encrypt on Device A with MasterKey + Recovery Passphrase
        val encBytes = BackupHelper.encryptBackupBytes(
            plainBytes = sampleJson.toByteArray(Charsets.UTF_8),
            masterKey = originalDeviceKey,
            passphrase = recoveryPassphrase,
            recordCount = 1
        )

        // Device B cannot decrypt with its own mismatched key and no passphrase
        assertTrue(BackupHelper.decryptBackupBytes(encBytes, newDeviceKey, "").isFailure)

        // Device B CAN decrypt via wrapped DEK inside MRSHOP_ENC_V2 using passphrase
        val decrypted = BackupHelper.decryptBackupBytes(encBytes, newDeviceKey, recoveryPassphrase).getOrThrow()
        assertEquals(sampleJson, decrypted.plainBytes.toString(Charsets.UTF_8))
        assertArrayEquals(originalDeviceKey, decrypted.recoveredMasterKey)

        // Export & import standalone MRSHOP_KEY_V1 bundle
        val keyBundleJson = BackupHelper.exportRecoveryKeyBundle(originalDeviceKey, recoveryPassphrase, "Pixel Test")
        assertTrue(BackupHelper.importRecoveryKeyBundle(keyBundleJson, "WrongPass").isFailure)
        val importedKey = BackupHelper.importRecoveryKeyBundle(keyBundleJson, recoveryPassphrase).getOrThrow()
        assertArrayEquals(originalDeviceKey, importedKey)
    }

    @Test
    fun `corrupted tampered or incomplete backups fail verification and preserve existing DB`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user
        repository.saveProduct(
            admin,
            ProductEntity(name = "Existing Safe Product", sellingPrice = 5000.0, currentStock = 3)
        ).getOrThrow()

        val key = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val encBytes = BackupHelper.encryptBackupBytes(
            plainBytes = """{"products":[],"sales":[]}""".toByteArray(Charsets.UTF_8),
            masterKey = key,
            passphrase = "Pass1234"
        )

        // Tamper ciphertext
        val env = JSONObject(encBytes.toString(Charsets.UTF_8))
        val badCt = "AAAA" + env.getString("ciphertext").drop(4)
        env.put("ciphertext", badCt)
        val tamperedRes = BackupHelper.decryptBackupBytes(
            env.toString().toByteArray(Charsets.UTF_8),
            key,
            "Pass1234"
        )
        assertTrue(tamperedRes.isFailure)

        // Wrong expected SHA-256 fails integrity check
        val wrongShaRes = BackupHelper.decryptBackupBytes(
            encBytes,
            key,
            "Pass1234",
            expectedPlainSha256 = "0".repeat(64)
        )
        assertTrue(wrongShaRes.isFailure)

        // Incomplete JSON fails restore and leaves DB untouched
        val badRestore = BackupHelper.restoreFromJson(db, """{"broken":true}""")
        assertTrue(badRestore.isFailure)
        assertEquals(1, db.productDao().getAll().size)
        assertEquals("Existing Safe Product", db.productDao().getAll().first().name)
    }

    @Test
    fun `inspection detects newer local records and restore deduplicates sales without password hashes`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val prod = repository.saveProduct(
            admin,
            ProductEntity(name = "LG Soundbar", purchasePrice = 10000.0, sellingPrice = 14000.0, currentStock = 10)
        ).getOrThrow()
        val sale = repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, 1)),
            invoiceDiscount = 0.0,
            paidAmount = 14000.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "Walk-in",
            manualCustomerPhone = "",
            notes = ""
        ).getOrThrow()

        val oldSnapshot = BackupHelper.buildFullBackupJsonString(db)
        Thread.sleep(15)

        // Newer transaction recorded AFTER snapshot was created
        repository.saveProduct(
            admin,
            ProductEntity(name = "Samsung QLED 55", purchasePrice = 60000.0, sellingPrice = 75000.0, currentStock = 2)
        ).getOrThrow()

        val inspection = BackupHelper.inspectBackupForRestore(db, oldSnapshot, "abcd1234").getOrThrow()
        assertTrue("Expected newer local records to be flagged", inspection.newerLocalRecordsCount >= 1)

        // Re-restoring oldSnapshot with same invoiceNumber must deduplicate sales cleanly
        BackupHelper.restoreFromJson(db, oldSnapshot).getOrThrow()
        assertEquals(1, db.saleDao().getAllSales().count { it.invoiceNumber == sale.invoiceNumber })
        assertFalse(oldSnapshot.contains("passwordHash"))
        assertFalse(oldSnapshot.contains("pinHash"))
    }

    @Test
    fun `retention policy protects pinned backups and never deletes the sole remaining valid backup`() {
        val singleBackup = listOf(
            DriveFileItem(
                id = "only_1",
                name = "mr_shop_backup_daily_1.zip.enc",
                sizeBytes = 50_000L,
                createdTimeMs = 1_000L,
                tier = "DAILY",
                format = "ZIP",
                periodKey = "2026-11-19",
                encrypted = true
            )
        )
        val singlePlan = DriveRetentionPolicy.evaluate(
            existingFiles = singleBackup,
            incomingTier = "DAILY",
            incomingSizeBytes = 60_000L,
            quotaUsedBytes = 90_000L,
            quotaLimitBytes = 100_000L,
            reserveSlotForIncoming = true
        )
        assertTrue("Sole remaining valid backup must never be pruned", singlePlan.filesToDelete.isEmpty())

        // Pinned backup in an overflowing tier is never queued for deletion
        val daily32 = (1..32).map { i ->
            DriveFileItem(
                id = "d_$i",
                name = "mr_shop_daily_$i.json.enc",
                sizeBytes = 10_000L,
                createdTimeMs = i * 1_000L,
                tier = "DAILY",
                format = "JSON",
                periodKey = "p_$i",
                encrypted = true,
                isProtected = (i == 1) // Oldest backup pinned!
            )
        }
        val pinPlan = DriveRetentionPolicy.evaluate(
            existingFiles = daily32,
            incomingTier = "MANUAL",
            incomingSizeBytes = 10_000L,
            quotaUsedBytes = 500_000L,
            quotaLimitBytes = 10_000_000L,
            reserveSlotForIncoming = false
        )
        val deleteIds = pinPlan.filesToDelete.map { it.id }.toSet()
        assertFalse("Pinned backup d_1 must never be deleted", "d_1" in deleteIds)
        assertEquals(setOf("d_2"), deleteIds)
    }

    @Test
    fun `biometric enrollment, PIN login, and admin revocation enforce fail-closed security`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val staff = repository.saveUser(
            actor = admin,
            existingUuid = null,
            username = "cashier1",
            fullName = "Cashier One",
            rawPassword = "CashierPass#1",
            role = UserRole.SALES_STAFF,
            permissions = AppPermission.defaultForRole(UserRole.SALES_STAFF),
            isActive = true
        ).getOrThrow()

        // Enable biometric & set PIN
        repository.setUserBiometricEnabled(staff.uuid, true).getOrThrow()
        assertTrue(repository.loginWithBiometric(staff.uuid) is AuthResult.Success)

        repository.setUserPin(admin, staff.uuid, "246810").getOrThrow()
        assertTrue(repository.loginWithPin("cashier1", "246810") is AuthResult.Success)
        assertTrue(repository.loginWithPin("cashier1", "999999") is AuthResult.Error)

        // Admin revokes sessions & biometrics for staff
        repository.revokeUserSessionsAndBiometrics(admin, staff.uuid).getOrThrow()
        val bioAfterRevoke = repository.loginWithBiometric(staff.uuid)
        assertTrue(bioAfterRevoke is AuthResult.Error)
        val refreshedStaff = db.userDao().findByUuid(staff.uuid)
        assertNotNull(refreshedStaff)
        assertFalse(refreshedStaff!!.biometricEnabled)
        assertTrue(refreshedStaff.sessionRevokedAt > 0L)
    }

    @Test
    fun `large catalog with 2000 products inserts and searches swiftly under low-end budget`() = runTest {
        val bulk = (1..2000).map { idx ->
            ProductEntity(
                name = "Electronics Component #$idx",
                sku = "ELC-$idx",
                barcode = "8800000$idx",
                category = "Parts",
                brand = if (idx % 2 == 0) "Sony" else "Samsung",
                purchasePrice = 100.0 + idx,
                sellingPrice = 150.0 + idx,
                currentStock = 25
            )
        }
        val t0 = System.currentTimeMillis()
        db.productDao().upsertAll(bulk)
        val all = db.productDao().getAll()
        val matched = all.filter { it.barcode == "88000001999" || it.name.contains("#1999") }
        val elapsedMs = System.currentTimeMillis() - t0

        assertEquals(2000, all.size)
        assertEquals(1, matched.size)
        assertTrue("2,000-product insert+filter took too long: ${elapsedMs}ms", elapsedMs < 5000L)
    }
}
