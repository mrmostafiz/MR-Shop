package com.example.sync.queue

import com.example.data.entities.AuditLogEntity
import com.example.data.entities.CashBookEntryEntity
import com.example.data.entities.CustomerEntity
import com.example.data.entities.ExpenseEntity
import com.example.data.entities.PaymentEntity
import com.example.data.entities.ProductEntity
import com.example.data.entities.SaleEntity
import com.example.data.entities.SaleItemEntity
import com.example.data.entities.StockMovementEntity
import com.example.data.entities.SupplierEntity
import com.example.data.entities.TallyEntryEntity
import com.example.data.entities.TallyPersonEntity
import com.example.data.entities.UserEntity
import org.json.JSONObject

/**
 * Serializes local entities into clean JSON payloads for the SyncQueue.
 * SECURITY: Passwords and password hashes are NEVER sent to Google Sheets.
 */
object SyncPayloadMapper {

    fun userToJson(user: UserEntity): String = JSONObject().apply {
        put("uuid", user.uuid)
        put("username", user.username)
        put("fullName", user.fullName)
        put("role", user.role)
        put("isActive", user.isActive)
        put("createdAt", user.createdAt)
        put("updatedAt", user.updatedAt)
    }.toString()

    fun productToJson(p: ProductEntity): String = JSONObject().apply {
        put("uuid", p.uuid)
        put("name", p.name)
        put("sku", p.sku)
        put("barcode", p.barcode)
        put("category", p.category)
        put("brand", p.brand)
        put("modelNumber", p.modelNumber)
        put("purchasePrice", p.purchasePrice)
        put("sellingPrice", p.sellingPrice)
        put("wholesalePrice", p.wholesalePrice)
        put("currentStock", p.currentStock)
        put("minStockAlert", p.minStockAlert)
        put("supplierName", p.supplierName)
        put("warrantyPeriod", p.warrantyPeriod)
        put("serialOrImei", p.serialOrImei)
        put("status", p.status)
        put("updatedAt", p.updatedAt)
    }.toString()

    fun customerToJson(c: CustomerEntity): String = JSONObject().apply {
        put("uuid", c.uuid)
        put("name", c.name)
        put("phone", c.phone)
        put("address", c.address)
        put("totalPurchase", c.totalPurchase)
        put("totalPaid", c.totalPaid)
        put("totalDue", c.totalDue)
        put("isDefault", c.isDefault)
        put("isActive", c.isActive)
        put("updatedAt", c.updatedAt)
    }.toString()

    fun supplierToJson(s: SupplierEntity): String = JSONObject().apply {
        put("uuid", s.uuid)
        put("name", s.name)
        put("phone", s.phone)
        put("address", s.address)
        put("companyName", s.companyName)
        put("totalPurchased", s.totalPurchased)
        put("totalPaid", s.totalPaid)
        put("totalDue", s.totalDue)
        put("updatedAt", s.updatedAt)
    }.toString()

    fun saleToJson(s: SaleEntity): String = JSONObject().apply {
        put("uuid", s.uuid)
        put("invoiceNumber", s.invoiceNumber)
        put("customerUuid", s.customerUuid)
        put("customerName", s.customerName)
        put("customerPhone", s.customerPhone)
        put("subtotal", s.subtotal)
        put("discountAmount", s.discountAmount)
        put("grandTotal", s.grandTotal)
        put("paidAmount", s.paidAmount)
        put("dueAmount", s.dueAmount)
        put("totalPurchaseCost", s.totalPurchaseCost)
        put("grossProfit", s.grossProfit)
        put("paymentMethod", if (s.customPaymentMethod.isNotBlank()) s.customPaymentMethod else s.paymentMethod)
        put("notes", s.notes)
        put("userId", s.userId)
        put("userName", s.userName)
        put("saleDate", s.saleDate)
        put("updatedAt", s.updatedAt)
    }.toString()

    fun saleItemToJson(item: SaleItemEntity): String = JSONObject().apply {
        put("uuid", item.uuid)
        put("saleUuid", item.saleUuid)
        put("productUuid", item.productUuid)
        put("productName", item.productName)
        put("sku", item.sku)
        put("quantity", item.quantity)
        put("returnedQuantity", item.returnedQuantity)
        put("unitPrice", item.unitPrice)
        put("purchasePrice", item.purchasePrice)
        put("discount", item.discount)
        put("lineTotal", item.lineTotal)
        put("lineProfit", item.lineProfit)
        put("warrantyPeriod", item.warrantyPeriod)
        put("serialOrImei", item.serialOrImei)
    }.toString()

    fun paymentToJson(p: PaymentEntity): String = JSONObject().apply {
        put("uuid", p.uuid)
        put("referenceType", p.referenceType)
        put("referenceUuid", p.referenceUuid)
        put("partyType", p.partyType)
        put("partyName", p.partyName)
        put("amount", p.amount)
        put("paymentMethod", if (p.customPaymentMethod.isNotBlank()) p.customPaymentMethod else p.paymentMethod)
        put("direction", p.direction)
        put("notes", p.notes)
        put("userId", p.userId)
        put("paymentDate", p.paymentDate)
    }.toString()

    fun expenseToJson(e: ExpenseEntity): String = JSONObject().apply {
        put("uuid", e.uuid)
        put("title", e.title)
        put("category", e.category)
        put("amount", e.amount)
        put("expenseDate", e.expenseDate)
        put("paymentMethod", if (e.customPaymentMethod.isNotBlank()) e.customPaymentMethod else e.paymentMethod)
        put("description", e.description)
        put("userId", e.userId)
        put("updatedAt", e.updatedAt)
    }.toString()

    fun stockMovementToJson(m: StockMovementEntity): String = JSONObject().apply {
        put("uuid", m.uuid)
        put("productUuid", m.productUuid)
        put("productName", m.productName)
        put("movementType", m.movementType)
        put("quantityDelta", m.quantityDelta)
        put("stockBefore", m.stockBefore)
        put("stockAfter", m.stockAfter)
        put("unitCost", m.unitCost)
        put("referenceUuid", m.referenceUuid)
        put("notes", m.notes)
        put("userId", m.userId)
        put("createdAt", m.createdAt)
    }.toString()

    fun cashBookToJson(c: CashBookEntryEntity): String = JSONObject().apply {
        put("uuid", c.uuid)
        put("entryType", c.entryType)
        put("sourceType", c.sourceType)
        put("referenceUuid", c.referenceUuid)
        put("description", c.description)
        put("amount", c.amount)
        put("balanceAfter", c.balanceAfter)
        put("entryDate", c.entryDate)
        put("createdAt", c.createdAt)
        put("userId", c.userId)
    }.toString()

    fun auditLogToJson(a: AuditLogEntity): String = JSONObject().apply {
        put("uuid", a.uuid)
        put("userId", a.userId)
        put("username", a.username)
        put("action", a.action)
        put("entityType", a.entityType)
        put("entityUuid", a.entityUuid)
        put("details", a.details)
        put("createdAt", a.createdAt)
    }.toString()

    fun tallyPersonToJson(p: TallyPersonEntity): String = JSONObject().apply {
        put("uuid", p.uuid)
        put("name", p.name)
        put("phone", p.phone)
        put("address", p.address)
        put("photoData", p.photoData)
        put("notes", p.notes)
        put("totalGiven", p.totalGiven)
        put("totalReceived", p.totalReceived)
        put("netBalance", p.netBalance)
        put("lastEntryAt", p.lastEntryAt)
        put("createdAt", p.createdAt)
        put("updatedAt", p.updatedAt)
    }.toString()

    fun tallyEntryToJson(e: TallyEntryEntity): String = JSONObject().apply {
        put("uuid", e.uuid)
        put("personUuid", e.personUuid)
        put("personName", e.personName)
        put("entryType", e.entryType)
        put("amount", e.amount)
        put("purpose", e.purpose)
        put("notes", e.notes)
        put("entryDate", e.entryDate)
        put("userId", e.userId)
        put("createdAt", e.createdAt)
        put("updatedAt", e.updatedAt)
    }.toString()

    fun shopSettingsToJson(
        settings: com.example.utils.ShopSettingsState,
        updatedAt: Long = settings.shopProfileUpdatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
    ): String = JSONObject().apply {
        put("uuid", "shop_profile_settings")
        put("shopName", settings.shopName)
        put("ownerName", settings.ownerName)
        put("shopAddress", settings.shopAddress)
        put("shopPhone", settings.shopPhone)
        put("shopEmail", settings.shopEmail)
        put("shopLogoData", settings.shopLogoUri.takeIf { it.startsWith("data:image/") } ?: "")
        put("facebookPageUrl", settings.facebookPageUrl)
        put("invoiceFooter", settings.invoiceFooter)
        put("invoiceLanguage", settings.invoiceLanguage.code)
        put("updatedAt", updatedAt)
    }.toString()
}
