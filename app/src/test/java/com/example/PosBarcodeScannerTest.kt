package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.database.MrShopDatabase
import com.example.data.entities.ProductEntity
import com.example.data.repository.AuthResult
import com.example.data.repository.ShopRepository
import com.example.sync.SyncManager
import com.example.ui.sales.CartAddResult
import com.example.ui.sales.PosViewModel
import com.example.utils.SecurePreferences
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PosBarcodeScannerTest {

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
    fun `findProductForPosScan resolves barcode sku serial JSON and key-value QR payloads for active products`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val activeProduct = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Mi Router 4C",
                sku = "MI-R4C",
                barcode = "8901234500112",
                serialOrImei = "SN-99887766",
                purchasePrice = 1100.0,
                sellingPrice = 1550.0,
                currentStock = 4,
                minStockAlert = 2
            )
        ).getOrThrow()

        repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Discontinued Cable",
                sku = "OLD-CAB",
                barcode = "999000111222",
                purchasePrice = 50.0,
                sellingPrice = 100.0,
                currentStock = 5,
                status = "INACTIVE"
            )
        ).getOrThrow()

        assertEquals(activeProduct.id, repository.findProductForPosScan("8901234500112")?.id)
        assertEquals(activeProduct.id, repository.findProductForPosScan("mi-r4c")?.id)
        assertEquals(activeProduct.id, repository.findProductForPosScan("sn-99887766")?.id)
        assertEquals(
            activeProduct.id,
            repository.findProductForPosScan("""{"barcode":"8901234500112","qty":1}""")?.id
        )
        assertEquals(
            activeProduct.id,
            repository.findProductForPosScan("SKU:MI-R4C;BATCH:A1")?.id
        )
        assertNull(repository.findProductForPosScan("999000111222"))
        assertNull(repository.findProductForPosScan("UNKNOWN-CODE"))
    }

    @Test
    fun `PosViewModel scanned add enforces stock limits and supports rapid quantity increments`() = runTest {
        repository.ensureSeeded()
        val admin = (repository.login("admin", "ChangeMe123!") as AuthResult.Success).user

        val limited = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "USB-C Hub",
                sku = "HUB-01",
                barcode = "7778889990001",
                purchasePrice = 900.0,
                sellingPrice = 1350.0,
                currentStock = 2,
                minStockAlert = 1
            )
        ).getOrThrow()

        val empty = repository.saveProduct(
            actor = admin,
            product = ProductEntity(
                name = "Out of Stock Earbuds",
                sku = "EAR-00",
                barcode = "7778889990002",
                purchasePrice = 500.0,
                sellingPrice = 850.0,
                currentStock = 0,
                minStockAlert = 2
            )
        ).getOrThrow()

        val vm = PosViewModel(repository)

        val outRes = vm.addProductToCart(empty, allowNegativeStock = false)
        assertTrue(outRes is CartAddResult.OutOfStock)
        assertTrue(vm.uiState.value.cart.isEmpty())

        val firstAdd = vm.addProductToCart(limited, allowNegativeStock = false)
        assertTrue(firstAdd is CartAddResult.Added && firstAdd.newQuantity == 1)

        val secondAdd = vm.addProductToCart(limited, allowNegativeStock = false)
        assertTrue(secondAdd is CartAddResult.Added && secondAdd.newQuantity == 2)

        val thirdBlocked = vm.addProductToCart(limited, allowNegativeStock = false)
        assertTrue(thirdBlocked is CartAddResult.StockLimitReached)

        val cartItem = vm.uiState.value.cart.firstOrNull()
        assertNotNull(cartItem)
        assertEquals(2, cartItem!!.quantity)
        assertEquals(2700.0, vm.uiState.value.grandTotal, 0.01)
    }
}
