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
import com.example.domain.models.StockMovementType
import com.example.sync.SyncManager
import com.example.utils.PasswordHasher
import com.example.utils.SecurePreferences
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MrShopRepositoryTest {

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
    fun `password hashing verifies salted hashes accurately`() {
        val hash = PasswordHasher.hashPassword("ChangeMe123!")
        assertTrue(PasswordHasher.verifyPassword("ChangeMe123!", hash))
        assertFalse(PasswordHasher.verifyPassword("WrongPass", hash))
    }

    @Test
    fun `default admin is seeded and forced to change password`() = runTest {
        repository.ensureSeeded()
        val loginRes = repository.login("admin", "ChangeMe123!")
        assertTrue(loginRes is AuthResult.Success)
        val admin = (loginRes as AuthResult.Success).user
        assertTrue(admin.mustChangePassword)

        val updated = repository.changePassword(admin.uuid, "NewStrongPass#2026")
        assertNotNull(updated)
        assertFalse(updated!!.mustChangePassword)
        assertTrue(repository.login("admin", "NewStrongPass#2026") is AuthResult.Success)
    }

    @Test
    fun `atomic sale updates stock, cash book, customer due, and queues sync`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val product = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Samsung Charger 25W",
                sku = "SAM-25W",
                barcode = "8801234567890",
                purchasePrice = 900.0,
                sellingPrice = 1400.0,
                wholesalePrice = 1250.0,
                currentStock = 10,
                minStockAlert = 2
            )
        ).getOrThrow()

        val customer = repository.saveCustomer(
            actor = admin,
            customer = CustomerEntity(name = "Rahim Telecom", phone = "01711000000")
        ).getOrThrow()

        // Partial credit sale: 2 units @ 1400 = 2800, discount 100 -> grandTotal 2700, paid 1500 cash, due 1200
        val sale = repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(product = product, quantity = 2)),
            invoiceDiscount = 100.0,
            paidAmount = 1500.0,
            paymentMethod = PaymentMethodType.CASH,
            customPaymentMethod = "",
            selectedCustomer = customer,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = ""
        ).getOrThrow()

        assertEquals(2700.0, sale.grandTotal, 0.01)
        assertEquals(1500.0, sale.paidAmount, 0.01)
        assertEquals(1200.0, sale.dueAmount, 0.01)
        // Gross profit = 2700 - (2 * 900) = 900
        assertEquals(900.0, sale.grossProfit, 0.01)

        val freshProduct = db.productDao().findById(product.id)!!
        assertEquals(8, freshProduct.currentStock)

        val freshCustomer = db.customerDao().findById(customer.id)!!
        assertEquals(1200.0, freshCustomer.totalDue, 0.01)

        // CashBook should record ONLY 1500 cash received (NOT 2700!)
        val cashEntries = db.cashBookDao().getAll()
        assertEquals(1500.0, cashEntries.sumOf { it.amount }, 0.01)

        // Sync queue must retain all pending offline events
        val pendingCount = db.syncQueueDao().observePendingCount().first()
        assertTrue(pendingCount >= 4)
    }

    @Test
    fun `negative stock is blocked by default`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val product = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "HDMI Cable",
                purchasePrice = 150.0,
                sellingPrice = 300.0,
                currentStock = 2
            )
        ).getOrThrow()

        val result = repository.recordStockMovementAtomic(
            actor = admin,
            productId = product.id,
            movementType = StockMovementType.STOCK_OUT,
            quantity = 5,
            unitCost = 150.0
        )
        assertTrue(result.isFailure)
        assertEquals(2, db.productDao().findById(product.id)!!.currentStock)
    }

    @Test
    fun `product with sales history is deactivated instead of hard deleted`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user
        val product = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "USB-C Hub",
                purchasePrice = 500.0,
                sellingPrice = 850.0,
                currentStock = 5
            )
        ).getOrThrow()

        repository.createSaleAtomic(
            actor = admin,
            cartItems = listOf(PosCartItem(product = product, quantity = 1)),
            invoiceDiscount = 0.0,
            paidAmount = 850.0,
            paymentMethod = PaymentMethodType.BKASH,
            customPaymentMethod = "",
            selectedCustomer = null,
            manualCustomerName = "",
            manualCustomerPhone = "",
            notes = ""
        ).getOrThrow()

        val hardDeleted = repository.deleteProductSafely(admin, product).getOrThrow()
        assertFalse(hardDeleted)
        val after = db.productDao().findById(product.id)!!
        assertEquals("INACTIVE", after.status)
    }
}
