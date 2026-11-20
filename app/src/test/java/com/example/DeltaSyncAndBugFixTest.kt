package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MrShopDatabase
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.SyncQueueEntity
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.ShopRecordCloud
import com.example.sync.queue.SyncPayloadMapper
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
class DeltaSyncAndBugFixTest {

    private lateinit var context: Context
    private lateinit var db: MrShopDatabase
    private lateinit var firebaseRepo: FirebaseSyncRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MrShopDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        firebaseRepo = FirebaseSyncRepository(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `payload mapper includes isDefault, returnedQuantity, and update map obeys firestore rules`() {
        val cust = CustomerEntity(name = "Walk-in", isDefault = true, updatedAt = 1000L)
        val custJson = JSONObject(SyncPayloadMapper.customerToJson(cust))
        assertTrue(custJson.getBoolean("isDefault"))

        val item = SaleItemEntity(
            saleId = 1L,
            saleUuid = "sale-1",
            productId = 1L,
            productUuid = "prod-1",
            productName = "Phone",
            quantity = 3,
            returnedQuantity = 1,
            unitPrice = 1000.0,
            purchasePrice = 800.0,
            lineTotal = 3000.0,
            lineProfit = 600.0
        )
        val itemJson = JSONObject(SyncPayloadMapper.saleItemToJson(item))
        assertEquals(1, itemJson.getInt("returnedQuantity"))

        val allowedUpdateKeys = setOf("operation", "payloadSummary", "checksum", "sourceDevice", "updatedAt")
        val updateMap = ShopRecordCloud(entityType = "PRODUCTS").toUpdateMap()
        assertFalse("toUpdateMap must not include entityType per firestore.rules", updateMap.containsKey("entityType"))
        assertTrue(updateMap.keys.all { it in allowedUpdateKeys })
    }

    @Test
    fun `default walk-in customer from web deduplicates instead of creating duplicate row`() = runTest {
        val localDefault = CustomerEntity(
            uuid = "android-default-uuid",
            name = "General Customer (সাধারণ ক্রেতা)",
            isDefault = true,
            totalPurchase = 500.0,
            updatedAt = 1_000L
        )
        db.customerDao().upsert(localDefault)

        val incomingWebDefault = ShopRecordCloud(
            id = "walkin-default-customer",
            entityType = "CUSTOMERS",
            entityUuid = "walkin-default-customer",
            operation = "UPSERT",
            payloadSummary = JSONObject().apply {
                put("uuid", "walkin-default-customer")
                put("name", "সাধারণ ক্রেতা (Walk-in)")
                put("phone", "")
                put("address", "")
                put("totalPurchase", 1500.0)
                put("totalPaid", 1500.0)
                put("totalDue", 0.0)
                put("isDefault", true)
                put("isActive", true)
                put("updatedAt", 2_000L)
            }.toString(),
            sourceDevice = "Web_abc123",
            updatedAt = Date(2_000L)
        )

        val merged = firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(incomingWebDefault), "uid1", "Android_self")
        assertEquals(1, merged)

        val allCustomers = db.customerDao().getAll()
        assertEquals("Walk-in customer must remain deduplicated (count == 1)", 1, allCustomers.size)
        assertEquals(1500.0, allCustomers.first().totalPurchase, 0.01)
    }

    @Test
    fun `clock skew protection uses server timestamp and unsynced local queue protects pending edits`() = runTest {
        val localProd = ProductEntity(
            uuid = "prod-skew",
            name = "Local Newer Clock Product",
            sellingPrice = 100.0,
            currentStock = 5,
            updatedAt = 50_000L
        )
        db.productDao().upsert(localProd)

        // Incoming edit from another device with slower client clock (40_000) but newer Firestore server timestamp (60_000)
        val cloudSkewed = ShopRecordCloud(
            id = "prod-skew",
            entityType = "PRODUCTS",
            entityUuid = "prod-skew",
            operation = "UPSERT",
            payloadSummary = JSONObject().apply {
                put("uuid", "prod-skew")
                put("name", "Remote Server-Newer Name")
                put("sellingPrice", 120.0)
                put("currentStock", 4)
                put("updatedAt", 40_000L)
            }.toString(),
            sourceDevice = "Web_other",
            updatedAt = Date(60_000L)
        )
        val applied = firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(cloudSkewed), "uid1", "Android_self")
        assertEquals(1, applied)
        val updated = db.productDao().findByUuid("prod-skew")!!
        assertEquals("Remote Server-Newer Name", updated.name)
        assertEquals(4, updated.currentStock)
        assertEquals(60_000L, updated.updatedAt)

        // Now mark product pending locally in sync_queue -> remote echo/stale doc must NOT overwrite
        db.syncQueueDao().insert(
            SyncQueueEntity(
                entityType = "PRODUCTS",
                entityUuid = "prod-skew",
                operation = "UPSERT",
                payloadJson = "{}",
                userId = "u1",
                status = "PENDING"
            )
        )
        val ignoredWhilePending = firebaseRepo.mergeCloudRecordsIntoDb(
            db,
            listOf(cloudSkewed.copy(updatedAt = Date(90_000L))),
            "uid1",
            "Android_self"
        )
        assertEquals(0, ignoredWhilePending)
    }

    @Test
    fun `sale and returnedQuantity updates merge into existing sales instead of skipping`() = runTest {
        val sale = SaleEntity(
            uuid = "sale-ret-1",
            invoiceNumber = "INV-100",
            customerName = "Rafiq",
            subtotal = 2000.0,
            discountAmount = 0.0,
            grandTotal = 2000.0,
            paidAmount = 2000.0,
            dueAmount = 0.0,
            totalPurchaseCost = 1400.0,
            grossProfit = 600.0,
            paymentMethod = "CASH",
            userId = "u1",
            userName = "Admin",
            updatedAt = 1_000L
        )
        val saleId = db.saleDao().upsertSale(sale)
        val item = SaleItemEntity(
            uuid = "item-ret-1",
            saleId = saleId,
            saleUuid = "sale-ret-1",
            productId = 1L,
            productUuid = "prod-1",
            productName = "Router",
            quantity = 2,
            returnedQuantity = 0,
            unitPrice = 1000.0,
            purchasePrice = 700.0,
            lineTotal = 2000.0,
            lineProfit = 600.0
        )
        db.saleDao().upsertSaleItems(listOf(item))

        val saleUpdate = ShopRecordCloud(
            id = "sale-ret-1",
            entityType = "SALES",
            entityUuid = "sale-ret-1",
            operation = "UPSERT",
            payloadSummary = JSONObject().apply {
                put("uuid", "sale-ret-1")
                put("invoiceNumber", "INV-100")
                put("grandTotal", 1000.0)
                put("paidAmount", 1000.0)
                put("dueAmount", 0.0)
                put("updatedAt", 5_000L)
            }.toString(),
            sourceDevice = "Web_other",
            updatedAt = Date(5_000L)
        )
        val itemUpdate = ShopRecordCloud(
            id = "item-ret-1",
            entityType = "SALE_ITEMS",
            entityUuid = "item-ret-1",
            operation = "UPSERT",
            payloadSummary = JSONObject().apply {
                put("uuid", "item-ret-1")
                put("saleUuid", "sale-ret-1")
                put("returnedQuantity", 1)
            }.toString(),
            sourceDevice = "Web_other",
            updatedAt = Date(5_000L)
        )

        val count = firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(saleUpdate, itemUpdate), "uid1", "Android_self")
        assertEquals(2, count)
        assertEquals(1000.0, db.saleDao().findSaleByUuid("sale-ret-1")!!.grandTotal, 0.01)
        assertEquals(1, db.saleDao().findSaleItemByUuid("item-ret-1")!!.returnedQuantity)
    }
}
