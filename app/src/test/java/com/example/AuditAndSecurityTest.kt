package com.example

import com.example.data.entities.ExpenseEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.StockMovementEntity
import com.example.domain.models.AuditReportHelper
import com.example.utils.PasswordHasher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest
import java.time.ZoneOffset
import java.time.ZonedDateTime

class AuditAndSecurityTest {

    @Test
    fun pinFormatRequiresSixToEightNumericDigits() {
        assertFalse(PasswordHasher.isValidPinFormat(""))
        assertFalse(PasswordHasher.isValidPinFormat("1234"))
        assertFalse(PasswordHasher.isValidPinFormat("12345"))
        assertTrue(PasswordHasher.isValidPinFormat("123456"))
        assertTrue(PasswordHasher.isValidPinFormat("1234567"))
        assertTrue(PasswordHasher.isValidPinFormat("12345678"))
        assertFalse(PasswordHasher.isValidPinFormat("123456789"))
        assertFalse(PasswordHasher.isValidPinFormat("12a456"))
    }

    @Test
    fun pinHashSupportsPbkdf2AndLegacySha256Hex() {
        val pbkdf2 = PasswordHasher.hashPin("654321")
        assertTrue(pbkdf2.contains(":"))
        assertTrue(PasswordHasher.verifyFlexiblePin("654321", pbkdf2))
        assertFalse(PasswordHasher.verifyFlexiblePin("123456", pbkdf2))

        val legacySha256Hex = MessageDigest.getInstance("SHA-256")
            .digest("789012".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        assertTrue(PasswordHasher.verifyFlexiblePin("789012", legacySha256Hex))
        assertFalse(PasswordHasher.verifyFlexiblePin("000000", legacySha256Hex))
    }

    @Test
    fun auditReportFiltersPositiveStockAndComputesPeriodFinancials() {
        val inRangeStart = 1_700_000_000_000L
        val inRangeEnd = 1_700_100_000_000L
        val products = listOf(
            ProductEntity(uuid = "p1", name = "Router X", sku = "RX", purchasePrice = 1200.0, currentStock = 5),
            ProductEntity(uuid = "p2", name = "Out Of Stock Cable", sku = "OC", purchasePrice = 500.0, currentStock = 0),
            ProductEntity(uuid = "p3", name = "Adapter 12V", sku = "AD", purchasePrice = 250.0, currentStock = 4)
        )
        val sales = listOf(
            SaleEntity(
                uuid = "s1",
                invoiceNumber = "INV-1",
                customerName = "Walk-in",
                subtotal = 5000.0,
                discountAmount = 0.0,
                grandTotal = 5000.0,
                paidAmount = 5000.0,
                dueAmount = 0.0,
                totalPurchaseCost = 3500.0,
                grossProfit = 1500.0,
                paymentMethod = "CASH",
                userId = "u1",
                userName = "Admin",
                saleDate = inRangeStart + 1000L
            ),
            SaleEntity(
                uuid = "s2",
                invoiceNumber = "INV-2",
                customerName = "Old",
                subtotal = 9000.0,
                discountAmount = 0.0,
                grandTotal = 9000.0,
                paidAmount = 9000.0,
                dueAmount = 0.0,
                totalPurchaseCost = 7000.0,
                grossProfit = 2000.0,
                paymentMethod = "CASH",
                userId = "u1",
                userName = "Admin",
                saleDate = inRangeStart - 5000L
            )
        )
        val movements = listOf(
            StockMovementEntity(
                uuid = "m1",
                productId = 1L,
                productUuid = "p1",
                productName = "Router X",
                movementType = "PURCHASE",
                quantityDelta = 5,
                stockBefore = 0,
                stockAfter = 5,
                unitCost = 1200.0,
                userId = "u1",
                createdAt = inRangeStart + 500L
            ),
            StockMovementEntity(
                uuid = "m2",
                productId = 1L,
                productUuid = "p1",
                productName = "Router X",
                movementType = "SALE",
                quantityDelta = -2,
                stockBefore = 5,
                stockAfter = 3,
                unitCost = 1200.0,
                userId = "u1",
                createdAt = inRangeStart + 1000L
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                uuid = "e1",
                title = "Shop Rent",
                category = "Rent",
                amount = 400.0,
                expenseDate = inRangeStart + 2000L,
                paymentMethod = "CASH",
                userId = "u1"
            )
        )

        val report = AuditReportHelper.compute(
            products = products,
            sales = sales,
            stockMovements = movements,
            expenses = expenses,
            startMs = inRangeStart,
            endMs = inRangeEnd
        )

        // Excludes zero-stock product
        assertEquals(2, report.stockedRows.size)
        assertEquals(9, report.totalStockUnits)
        assertEquals(5 * 1200.0 + 4 * 250.0, report.totalStockPurchaseValue, 0.001)
        assertEquals(1, report.salesCount)
        assertEquals(5000.0, report.totalSales, 0.001)
        assertEquals(6000.0, report.totalPurchases, 0.001)
        assertEquals(400.0, report.totalExpenses, 0.001)
        assertEquals(1500.0, report.grossProfit, 0.001)
        assertEquals(1100.0, report.netProfit, 0.001)
    }

    @Test
    fun completedMonthsNeedingReportFormatsFebruary2026AndSkipsUploaded() {
        val zone = ZoneOffset.UTC
        val nowMs = ZonedDateTime.of(2026, 4, 5, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val earliestMs = ZonedDateTime.of(2026, 1, 15, 8, 0, 0, 0, zone).toInstant().toEpochMilli()

        val pending = AuditReportHelper.completedMonthsNeedingReport(
            nowMs = nowMs,
            earliestActivityMs = earliestMs,
            uploadedPeriods = setOf("2026-01"),
            zone = zone
        )

        assertEquals(listOf("2026-02", "2026-03"), pending.map { it.periodKey })
        assertEquals("February 2026", pending[0].folderName)
        assertEquals("Audit_Report_February_2026.pdf", pending[0].fileName)
        assertEquals("March 2026", pending[1].folderName)
    }
}
