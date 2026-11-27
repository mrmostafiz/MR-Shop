package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MrShopDatabase
import com.example.data.entities.ProductEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.domain.models.InventoryAlertHelper
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import com.example.domain.models.StockMovementType
import com.example.sync.SyncManager
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.ShopRecordCloud
import com.example.utils.SecurePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DashboardThresholdNotificationTest {

    private lateinit var context: Context
    private lateinit var db: MrShopDatabase
    private lateinit var prefs: SecurePreferences
    private lateinit var syncManager: SyncManager
    private lateinit var repository: ShopRepository
    private lateinit var firebaseRepo: FirebaseSyncRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MrShopDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = SecurePreferences(context)
        syncManager = SyncManager(context)
        repository = ShopRepository(context, db, prefs, syncManager)
        firebaseRepo = FirebaseSyncRepository(context)
        runBlocking {
            prefs.setInventoryThresholdSettings(
                defaultThreshold = 5,
                useGlobalThreshold = false,
                notifyLowStock = true
            )
            prefs.setDismissedLowStockSignature("")
        }
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `pos sale below threshold creates LOW_STOCK alert and exposes dashboard summary`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val router = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "TP-Link Archer C6",
                purchasePrice = 2400.0,
                sellingPrice = 3200.0,
                currentStock = 6,
                minStockAlert = 3
            )
        ).getOrThrow()

        // Initially healthy (6 > 3)
        var summary = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertFalse(summary.isBannerVisible)
        assertTrue(db.appAlertDao().observeAll().first().none { it.type == "LOW_STOCK" })

        // Sell 4 units -> stock drops to 2 (<= 3)
        repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(product = router, quantity = 4)),
            invoiceDiscount = 0.0,
            paidAmount = 12800.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = ""
        ).getOrThrow()

        summary = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertTrue(summary.isBannerVisible)
        assertEquals(0, summary.outOfStockCount)
        assertEquals(1, summary.lowStockOnlyCount)
        assertEquals(1, summary.items.size)
        assertEquals(1, summary.items.first().deficit)

        val lowAlerts = db.appAlertDao().observeAll().first().filter { it.type == "LOW_STOCK" }
        assertEquals(1, lowAlerts.size)
        assertTrue(lowAlerts.first().title.contains("TP-Link Archer C6"))
    }

    @Test
    fun `restocking above threshold resolves LOW_STOCK alert and hides dashboard banner`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val cable = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Type-C Braided Cable",
                purchasePrice = 120.0,
                sellingPrice = 250.0,
                currentStock = 2,
                minStockAlert = 4
            )
        ).getOrThrow()

        assertTrue(db.appAlertDao().observeAll().first().any { it.type == "LOW_STOCK" })
        assertTrue(InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot()).isBannerVisible)

        // Restock +10 -> 12 (> 4)
        repository.recordStockMovementAtomic(
            actor = admin,
            productId = cable.id,
            movementType = StockMovementType.STOCK_IN,
            quantity = 10,
            unitCost = 120.0
        ).getOrThrow()

        assertTrue(db.appAlertDao().observeAll().first().none { it.type == "LOW_STOCK" })
        val summaryAfter = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertFalse(summaryAfter.isBannerVisible)
        assertTrue(summaryAfter.items.isEmpty())
    }

    @Test
    fun `global threshold override flags products immediately and applyToAll updates sync queue`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val mouse = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Logitech Mouse",
                purchasePrice = 500.0,
                sellingPrice = 800.0,
                currentStock = 8,
                minStockAlert = 3
            )
        ).getOrThrow()

        // Enable global override with threshold 10 -> stock 8 <= 10 should trigger immediately
        val updatedCount = repository.updateInventoryThresholdSettings(
            actor = admin,
            defaultThreshold = 10,
            useGlobalThreshold = true,
            notifyLowStock = true,
            applyToAllProducts = true
        ).getOrThrow()

        assertEquals(1, updatedCount)
        assertEquals(10, db.productDao().findById(mouse.id)!!.minStockAlert)

        val summary = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertTrue(summary.isBannerVisible)
        assertEquals(10, summary.items.first().effectiveThreshold)
        assertEquals(2, summary.items.first().deficit)
    }

    @Test
    fun `dismissing dashboard banner hides current warning and reappears when stock drops further`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val fan = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Rechargeable Mini Fan",
                purchasePrice = 600.0,
                sellingPrice = 950.0,
                currentStock = 4,
                minStockAlert = 5
            )
        ).getOrThrow()

        val initialSummary = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertTrue(initialSummary.isBannerVisible)

        // User dismisses current signature
        repository.dismissDashboardLowStockBanner(initialSummary.signature)
        val afterDismiss = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertFalse(afterDismiss.isBannerVisible)

        // Another sale drops stock from 4 -> 0 (out of stock!)
        repository.recordStockMovementAtomic(
            actor = admin,
            productId = fan.id,
            movementType = StockMovementType.STOCK_OUT,
            quantity = 4,
            unitCost = 600.0
        ).getOrThrow()

        val afterDrop = InventoryAlertHelper.evaluate(db.productDao().getAll(), prefs.getSnapshot())
        assertTrue(afterDrop.isBannerVisible)
        assertEquals(1, afterDrop.outOfStockCount)
    }

    @Test
    fun `remote cloud stock drop merge followed by reconciliation triggers LOW_STOCK alert`() = runTest {
        repository.ensureSeeded()
        val prod = ProductEntity(
            uuid = "remote-prod-1",
            name = "Smart Watch",
            purchasePrice = 1500.0,
            sellingPrice = 2400.0,
            currentStock = 10,
            minStockAlert = 3,
            updatedAt = 1_000L
        )
        db.productDao().upsert(prod)

        val cloudDrop = ShopRecordCloud(
            id = "remote-prod-1",
            entityType = "PRODUCTS",
            entityUuid = "remote-prod-1",
            operation = "UPSERT",
            payloadSummary = JSONObject().apply {
                put("uuid", "remote-prod-1")
                put("name", "Smart Watch")
                put("purchasePrice", 1500.0)
                put("sellingPrice", 2400.0)
                put("currentStock", 1)
                put("minStockAlert", 3)
                put("status", "ACTIVE")
                put("updatedAt", 9_000L)
            }.toString(),
            sourceDevice = "Web_browser",
            updatedAt = Date(9_000L)
        )

        val merged = firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(cloudDrop), "uid-1", "Android_self")
        assertEquals(1, merged)

        repository.reconcileLowStockAlerts(sendSystemNotifications = false)
        val alerts = db.appAlertDao().observeAll().first().filter { it.type == "LOW_STOCK" }
        assertEquals(1, alerts.size)
        assertTrue(alerts.first().message.contains("1 / Min threshold: 3"))
    }

    @Test
    fun `stock dropping from low stock to zero updates alert message and resets isRead on escalation`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val adapter = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "20W USB-C Adapter",
                purchasePrice = 400.0,
                sellingPrice = 650.0,
                currentStock = 2,
                minStockAlert = 5
            )
        ).getOrThrow()

        // Mark initial low-stock alert read
        repository.markAllAlertsRead()
        val readAlerts = db.appAlertDao().observeAll().first().filter { it.type == "LOW_STOCK" }
        assertEquals(1, readAlerts.size)
        assertTrue(readAlerts.first().isRead)
        assertTrue(readAlerts.first().title.startsWith("Low Stock:"))

        // Drop remaining 2 units -> Out of Stock
        repository.recordStockMovementAtomic(
            actor = admin,
            productId = adapter.id,
            movementType = StockMovementType.STOCK_OUT,
            quantity = 2,
            unitCost = 400.0
        ).getOrThrow()

        val escalatedAlerts = db.appAlertDao().observeAll().first().filter { it.type == "LOW_STOCK" }
        assertEquals(1, escalatedAlerts.size)
        assertTrue(escalatedAlerts.first().title.startsWith("Out of Stock:"))
        assertTrue(escalatedAlerts.first().message.contains("Stock: 0 / Min threshold: 5"))
        assertFalse(escalatedAlerts.first().isRead)
    }

    @Test
    fun `lowStockProductsFlow honors global min stock threshold override`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Power Strip 4-Port",
                purchasePrice = 300.0,
                sellingPrice = 480.0,
                currentStock = 6,
                minStockAlert = 2
            )
        ).getOrThrow()

        // Initially healthy under per-product threshold (6 > 2)
        assertTrue(repository.lowStockProductsFlow.first().isEmpty())

        // Enable global override (threshold = 8 >= 6) without modifying product entities
        repository.updateInventoryThresholdSettings(
            actor = admin,
            defaultThreshold = 8,
            useGlobalThreshold = true,
            notifyLowStock = true,
            applyToAllProducts = false
        ).getOrThrow()

        val flagged = repository.lowStockProductsFlow.first()
        assertEquals(1, flagged.size)
        assertEquals("Power Strip 4-Port", flagged.first().name)
    }

    @Test
    fun `deactivating product with sales marks syncStatus PENDING and clears its LOW_STOCK alert`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val bulb = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "LED Smart Bulb",
                purchasePrice = 180.0,
                sellingPrice = 300.0,
                currentStock = 4,
                minStockAlert = 3
            )
        ).getOrThrow()

        repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(product = bulb, quantity = 2)),
            invoiceDiscount = 0.0,
            paidAmount = 600.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = ""
        ).getOrThrow()

        assertEquals(1, db.appAlertDao().observeAll().first().count { it.type == "LOW_STOCK" })

        val updatedBulb = db.productDao().findById(bulb.id)!!
        val hardDeleted = repository.deleteProductSafely(admin, updatedBulb).getOrThrow()
        assertFalse(hardDeleted)

        val deactivated = db.productDao().findById(bulb.id)!!
        assertEquals("INACTIVE", deactivated.status)
        assertEquals("PENDING", deactivated.syncStatus)
        assertTrue(db.appAlertDao().observeAll().first().none { it.type == "LOW_STOCK" })
    }
}
