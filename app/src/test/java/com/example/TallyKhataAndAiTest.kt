package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.ai.BusinessAnalyticsPromptBuilder
import com.example.data.database.MrShopDatabase
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.sync.SyncManager
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.ShopRecordCloud
import com.example.sync.queue.SyncPayloadMapper
import com.example.utils.AppLanguage
import com.example.utils.BackupHelper
import com.example.utils.DateTimeUtils
import com.example.utils.SecurePreferences
import com.example.utils.ShopSettingsState
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Date

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TallyKhataAndAiTest {

    private lateinit var context: Context
    private lateinit var db: MrShopDatabase
    private lateinit var prefs: SecurePreferences
    private lateinit var syncManager: SyncManager
    private lateinit var repo: ShopRepository
    private lateinit var firebaseRepo: FirebaseSyncRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, MrShopDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prefs = SecurePreferences(context)
        syncManager = SyncManager(context)
        repo = ShopRepository(context, db, prefs, syncManager)
        firebaseRepo = FirebaseSyncRepository(context)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun `tally khata save person, add GIVEN and RECEIVED entries, recalculate balances, and queue sync`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val personRes = repo.saveTallyPerson(admin, null, "Kamal Hossain", "01711000111", "Regular customer")
        assertTrue(personRes.isSuccess)
        val person = personRes.getOrThrow()

        val stamp1 = 1_760_000_000_000L
        val stamp2 = 1_760_005_400_000L
        val givenRes = repo.addTallyEntry(
            actor = admin,
            personUuid = person.uuid,
            entryType = "GIVEN",
            amount = 2500.0,
            purpose = "120W Fast Charger Credit",
            notes = "Two pieces",
            entryDate = stamp1
        )
        assertTrue(givenRes.isSuccess)

        val recRes = repo.addTallyEntry(
            actor = admin,
            personUuid = person.uuid,
            entryType = "RECEIVED",
            amount = 900.0,
            purpose = "Cash Partial Payment",
            notes = "",
            entryDate = stamp2
        )
        assertTrue(recRes.isSuccess)

        val updated = db.tallyPersonDao().findByUuid(person.uuid)!!
        assertEquals(2500.0, updated.totalGiven, 0.01)
        assertEquals(900.0, updated.totalReceived, 0.01)
        assertEquals(1600.0, updated.netBalance, 0.01)
        assertEquals(stamp2, updated.lastEntryAt)

        val entries = db.tallyEntryDao().getAll()
        assertEquals(2, entries.size)
        assertTrue(entries.any { it.purpose == "120W Fast Charger Credit" && it.entryDate == stamp1 })
        assertTrue(DateTimeUtils.formatTime(stamp1, AppLanguage.ENGLISH).isNotBlank())

        val pending = db.syncQueueDao().getPendingBatch(100)
        assertTrue(pending.any { it.entityType == "TALLY_PERSONS" && it.entityUuid == person.uuid })
        assertEquals(2, pending.count { it.entityType == "TALLY_ENTRIES" })

        val deleteEntryRes = repo.deleteTallyEntry(admin, recRes.getOrThrow())
        assertTrue(deleteEntryRes.isSuccess)
        val afterDelete = db.tallyPersonDao().findByUuid(person.uuid)!!
        assertEquals(2500.0, afterDelete.netBalance, 0.01)
    }

    @Test
    fun `tally khata cloud merge creates stub person if entry arrives first and recomputes totals`() = runTest {
        val entryPayload = JSONObject().apply {
            put("uuid", "tally-entry-1")
            put("personUuid", "tally-person-1")
            put("personName", "Rashed Mia")
            put("entryType", "GIVEN")
            put("amount", 1200.0)
            put("purpose", "USB-C Cable Credit")
            put("notes", "")
            put("entryDate", 5000L)
            put("userId", "web")
            put("createdAt", 5000L)
            put("updatedAt", 5000L)
        }.toString()

        val cloudEntry = ShopRecordCloud(
            id = "tally-entry-1",
            entityType = "TALLY_ENTRIES",
            entityUuid = "tally-entry-1",
            operation = "UPSERT",
            payloadSummary = entryPayload,
            sourceDevice = "Web_device",
            updatedAt = Date(5000L)
        )

        val merged = firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(cloudEntry), "uid1", "Android_self")
        assertEquals(1, merged)

        val syncedPerson = db.tallyPersonDao().findByUuid("tally-person-1")!!
        assertEquals("Rashed Mia", syncedPerson.name)
        assertEquals(1200.0, syncedPerson.totalGiven, 0.01)
        assertEquals(1200.0, syncedPerson.netBalance, 0.01)

        val syncedEntry = db.tallyEntryDao().findByUuid("tally-entry-1")!!
        val jsonRoundTrip = JSONObject(SyncPayloadMapper.tallyEntryToJson(syncedEntry))
        assertEquals("USB-C Cable Credit", jsonRoundTrip.getString("purpose"))
    }

    @Test
    fun `backup helper round-trips tally persons and tally entries`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val p = repo.saveTallyPerson(admin, null, "Hasan Ali", "01811223344", "Market shop").getOrThrow()
        repo.addTallyEntry(admin, p.uuid, "GIVEN", 750.0, "Battery pack due", "", 1_760_000_000_000L).getOrThrow()

        val json = BackupHelper.buildFullBackupWithStats(db).jsonString
        val inspection = BackupHelper.inspectBackupForRestore(db, json).getOrThrow()
        assertEquals(1, inspection.tallyPersonsCount)
        assertEquals(1, inspection.tallyEntriesCount)

        db.tallyEntryDao().deleteByUuid(db.tallyEntryDao().getAll().first().uuid)
        db.tallyPersonDao().deleteByUuid(p.uuid)
        assertEquals(0, db.tallyPersonDao().getAll().size)

        val restored = BackupHelper.restoreFromJson(db, json)
        assertTrue(restored.isSuccess)
        assertEquals(1, db.tallyPersonDao().getAll().size)
        assertEquals("Battery pack due", db.tallyEntryDao().getAll().first().purpose)
    }

    @Test
    fun `business analytics prompt builder aggregates sales, profit, dues, low stock, and tally khata accurately`() {
        val now = 1_760_000_000_000L
        val products = listOf(
            ProductEntity(
                uuid = "p1",
                name = "Anker 65W GaN",
                purchasePrice = 1500.0,
                sellingPrice = 2200.0,
                currentStock = 2,
                minStockAlert = 5
            )
        )
        val sales = listOf(
            SaleEntity(
                uuid = "s1",
                invoiceNumber = "INV-001",
                customerUuid = "c1",
                customerName = "Sohel",
                subtotal = 4400.0,
                discountAmount = 0.0,
                grandTotal = 4400.0,
                paidAmount = 3000.0,
                dueAmount = 1400.0,
                totalPurchaseCost = 3000.0,
                grossProfit = 1400.0,
                paymentMethod = "CASH",
                userId = "owner",
                userName = "Owner",
                saleDate = now - 60_000L
            )
        )
        val items = listOf(
            SaleItemEntity(
                saleId = 1L,
                saleUuid = "s1",
                productId = 1L,
                productUuid = "p1",
                productName = "Anker 65W GaN",
                quantity = 2,
                unitPrice = 2200.0,
                purchasePrice = 1500.0,
                lineTotal = 4400.0,
                lineProfit = 1400.0
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                uuid = "e1",
                title = "Shop Electricity",
                category = "Utilities",
                amount = 300.0,
                paymentMethod = "CASH",
                userId = "owner",
                expenseDate = now - 30_000L
            )
        )
        val customers = listOf(
            CustomerEntity(uuid = "c1", name = "Sohel", totalPurchase = 4400.0, totalPaid = 3000.0, totalDue = 1400.0)
        )
        val suppliers = listOf(
            SupplierEntity(uuid = "sup1", name = "GadgetBD", totalDue = 5000.0)
        )
        val cash = listOf(
            CashBookEntryEntity(
                uuid = "cb1",
                entryType = "CASH_IN",
                sourceType = "SALE",
                description = "INV-001",
                amount = 3000.0,
                balanceAfter = 8500.0,
                entryDate = now,
                userId = "owner"
            )
        )
        val tallyPersons = listOf(
            TallyPersonEntity(uuid = "tp1", name = "Tariq", totalGiven = 1000.0, totalReceived = 200.0, netBalance = 800.0, lastEntryAt = now)
        )
        val tallyEntries = listOf(
            TallyEntryEntity(
                uuid = "te1",
                personId = 1L,
                personUuid = "tp1",
                personName = "Tariq",
                entryType = "GIVEN",
                amount = 1000.0,
                purpose = "Neckband credit",
                entryDate = now
            )
        )

        val summary = BusinessAnalyticsPromptBuilder.buildContext(
            settings = ShopSettingsState(shopName = "MR Shop Electronics", language = AppLanguage.BANGLA),
            products = products,
            sales = sales,
            saleItems = items,
            expenses = expenses,
            customers = customers,
            suppliers = suppliers,
            cashBookEntries = cash,
            tallyPersons = tallyPersons,
            tallyEntries = tallyEntries,
            nowMs = now
        )

        assertEquals(4400.0, summary.todaySalesTotal, 0.01)
        assertEquals(1100.0, summary.todayNetProfit, 0.01)
        assertEquals(1400.0, summary.totalCustomerDue, 0.01)
        assertEquals(800.0, summary.tallyNetReceivable, 0.01)
        assertEquals(1, summary.lowStockCount)
        assertTrue(summary.promptContext.contains("Neckband credit"))
        assertTrue(summary.promptContext.contains("Anker 65W GaN"))
        assertTrue(summary.promptContext.contains("8,500"))
    }
}
