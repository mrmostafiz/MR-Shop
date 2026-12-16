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
import com.example.data.entities.SyncQueueEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.domain.models.AppPermission
import com.example.domain.models.PaymentMethodType
import com.example.domain.models.PosCartItem
import com.example.domain.models.UserRole
import com.example.sync.SyncManager
import com.example.sync.api.AppsScriptApi
import com.example.sync.firebase.FirebaseSyncRepository
import com.example.sync.firebase.FirebaseUserSummary
import com.example.sync.firebase.ShopRecordCloud
import com.example.sync.queue.SyncPayloadMapper
import com.example.ui.sales.CartAddResult
import com.example.ui.sales.PosViewModel
import com.example.utils.AppLanguage
import com.example.utils.BackupHelper
import com.example.utils.DateTimeUtils
import com.example.utils.ImageCompressionHelper
import com.example.utils.PasswordHasher
import com.example.utils.PdfAndExportHelper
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

        val samplePhoto = "data:image/jpeg;base64," + "A".repeat(12000)
        val personRes = repo.saveTallyPerson(
            actor = admin,
            existingUuid = null,
            name = "Kamal Hossain",
            phone = "01711000111",
            address = "Gulistan Shop 14, Dhaka",
            photoData = samplePhoto,
            notes = "Regular customer"
        )
        assertTrue(personRes.isSuccess)
        val person = personRes.getOrThrow()
        assertEquals("Gulistan Shop 14, Dhaka", person.address)
        assertEquals(samplePhoto, person.photoData)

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

        val largePhoto = "data:image/jpeg;base64," + "B".repeat(12000)
        val personPayload = JSONObject().apply {
            put("uuid", "tally-person-photo")
            put("name", "Salma Akter")
            put("phone", "01755667788")
            put("address", "Mirpur 10, Dhaka")
            put("photoData", largePhoto)
            put("notes", "VIP")
            put("createdAt", 6000L)
            put("updatedAt", 6000L)
        }.toString()
        val cloudPerson = ShopRecordCloud(
            id = "tally-person-photo",
            entityType = "TALLY_PERSONS",
            entityUuid = "tally-person-photo",
            operation = "UPSERT",
            payloadSummary = personPayload,
            sourceDevice = "Web_device",
            updatedAt = Date(6000L)
        )
        assertEquals(1, firebaseRepo.mergeCloudRecordsIntoDb(db, listOf(cloudPerson), "uid1", "Android_self"))
        val syncedWithPhoto = db.tallyPersonDao().findByUuid("tally-person-photo")!!
        assertEquals("Mirpur 10, Dhaka", syncedWithPhoto.address)
        assertEquals(largePhoto, syncedWithPhoto.photoData)
        val personJson = JSONObject(SyncPayloadMapper.tallyPersonToJson(syncedWithPhoto))
        assertEquals("Mirpur 10, Dhaka", personJson.getString("address"))
        assertEquals(largePhoto, personJson.getString("photoData"))
    }

    @Test
    fun `backup helper round-trips tally persons and tally entries`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val p = repo.saveTallyPerson(
            actor = admin,
            existingUuid = null,
            name = "Hasan Ali",
            phone = "01811223344",
            address = "New Market Gate 2",
            photoData = "data:image/jpeg;base64,/9j/4AAQSkZJRg==",
            notes = "Market shop"
        ).getOrThrow()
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
        val restoredPerson = db.tallyPersonDao().getAll().single()
        assertEquals("New Market Gate 2", restoredPerson.address)
        assertEquals("data:image/jpeg;base64,/9j/4AAQSkZJRg==", restoredPerson.photoData)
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
            TallyPersonEntity(
                uuid = "tp1",
                name = "Tariq",
                phone = "01900112233",
                address = "Uttara Sector 7",
                totalGiven = 1000.0,
                totalReceived = 200.0,
                netBalance = 800.0,
                lastEntryAt = now
            )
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
        assertTrue(summary.promptContext.contains("Uttara Sector 7"))
        assertTrue(summary.promptContext.contains("Anker 65W GaN"))
        assertTrue(summary.promptContext.contains("8,500"))
    }

    @Test
    fun `barcode scan matching handles UPC-A vs EAN-13, whitespace, control chars, JSON QR, and inactive products`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val activeProd = repo.saveProduct(
            admin,
            ProductEntity(
                uuid = "prod-scan-1",
                name = "Baseus 20W Charger",
                sku = "BS-20W",
                barcode = "012345678905", // 12-digit UPC-A
                serialOrImei = "IMEI-998877",
                purchasePrice = 600.0,
                sellingPrice = 950.0,
                currentStock = 10,
                status = "ACTIVE"
            )
        ).getOrThrow()

        val inactiveProd = repo.saveProduct(
            admin,
            ProductEntity(
                uuid = "prod-scan-2",
                name = "Archived Earphone",
                sku = "ARC-1",
                barcode = "8801234567890",
                purchasePrice = 200.0,
                sellingPrice = 350.0,
                currentStock = 0,
                status = "INACTIVE"
            )
        ).getOrThrow()

        // EAN-13 leading-zero variant + newline/control chars
        assertEquals(activeProd.uuid, repo.findProductForPosScan("\u00020012345678905\r\n")?.uuid)
        // Whitespace inside scanned string
        assertEquals(activeProd.uuid, repo.findProductForPosScan(" 0123 4567 8905 ")?.uuid)
        // SKU / Serial case-insensitive
        assertEquals(activeProd.uuid, repo.findProductForPosScan("bs-20w")?.uuid)
        assertEquals(activeProd.uuid, repo.findProductForPosScan("imei-998877")?.uuid)
        // JSON QR payload
        assertEquals(activeProd.uuid, repo.findProductForPosScan("""{"barcode":"0012345678905","name":"Baseus"}""")?.uuid)
        // URL QR payload
        assertEquals(activeProd.uuid, repo.findProductForPosScan("https://shop.example/p/012345678905?ref=qr")?.uuid)

        // Inactive product ignored by POS, found by Product Screen edit scan
        assertEquals(null, repo.findProductForPosScan("8801234567890"))
        assertEquals(inactiveProd.uuid, repo.findProductForProductScreenScan("8801234567890")?.uuid)

        // Normalize helper strips GS1/control characters cleanly
        assertEquals("8801234567890", repo.normalizeScannedBarcode("\u00028801234567890\u0003\n"))
    }

    @Test
    fun `v1_6_0 barcode candidates prioritize real product EAN-13 over promo QR and match spaced product codes`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val vaseline = repo.saveProduct(
            admin,
            ProductEntity(
                uuid = "prod-vaseline",
                name = "Vaseline Healthy Bright",
                sku = "VAS-100",
                barcode = "8 941102 461868",
                purchasePrice = 180.0,
                sellingPrice = 240.0,
                currentStock = 12,
                status = "ACTIVE"
            )
        ).getOrThrow()

        val matched = repo.findProductForPosScanCandidates(
            listOf("https://www.unileverbd.com/promo", "8941102461868")
        )
        assertEquals(vaseline.uuid, matched?.uuid)
        assertEquals(
            vaseline.uuid,
            repo.findProductForProductScreenScanCandidates(listOf("https://promo.example", "894-1102-461868"))?.uuid
        )
    }

    @Test
    fun `v1_6_0 shop settings sync merge, QR generation, invoice localization, and manual cart quantity work properly`() = runTest {
        val qr = ImageCompressionHelper.generateQrBitmap("https://facebook.com/mrshop", 180)
        assertTrue(qr != null && qr.width == 180 && qr.height == 180)

        assertEquals("সাধারণ ক্রেতা", PdfAndExportHelper.localizeInvoiceCustomerName("Walk-in", AppLanguage.BANGLA))
        assertEquals("Walk-in Customer", PdfAndExportHelper.localizeInvoiceCustomerName("সাধারণ ক্রেতা (Walk-in)", AppLanguage.ENGLISH))
        assertEquals("Karim Telecom", PdfAndExportHelper.localizeInvoiceCustomerName("Karim Telecom", AppLanguage.ENGLISH))

        val settingsJson = SyncPayloadMapper.shopSettingsToJson(
            ShopSettingsState(
                shopName = "MR Shop Pro",
                shopAddress = "Gaibandha",
                shopPhone = "01775566311",
                shopLogoUri = "data:image/png;base64,ABC123",
                facebookPageUrl = "https://facebook.com/mrshoppro",
                invoiceLanguage = AppLanguage.ENGLISH,
                shopProfileUpdatedAt = 9000L
            ),
            updatedAt = 9000L
        )
        val cloudSettings = ShopRecordCloud(
            id = "shop_profile_settings",
            entityType = "SETTINGS",
            entityUuid = "shop_profile_settings",
            operation = "UPSERT",
            payloadSummary = settingsJson,
            sourceDevice = "Web_browser",
            updatedAt = Date(9000L)
        )
        val merged = firebaseRepo.mergeCloudRecordsIntoDb(
            db = db,
            rawRecords = listOf(cloudSettings),
            uidFallback = "uid1",
            selfDeviceId = "Android_self",
            prefsOverride = prefs
        )
        assertEquals(1, merged)
        val syncedPrefs = prefs.getSnapshot()
        assertEquals("MR Shop Pro", syncedPrefs.shopName)
        assertEquals("https://facebook.com/mrshoppro", syncedPrefs.facebookPageUrl)
        assertEquals(AppLanguage.ENGLISH, syncedPrefs.invoiceLanguage)
        assertEquals("data:image/png;base64,ABC123", syncedPrefs.shopLogoUri)

        val posVm = PosViewModel(repo)
        val sampleProd = ProductEntity(
            id = 42L,
            uuid = "qty-prod",
            name = "Test Charger",
            sku = "TC-1",
            sellingPrice = 500.0,
            currentStock = 5
        )
        posVm.addProductToCart(sampleProd, allowNegativeStock = false)
        posVm.setQuantity(42L, 99, allowNegativeStock = false)
        assertEquals(5, posVm.uiState.value.cart.single().quantity)
        posVm.setQuantity(42L, 3, allowNegativeStock = false)
        assertEquals(3, posVm.uiState.value.cart.single().quantity)
        posVm.setQuantity(42L, 9, allowNegativeStock = true)
        assertEquals(9, posVm.uiState.value.cart.single().quantity)
    }

    @Test
    fun `v1_7_0 syncQueue retrySheetsAuthFailed recovers 401 errors, AppsScriptApi validates URLs, and watermark PDF renders cleanly`() = runTest {
        val now = 1_760_000_000_000L
        val qDao = db.syncQueueDao()
        qDao.insert(
            SyncQueueEntity(
                eventUuid = "ev-401",
                entityType = "PRODUCTS",
                entityUuid = "p1",
                operation = "UPSERT",
                payloadJson = "{}",
                userId = "u1",
                status = "FAILED",
                retryCount = 3,
                lastError = "HTTP 401",
                createdAt = now,
                updatedAt = now
            )
        )
        qDao.insert(
            SyncQueueEntity(
                eventUuid = "ev-other",
                entityType = "PRODUCTS",
                entityUuid = "p2",
                operation = "UPSERT",
                payloadJson = "{}",
                userId = "u1",
                status = "FAILED",
                retryCount = 1,
                lastError = "Timeout",
                createdAt = now,
                updatedAt = now
            )
        )

        qDao.retrySheetsAuthFailed(now + 1000L)
        val batch = qDao.getPendingBatch(10)
        assertEquals(2, batch.size)
        assertEquals("PENDING", batch.first { it.eventUuid == "ev-401" }.status)
        assertEquals("FAILED", batch.first { it.eventUuid == "ev-other" }.status)

        val api = AppsScriptApi()
        val devPing = api.ping("https://script.google.com/macros/s/test/dev", "")
        assertEquals(false, devPing.success)
        assertTrue(devPing.message.contains("/exec"))

        val badScheme = api.ping("http://example.com/exec", "")
        assertEquals(false, badScheme.success)

        // Verify shop logo data URL decodes cleanly for centered invoice watermark rendering
        val sampleLogo = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
        val decodedLogo = ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, sampleLogo)
        assertTrue(decodedLogo != null && decodedLogo.width >= 1 && decodedLogo.height >= 1)
    }

    @Test
    fun `v1_8_0 event-driven sync skips idle execution when queue empty and triggers when changes exist`() = runTest {
        val now = 1_760_000_000_000L
        val qDao = db.syncQueueDao()

        assertEquals(0, qDao.countUnsyncedTotal())
        assertEquals(false, SyncManager.shouldTriggerSyncOnConnectivity(wasOnline = false, nowOnline = true, hasPendingWork = false))
        assertEquals(true, SyncManager.shouldTriggerSyncOnConnectivity(wasOnline = false, nowOnline = true, hasPendingWork = true))
        assertEquals(false, SyncManager.shouldTriggerSyncOnConnectivity(wasOnline = true, nowOnline = false, hasPendingWork = true))

        qDao.insert(
            SyncQueueEntity(
                eventUuid = "ev-synced",
                entityType = "PRODUCTS",
                entityUuid = "p-synced",
                operation = "UPSERT",
                payloadJson = "{}",
                userId = "u1",
                status = "SYNCED",
                createdAt = now,
                updatedAt = now
            )
        )
        assertEquals(0, qDao.countUnsyncedTotal())

        // Even with Sheets configured, 0 unsynced items and pullRemote=false short-circuits before any HTTP call
        prefs.setGoogleSheetsConfig("https://script.google.com/macros/s/test/exec", "sheet-1")
        val idleResult = repo.pushPendingDeltaNow(pullRemote = false)
        assertEquals(0, idleResult.first)
        assertEquals(null, idleResult.second)

        qDao.insert(
            SyncQueueEntity(
                eventUuid = "ev-pending",
                entityType = "PRODUCTS",
                entityUuid = "p-pending",
                operation = "UPSERT",
                payloadJson = "{}",
                userId = "u1",
                status = "PENDING",
                createdAt = now,
                updatedAt = now
            )
        )
        assertEquals(1, qDao.countUnsyncedTotal())
    }

    @Test
    fun `v1_9_0 payment method labels and walk-in manual vs empty default customer resolution work properly`() = runTest {
        repo.ensureSeeded()
        val admin = (repo.login("admin", "ChangeMe123!") as AuthResult.Success).user

        assertEquals("ক্যাশ", PaymentMethodType.CASH.label(AppLanguage.BANGLA))
        assertEquals("Cash", PaymentMethodType.CASH.label(AppLanguage.ENGLISH))
        assertEquals("নগদ", PaymentMethodType.NAGAD.label(AppLanguage.BANGLA))
        assertEquals("Nagad", PaymentMethodType.NAGAD.label(AppLanguage.ENGLISH))

        val prod = repo.saveProduct(
            admin,
            ProductEntity(
                uuid = "prod-walkin-1",
                name = "USB Cable",
                sku = "USB-1",
                purchasePrice = 100.0,
                sellingPrice = 200.0,
                currentStock = 20,
                status = "ACTIVE"
            )
        ).getOrThrow()

        val initialCustomerCount = db.customerDao().getAll().size

        // 1. Blank walk-in in Bangla defaults to সাধারণ ক্রেতা without adding new CustomerEntity
        val saleBn = repo.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, quantity = 1, unitPrice = 200.0)),
            invoiceDiscount = 0.0,
            paidAmount = 200.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = "",
            defaultWalkInName = "সাধারণ ক্রেতা"
        ).getOrThrow()
        assertEquals("সাধারণ ক্রেতা", saleBn.customerName)
        assertEquals(initialCustomerCount, db.customerDao().getAll().size)

        // 2. Blank walk-in in English defaults to Walk-in Customer
        val saleEn = repo.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, quantity = 1, unitPrice = 200.0)),
            invoiceDiscount = 0.0,
            paidAmount = 200.0,
            paymentMethod = PaymentMethodType.NAGAD,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerPhone = "",
            manualCustomerName = "   ",
            notes = "",
            defaultWalkInName = "Walk-in Customer"
        ).getOrThrow()
        assertEquals("Walk-in Customer", saleEn.customerName)

        // 3. Manual typed walk-in name on full-paid sale records name on invoice without polluting Saved Customers list
        val saleManualPaid = repo.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, quantity = 1, unitPrice = 200.0)),
            invoiceDiscount = 0.0,
            paidAmount = 200.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "রহিম উদ্দিন",
            manualCustomerPhone = "",
            notes = "",
            defaultWalkInName = "সাধারণ ক্রেতা"
        ).getOrThrow()
        assertEquals("রহিম উদ্দিন", saleManualPaid.customerName)
        assertEquals(initialCustomerCount, db.customerDao().getAll().size)

        // 4. Manual typed name WITH credit due creates tracked CustomerEntity for due collection
        val saleManualDue = repo.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(prod, quantity = 1, unitPrice = 200.0)),
            invoiceDiscount = 0.0,
            paidAmount = 50.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "জসিম উদ্দিন",
            manualCustomerPhone = "01711223344",
            notes = "",
            defaultWalkInName = "সাধারণ ক্রেতা"
        ).getOrThrow()
        assertEquals("জসিম উদ্দিন", saleManualDue.customerName)
        assertEquals(150.0, saleManualDue.dueAmount, 0.01)
        assertTrue(db.customerDao().getAll().any { it.name == "জসিম উদ্দিন" && it.totalDue == 150.0 })
    }

    @Test
    fun `v1_9_1 cross-platform payment method aliases and collision-safe data URL cache keys work properly`() {
        assertEquals(PaymentMethodType.BANK_TRANSFER, PaymentMethodType.fromName("BANK"))
        assertEquals(PaymentMethodType.BANK_TRANSFER, PaymentMethodType.fromName("bank_transfer"))
        assertEquals(PaymentMethodType.OTHER, PaymentMethodType.fromName("CUSTOM"))
        assertEquals(PaymentMethodType.OTHER, PaymentMethodType.fromName(" other "))
        assertEquals(PaymentMethodType.NAGAD, PaymentMethodType.fromName("nagad"))
        assertEquals(PaymentMethodType.CASH, PaymentMethodType.fromName("UNKNOWN_METHOD"))

        val sampleLogo = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg=="
        val first = ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, sampleLogo)
        val second = ImageCompressionHelper.loadBitmapFromUriOrDataUrl(context, sampleLogo)
        assertTrue(first != null && first === second)
        val keyA = ImageCompressionHelper.dataUrlCacheKey(sampleLogo)
        val keyB = ImageCompressionHelper.dataUrlCacheKey(sampleLogo + "A")
        assertTrue(keyA != keyB)
    }

    @Test
    fun `v1_9_3 pos scan adds 1, re-scan increments quantity, and manual setQuantity clamps accurately`() {
        val posVm = PosViewModel(repo)
        val prod = ProductEntity(
            id = 77L,
            uuid = "scan-prod-77",
            name = "LED Bulb 12W",
            barcode = "8901234567890",
            purchasePrice = 90.0,
            sellingPrice = 150.0,
            wholesalePrice = 120.0,
            currentStock = 5
        )

        // First scan -> shows 1 item in cart
        val firstScan = posVm.addProductToCart(prod, allowNegativeStock = false)
        assertTrue(firstScan is CartAddResult.Added && firstScan.newQuantity == 1)
        assertEquals(1, posVm.uiState.value.cart.single().quantity)

        // Second scan of same barcode -> increments quantity to 2
        val secondScan = posVm.addProductToCart(prod, allowNegativeStock = false)
        assertTrue(secondScan is CartAddResult.Added && secondScan.newQuantity == 2)
        assertEquals(2, posVm.uiState.value.cart.single().quantity)

        // Manual quantity edit within stock -> updates cleanly
        val manualOk = posVm.setQuantity(77L, 4, allowNegativeStock = false)
        assertEquals(4, manualOk.appliedQuantity)
        assertEquals(false, manualOk.clampedByStock)
        assertEquals(4, posVm.uiState.value.cart.single().quantity)

        // Manual quantity edit exceeding stock -> clamps accurately and reports clampedByStock
        val manualClamped = posVm.setQuantity(77L, 25, allowNegativeStock = false)
        assertEquals(5, manualClamped.appliedQuantity)
        assertEquals(true, manualClamped.clampedByStock)
        assertEquals(5, posVm.uiState.value.cart.single().quantity)

        // Re-scan at stock limit -> returns StockLimitReached and keeps quantity 5
        val overScan = posVm.addProductToCart(prod, allowNegativeStock = false)
        assertTrue(overScan is CartAddResult.StockLimitReached && overScan.availableStock == 5)
        assertEquals(5, posVm.uiState.value.cart.single().quantity)

        // Manual edit when negative stock is allowed -> applies exact typed number
        val manualUnlimited = posVm.setQuantity(77L, 12, allowNegativeStock = true)
        assertEquals(12, manualUnlimited.appliedQuantity)
        assertEquals(false, manualUnlimited.clampedByStock)
        assertEquals(12, posVm.uiState.value.cart.single().quantity)
    }

    @Test
    fun `v1_9_4 loginWithGoogleAccount resolves admin, adopts display name, clears forced password, and logs audit`() = runTest {
        val fbUser = FirebaseUserSummary(
            uid = "google-uid-123",
            email = "owner@example.com",
            displayName = "Mostafiz Shop Owner"
        )
        val res = repo.loginWithGoogleAccount(fbUser)
        assertTrue(res is AuthResult.Success)
        val loggedIn = (res as AuthResult.Success).user
        assertEquals("admin", loggedIn.username)
        assertEquals("Mostafiz Shop Owner", loggedIn.fullName)
        assertEquals(false, loggedIn.mustChangePassword)

        val snap = prefs.getSnapshot()
        assertEquals(loggedIn.uuid, snap.loggedInUserUuid)
        assertEquals("google-uid-123", snap.firebaseUid)
        assertEquals("owner@example.com", snap.firebaseConnectedEmail)

        val logs = db.auditLogDao().getAll()
        assertTrue(logs.any { it.action == "LOGIN_GOOGLE" && it.details.contains("owner@example.com") })
    }

    @Test
    fun `v1_9_6 saveUser preserves PIN and biometric state and loginWithPin accepts admin connected Gmail`() = runTest {
        val fbUser = FirebaseUserSummary(
            uid = "google-uid-admin",
            email = "owner.gmail@example.com",
            displayName = "Owner"
        )
        val loginGoogleRes = repo.loginWithGoogleAccount(fbUser)
        assertTrue(loginGoogleRes is AuthResult.Success)
        val admin = (loginGoogleRes as AuthResult.Success).user

        repo.completeMandatoryPinSetup(admin.uuid, "654321").getOrThrow()
        repo.setUserBiometricEnabled(admin.uuid, true).getOrThrow()
        assertTrue(PasswordHasher.verifyFlexiblePin("654321", db.userDao().findByUuid(admin.uuid)!!.pinHash))

        val edited = repo.saveUser(
            actor = admin,
            existingUuid = admin.uuid,
            username = admin.username,
            fullName = "Owner Updated",
            rawPassword = null,
            role = UserRole.ADMINISTRATOR,
            permissions = AppPermission.defaultForRole(UserRole.ADMINISTRATOR),
            isActive = true
        ).getOrThrow()

        assertTrue(edited.pinHash.isNotBlank())
        assertTrue(edited.biometricEnabled)

        prefs.setSecuritySettings(globalBiometricEnabled = true, pinLoginEnabled = true, autoLockTimeoutSeconds = 0L)
        val pinLoginByGmail = repo.loginWithPin("owner.gmail@example.com", "654321")
        assertTrue(pinLoginByGmail is AuthResult.Success)
        assertEquals(admin.uuid, (pinLoginByGmail as AuthResult.Success).user.uuid)
    }
}
