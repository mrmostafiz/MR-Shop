package com.example.utils

import android.content.Context
import android.util.Base64
import androidx.room.withTransaction
import com.example.data.database.MrShopDatabase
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
import com.example.domain.models.AppPermission
import com.example.domain.models.UserRole
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

data class BackupBuildResult(
    val jsonString: String,
    val totalRecords: Int,
    val exportedAt: Long
)

data class BackupInspection(
    val exportedAt: Long,
    val totalRecordsInBackup: Int,
    val productsCount: Int,
    val salesCount: Int,
    val customersCount: Int,
    val suppliersCount: Int,
    val expensesCount: Int,
    val paymentsCount: Int,
    val newerLocalRecordsCount: Int,
    val backupKeyFingerprint: String,
    val tallyPersonsCount: Int = 0,
    val tallyEntriesCount: Int = 0
)

data class WrappedKeyData(
    val keyFingerprint: String,
    val wrappedKeyCiphertextB64: String,
    val ivB64: String,
    val saltB64: String,
    val iterations: Int
)

data class DecryptedBackupResult(
    val plainBytes: ByteArray,
    val plainSha256: String,
    val keyFingerprint: String,
    val recoveredMasterKey: ByteArray? = null
)

object BackupHelper {

    private const val ENC_MAGIC_V1 = "MRSHOP_ENC_V1"
    private const val ENC_MAGIC_V2 = "MRSHOP_ENC_V2"
    private const val KEY_BUNDLE_MAGIC = "MRSHOP_KEY_V1"
    private const val PBKDF2_ITERATIONS = 65_536

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun md5Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("MD5").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun keyFingerprint(keyBytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(keyBytes)
        return digest.take(8).joinToString("") { "%02x".format(it) }
    }

    suspend fun buildFullBackupWithStats(db: MrShopDatabase): BackupBuildResult {
        val exportedAt = System.currentTimeMillis()
        var totalRecords = 0
        val root = JSONObject()
        root.put("version", 3)
        root.put("app", "MR Shop")
        root.put("exportedAt", exportedAt)

        val productsArr = JSONArray()
        db.productDao().getAll().forEach { p ->
            productsArr.put(JSONObject().apply {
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
                put("imageUri", p.imageUri)
                put("description", p.description)
                put("supplierId", p.supplierId ?: JSONObject.NULL)
                put("supplierName", p.supplierName)
                put("warrantyPeriod", p.warrantyPeriod)
                put("serialOrImei", p.serialOrImei)
                put("status", p.status)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
                put("syncStatus", p.syncStatus)
            })
            totalRecords++
        }
        root.put("products", productsArr)

        val customersArr = JSONArray()
        db.customerDao().getAll().forEach { c ->
            customersArr.put(JSONObject().apply {
                put("uuid", c.uuid)
                put("name", c.name)
                put("phone", c.phone)
                put("address", c.address)
                put("totalPurchase", c.totalPurchase)
                put("totalPaid", c.totalPaid)
                put("totalDue", c.totalDue)
                put("isDefault", c.isDefault)
                put("isActive", c.isActive)
                put("createdAt", c.createdAt)
                put("updatedAt", c.updatedAt)
                put("syncStatus", c.syncStatus)
            })
            totalRecords++
        }
        root.put("customers", customersArr)

        val suppliersArr = JSONArray()
        db.supplierDao().getAll().forEach { s ->
            suppliersArr.put(JSONObject().apply {
                put("uuid", s.uuid)
                put("name", s.name)
                put("phone", s.phone)
                put("address", s.address)
                put("companyName", s.companyName)
                put("totalPurchased", s.totalPurchased)
                put("totalPaid", s.totalPaid)
                put("totalDue", s.totalDue)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)
                put("syncStatus", s.syncStatus)
            })
            totalRecords++
        }
        root.put("suppliers", suppliersArr)

        val salesArr = JSONArray()
        db.saleDao().getAllSales().forEach { sale ->
            salesArr.put(JSONObject().apply {
                put("uuid", sale.uuid)
                put("invoiceNumber", sale.invoiceNumber)
                put("customerUuid", sale.customerUuid)
                put("customerName", sale.customerName)
                put("customerPhone", sale.customerPhone)
                put("subtotal", sale.subtotal)
                put("discountAmount", sale.discountAmount)
                put("grandTotal", sale.grandTotal)
                put("paidAmount", sale.paidAmount)
                put("dueAmount", sale.dueAmount)
                put("totalPurchaseCost", sale.totalPurchaseCost)
                put("grossProfit", sale.grossProfit)
                put("paymentMethod", sale.paymentMethod)
                put("customPaymentMethod", sale.customPaymentMethod)
                put("notes", sale.notes)
                put("userId", sale.userId)
                put("userName", sale.userName)
                put("saleDate", sale.saleDate)
                put("createdAt", sale.createdAt)
                put("updatedAt", sale.updatedAt)
                put("syncStatus", sale.syncStatus)
            })
            totalRecords++
        }
        root.put("sales", salesArr)

        val saleItemsArr = JSONArray()
        db.saleDao().getAllSaleItems().forEach { item ->
            saleItemsArr.put(JSONObject().apply {
                put("uuid", item.uuid)
                put("saleUuid", item.saleUuid)
                put("productUuid", item.productUuid)
                put("productName", item.productName)
                put("sku", item.sku)
                put("quantity", item.quantity)
                put("unitPrice", item.unitPrice)
                put("purchasePrice", item.purchasePrice)
                put("discount", item.discount)
                put("lineTotal", item.lineTotal)
                put("lineProfit", item.lineProfit)
                put("warrantyPeriod", item.warrantyPeriod)
                put("serialOrImei", item.serialOrImei)
                put("returnedQuantity", item.returnedQuantity)
            })
            totalRecords++
        }
        root.put("saleItems", saleItemsArr)

        val paymentsArr = JSONArray()
        db.paymentDao().getAll().forEach { pay ->
            paymentsArr.put(JSONObject().apply {
                put("uuid", pay.uuid)
                put("referenceType", pay.referenceType)
                put("referenceUuid", pay.referenceUuid)
                put("partyType", pay.partyType)
                put("partyId", pay.partyId ?: JSONObject.NULL)
                put("partyName", pay.partyName)
                put("amount", pay.amount)
                put("paymentMethod", pay.paymentMethod)
                put("customPaymentMethod", pay.customPaymentMethod)
                put("direction", pay.direction)
                put("notes", pay.notes)
                put("userId", pay.userId)
                put("paymentDate", pay.paymentDate)
                put("createdAt", pay.createdAt)
                put("syncStatus", pay.syncStatus)
            })
            totalRecords++
        }
        root.put("payments", paymentsArr)

        val expensesArr = JSONArray()
        db.expenseDao().getAll().forEach { e ->
            expensesArr.put(JSONObject().apply {
                put("uuid", e.uuid)
                put("title", e.title)
                put("category", e.category)
                put("amount", e.amount)
                put("expenseDate", e.expenseDate)
                put("paymentMethod", e.paymentMethod)
                put("customPaymentMethod", e.customPaymentMethod)
                put("description", e.description)
                put("receiptImageUri", e.receiptImageUri)
                put("userId", e.userId)
                put("createdAt", e.createdAt)
                put("updatedAt", e.updatedAt)
                put("syncStatus", e.syncStatus)
            })
            totalRecords++
        }
        root.put("expenses", expensesArr)

        val stockArr = JSONArray()
        db.stockMovementDao().getAll().forEach { mv ->
            stockArr.put(JSONObject().apply {
                put("uuid", mv.uuid)
                put("productUuid", mv.productUuid)
                put("productName", mv.productName)
                put("movementType", mv.movementType)
                put("quantityDelta", mv.quantityDelta)
                put("stockBefore", mv.stockBefore)
                put("stockAfter", mv.stockAfter)
                put("unitCost", mv.unitCost)
                put("referenceUuid", mv.referenceUuid)
                put("notes", mv.notes)
                put("userId", mv.userId)
                put("createdAt", mv.createdAt)
                put("syncStatus", mv.syncStatus)
            })
            totalRecords++
        }
        root.put("stockMovements", stockArr)

        val cashArr = JSONArray()
        db.cashBookDao().getAll().forEach { cb ->
            cashArr.put(JSONObject().apply {
                put("uuid", cb.uuid)
                put("entryType", cb.entryType)
                put("sourceType", cb.sourceType)
                put("referenceUuid", cb.referenceUuid)
                put("description", cb.description)
                put("amount", cb.amount)
                put("balanceAfter", cb.balanceAfter)
                put("entryDate", cb.entryDate)
                put("userId", cb.userId)
                put("createdAt", cb.createdAt)
                put("syncStatus", cb.syncStatus)
            })
            totalRecords++
        }
        root.put("cashBookEntries", cashArr)

        val auditArr = JSONArray()
        db.auditLogDao().getAll().forEach { log ->
            auditArr.put(JSONObject().apply {
                put("uuid", log.uuid)
                put("userId", log.userId)
                put("username", log.username)
                put("action", log.action)
                put("entityType", log.entityType)
                put("entityUuid", log.entityUuid)
                put("details", log.details)
                put("createdAt", log.createdAt)
                put("syncStatus", log.syncStatus)
            })
            totalRecords++
        }
        root.put("auditLogs", auditArr)

        // Non-secret user directory metadata only — NEVER export passwordHash or pinHash
        val usersArr = JSONArray()
        db.userDao().getAll().forEach { u ->
            usersArr.put(JSONObject().apply {
                put("uuid", u.uuid)
                put("username", u.username)
                put("fullName", u.fullName)
                put("role", u.role)
                put("permissionsRaw", u.permissionsRaw)
                put("isActive", u.isActive)
                put("createdAt", u.createdAt)
                put("updatedAt", u.updatedAt)
            })
            totalRecords++
        }
        root.put("users", usersArr)

        val tallyPersonsArr = JSONArray()
        db.tallyPersonDao().getAll().forEach { tp ->
            tallyPersonsArr.put(JSONObject().apply {
                put("uuid", tp.uuid)
                put("name", tp.name)
                put("phone", tp.phone)
                put("address", tp.address)
                put("photoData", tp.photoData)
                put("notes", tp.notes)
                put("totalGiven", tp.totalGiven)
                put("totalReceived", tp.totalReceived)
                put("netBalance", tp.netBalance)
                put("lastEntryAt", tp.lastEntryAt)
                put("createdAt", tp.createdAt)
                put("updatedAt", tp.updatedAt)
                put("syncStatus", tp.syncStatus)
            })
            totalRecords++
        }
        root.put("tallyPersons", tallyPersonsArr)

        val tallyEntriesArr = JSONArray()
        db.tallyEntryDao().getAll().forEach { te ->
            tallyEntriesArr.put(JSONObject().apply {
                put("uuid", te.uuid)
                put("personUuid", te.personUuid)
                put("personName", te.personName)
                put("entryType", te.entryType)
                put("amount", te.amount)
                put("purpose", te.purpose)
                put("notes", te.notes)
                put("entryDate", te.entryDate)
                put("userId", te.userId)
                put("createdAt", te.createdAt)
                put("updatedAt", te.updatedAt)
                put("syncStatus", te.syncStatus)
            })
            totalRecords++
        }
        root.put("tallyEntries", tallyEntriesArr)

        return BackupBuildResult(
            jsonString = root.toString(),
            totalRecords = totalRecords,
            exportedAt = exportedAt
        )
    }

    suspend fun buildFullBackupJsonString(db: MrShopDatabase): String =
        buildFullBackupWithStats(db).jsonString

    suspend fun exportFullBackupJson(context: Context, db: MrShopDatabase): File {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "mr_shop_backup_$stamp.json")
        file.writeText(buildFullBackupJsonString(db), Charsets.UTF_8)
        return file
    }

    suspend fun createLocalSafetyBackup(context: Context, db: MrShopDatabase): File {
        val dir = File(context.filesDir, "backups").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(dir, "mr_shop_safety_pre_restore_$stamp.json")
        file.writeText(buildFullBackupJsonString(db), Charsets.UTF_8)
        // Retain at most 5 local safety snapshots so app storage stays ultra-light
        dir.listFiles { f -> f.name.startsWith("mr_shop_safety_pre_restore_") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(5)
            ?.forEach { it.delete() }
        return file
    }

    fun createBackupZipBytes(
        jsonString: String,
        tier: String = "MANUAL",
        periodKey: String = ""
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            zos.putNextEntry(ZipEntry("mr_shop_backup.json"))
            zos.write(jsonString.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            val manifest = JSONObject().apply {
                put("app", "MR Shop")
                put("version", 3)
                put("tier", tier)
                put("periodKey", periodKey)
                put("createdAt", System.currentTimeMillis())
                put("encrypted", true)
            }.toString(2)
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest.toByteArray(Charsets.UTF_8))
            zos.closeEntry()
        }
        return baos.toByteArray()
    }

    fun extractBackupJsonFromZipBytes(zipBytes: ByteArray): Result<String> {
        return runCatching {
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var fallbackJson: String? = null
                while (true) {
                    val entry = zis.nextEntry ?: break
                    if (!entry.isDirectory) {
                        val content = zis.readBytes().toString(Charsets.UTF_8)
                        if (entry.name.endsWith("mr_shop_backup.json", ignoreCase = true)) {
                            return@runCatching content
                        }
                        if (entry.name.endsWith(".json", ignoreCase = true) &&
                            !entry.name.endsWith("manifest.json", ignoreCase = true)
                        ) {
                            fallbackJson = content
                        }
                    }
                    zis.closeEntry()
                }
                fallbackJson ?: throw IllegalStateException("No backup JSON found inside ZIP archive")
            }
        }
    }

    fun wrapMasterKeyWithPassphrase(masterKey: ByteArray, passphrase: String): WrappedKeyData {
        require(masterKey.size == 32) { "Master key must be 256-bit" }
        require(passphrase.length >= 6) { "Recovery passphrase must be at least 6 characters" }
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val wrappingKey = deriveKeyFromPassphrase(passphrase, salt, PBKDF2_ITERATIONS)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(128, iv))
        val wrapped = cipher.doFinal(masterKey)
        return WrappedKeyData(
            keyFingerprint = keyFingerprint(masterKey),
            wrappedKeyCiphertextB64 = Base64.encodeToString(wrapped, Base64.NO_WRAP),
            ivB64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP),
            iterations = PBKDF2_ITERATIONS
        )
    }

    fun unwrapMasterKeyWithPassphrase(wrapped: WrappedKeyData, passphrase: String): Result<ByteArray> {
        return runCatching {
            if (passphrase.isBlank()) throw SecurityException("Recovery passphrase required")
            val salt = Base64.decode(wrapped.saltB64, Base64.NO_WRAP)
            val iv = Base64.decode(wrapped.ivB64, Base64.NO_WRAP)
            val ciphertext = Base64.decode(wrapped.wrappedKeyCiphertextB64, Base64.NO_WRAP)
            val wrappingKey = deriveKeyFromPassphrase(passphrase, salt, wrapped.iterations.coerceAtLeast(1000))
            try {
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(wrappingKey, "AES"), GCMParameterSpec(128, iv))
                val decoded = cipher.doFinal(ciphertext)
                require(decoded.size == 32) { "Recovered key has invalid length" }
                decoded
            } catch (e: AEADBadTagException) {
                throw SecurityException("Incorrect recovery passphrase", e)
            }
        }
    }

    fun exportRecoveryKeyBundle(
        masterKey: ByteArray,
        passphrase: String,
        deviceLabel: String = "Android"
    ): String {
        val wrapped = wrapMasterKeyWithPassphrase(masterKey, passphrase)
        return JSONObject().apply {
            put("format", KEY_BUNDLE_MAGIC)
            put("keyFingerprint", wrapped.keyFingerprint)
            put("wrappedKey", wrapped.wrappedKeyCiphertextB64)
            put("iv", wrapped.ivB64)
            put("salt", wrapped.saltB64)
            put("iterations", wrapped.iterations)
            put("deviceLabel", deviceLabel)
            put("exportedAt", System.currentTimeMillis())
        }.toString(2)
    }

    fun importRecoveryKeyBundle(bundleJson: String, passphrase: String): Result<ByteArray> {
        return runCatching {
            val obj = JSONObject(bundleJson)
            require(obj.optString("format") == KEY_BUNDLE_MAGIC) { "Unsupported recovery key bundle format" }
            val wrapped = WrappedKeyData(
                keyFingerprint = obj.optString("keyFingerprint"),
                wrappedKeyCiphertextB64 = obj.getString("wrappedKey"),
                ivB64 = obj.getString("iv"),
                saltB64 = obj.getString("salt"),
                iterations = obj.optInt("iterations", PBKDF2_ITERATIONS)
            )
            unwrapMasterKeyWithPassphrase(wrapped, passphrase).getOrThrow()
        }
    }

    /**
     * Encrypts backup bytes using AES-256-GCM authenticated encryption (MRSHOP_ENC_V2).
     * Always encrypts payload with the Keystore-protected 256-bit DEK (`masterKey`),
     * and if a recovery `passphrase` is provided, also embeds a passphrase-wrapped copy of the DEK
     * so authorized admins can restore single backup files on a new device without losing data!
     */
    fun encryptBackupBytes(
        plainBytes: ByteArray,
        masterKey: ByteArray,
        passphrase: String = "",
        recordCount: Int = 0
    ): ByteArray {
        require(masterKey.size == 32) { "Master key must be 256 bits" }
        val random = SecureRandom()
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val plainSha = sha256Hex(plainBytes)
        val fp = keyFingerprint(masterKey)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(masterKey, "AES"), GCMParameterSpec(128, iv))
        val encrypted = cipher.doFinal(plainBytes)

        val envelope = JSONObject().apply {
            put("format", ENC_MAGIC_V2)
            put("alg", "AES-256-GCM")
            put("kdf", if (passphrase.isNotBlank()) "KEYSTORE_PLUS_RECOVERY" else "KEYSTORE_MASTER")
            put("keyFingerprint", fp)
            put("plainSha256", plainSha)
            put("recordCount", recordCount)
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ciphertext", Base64.encodeToString(encrypted, Base64.NO_WRAP))
            put("plainSize", plainBytes.size)
            put("createdAt", System.currentTimeMillis())
            if (passphrase.isNotBlank()) {
                val wrapped = wrapMasterKeyWithPassphrase(masterKey, passphrase)
                put("wrappedDek", wrapped.wrappedKeyCiphertextB64)
                put("wrappedIv", wrapped.ivB64)
                put("wrappedSalt", wrapped.saltB64)
                put("wrappedIterations", wrapped.iterations)
            }
        }
        return envelope.toString().toByteArray(Charsets.UTF_8)
    }

    fun decryptBackupBytes(
        encryptedBytes: ByteArray,
        masterKey: ByteArray,
        passphrase: String = "",
        expectedPlainSha256: String = ""
    ): Result<DecryptedBackupResult> {
        return runCatching {
            val text = encryptedBytes.toString(Charsets.UTF_8).trim()
            if (!text.startsWith("{")) {
                // Unencrypted ZIP or invalid file: verify valid ZIP before accepting
                extractBackupJsonFromZipBytes(encryptedBytes).getOrThrow()
                val sha = sha256Hex(encryptedBytes)
                if (expectedPlainSha256.isNotBlank() && !expectedPlainSha256.equals(sha, ignoreCase = true)) {
                    throw SecurityException("Backup integrity verification failed (SHA-256 mismatch)")
                }
                return@runCatching DecryptedBackupResult(encryptedBytes, sha, "")
            }

            val envelope = JSONObject(text)
            val format = envelope.optString("format")
            if (format != ENC_MAGIC_V1 && format != ENC_MAGIC_V2) {
                // Verify it's actually an unencrypted MR Shop JSON payload, not garbage JSON
                require(envelope.has("products") && envelope.has("sales")) {
                    "Corrupted or unrecognized backup format"
                }
                val sha = sha256Hex(encryptedBytes)
                return@runCatching DecryptedBackupResult(encryptedBytes, sha, "")
            }

            val iv = Base64.decode(envelope.getString("iv"), Base64.NO_WRAP)
            val cipherData = Base64.decode(envelope.getString("ciphertext"), Base64.NO_WRAP)
            val envelopePlainSha = envelope.optString("plainSha256")
            val envelopeFp = envelope.optString("keyFingerprint")

            var recoveredKey: ByteArray? = null
            val candidateKeys = mutableListOf<ByteArray>()

            if (format == ENC_MAGIC_V1) {
                val kdf = envelope.optString("kdf", "KEYSTORE_MASTER")
                if (kdf == "PBKDF2") {
                    if (passphrase.isBlank()) {
                        throw SecurityException("This backup is protected by a recovery passphrase. Enter it before restoring.")
                    }
                    val salt = Base64.decode(envelope.getString("salt"), Base64.NO_WRAP)
                    val iterations = envelope.optInt("iterations", PBKDF2_ITERATIONS)
                    candidateKeys.add(deriveKeyFromPassphrase(passphrase, salt, iterations))
                } else {
                    candidateKeys.add(masterKey)
                }
            } else {
                // V2: try local masterKey first; if fingerprint differs and wrappedDek + passphrase exist, unwrap DEK!
                if (masterKey.size == 32 && (envelopeFp.isBlank() || envelopeFp == keyFingerprint(masterKey))) {
                    candidateKeys.add(masterKey)
                }
                if (envelope.has("wrappedDek") && passphrase.isNotBlank()) {
                    val wrapped = WrappedKeyData(
                        keyFingerprint = envelopeFp,
                        wrappedKeyCiphertextB64 = envelope.getString("wrappedDek"),
                        ivB64 = envelope.getString("wrappedIv"),
                        saltB64 = envelope.getString("wrappedSalt"),
                        iterations = envelope.optInt("wrappedIterations", PBKDF2_ITERATIONS)
                    )
                    val unwrapped = unwrapMasterKeyWithPassphrase(wrapped, passphrase).getOrThrow()
                    recoveredKey = unwrapped
                    candidateKeys.add(0, unwrapped)
                } else if (candidateKeys.isEmpty() && masterKey.size == 32) {
                    candidateKeys.add(masterKey)
                }
            }

            if (candidateKeys.isEmpty()) {
                throw SecurityException("Missing decryption key or recovery passphrase for backup.")
            }

            var plainBytes: ByteArray? = null
            var lastError: Throwable? = null
            for (key in candidateKeys) {
                try {
                    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                    cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
                    plainBytes = cipher.doFinal(cipherData)
                    break
                } catch (badTag: AEADBadTagException) {
                    lastError = badTag
                }
            }

            val decrypted = plainBytes ?: throw SecurityException(
                if (envelope.has("wrappedDek") && passphrase.isBlank()) {
                    "Backup belongs to another device key. Enter your Recovery Passphrase or import your Recovery Key."
                } else if (passphrase.isNotBlank()) {
                    "Incorrect recovery passphrase or corrupted backup file."
                } else {
                    "Decryption failed: backup belongs to a different device key or is corrupted."
                },
                lastError
            )

            val actualPlainSha = sha256Hex(decrypted)
            if (envelopePlainSha.isNotBlank() && !envelopePlainSha.equals(actualPlainSha, ignoreCase = true)) {
                throw SecurityException("Corrupted backup detected (SHA-256 integrity mismatch). Restoration aborted.")
            }
            if (expectedPlainSha256.isNotBlank() && !expectedPlainSha256.equals(actualPlainSha, ignoreCase = true)) {
                throw SecurityException("Cloud manifest checksum mismatch. Restoration aborted.")
            }

            DecryptedBackupResult(
                plainBytes = decrypted,
                plainSha256 = actualPlainSha,
                keyFingerprint = envelopeFp,
                recoveredMasterKey = recoveredKey
            )
        }
    }

    suspend fun inspectBackupForRestore(
        db: MrShopDatabase,
        jsonString: String,
        keyFingerprint: String = ""
    ): Result<BackupInspection> {
        return runCatching {
            val root = JSONObject(jsonString)
            require(root.has("products") && root.has("sales")) {
                "Incomplete or corrupted backup payload: missing core tables."
            }
            val exportedAt = root.optLong("exportedAt", 0L)
            val pCount = root.optJSONArray("products")?.length() ?: 0
            val sCount = root.optJSONArray("sales")?.length() ?: 0
            val cCount = root.optJSONArray("customers")?.length() ?: 0
            val supCount = root.optJSONArray("suppliers")?.length() ?: 0
            val eCount = root.optJSONArray("expenses")?.length() ?: 0
            val payCount = root.optJSONArray("payments")?.length() ?: 0
            val siCount = root.optJSONArray("saleItems")?.length() ?: 0
            val stCount = root.optJSONArray("stockMovements")?.length() ?: 0
            val cbCount = root.optJSONArray("cashBookEntries")?.length() ?: 0
            val tpCount = root.optJSONArray("tallyPersons")?.length() ?: 0
            val teCount = root.optJSONArray("tallyEntries")?.length() ?: 0
            val totalRecords = pCount + sCount + cCount + supCount + eCount + payCount + siCount + stCount + cbCount + tpCount + teCount

            val newerLocal = if (exportedAt > 0L) {
                db.productDao().countModifiedAfter(exportedAt) +
                    db.saleDao().countModifiedAfter(exportedAt) +
                    db.customerDao().countModifiedAfter(exportedAt) +
                    db.expenseDao().countModifiedAfter(exportedAt) +
                    db.paymentDao().countCreatedAfter(exportedAt)
            } else 0

            BackupInspection(
                exportedAt = exportedAt,
                totalRecordsInBackup = totalRecords,
                productsCount = pCount,
                salesCount = sCount,
                customersCount = cCount,
                suppliersCount = supCount,
                expensesCount = eCount,
                paymentsCount = payCount,
                newerLocalRecordsCount = newerLocal,
                backupKeyFingerprint = keyFingerprint,
                tallyPersonsCount = tpCount,
                tallyEntriesCount = teCount
            )
        }
    }

    private fun deriveKeyFromPassphrase(
        passphrase: String,
        salt: ByteArray,
        iterations: Int = PBKDF2_ITERATIONS
    ): ByteArray {
        val spec = PBEKeySpec(passphrase.toCharArray(), salt, iterations, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    suspend fun restoreFromJson(db: MrShopDatabase, jsonString: String): Result<Int> {
        return runCatching {
            val root = JSONObject(jsonString)
            require(root.has("products") && root.has("sales")) {
                "Corrupted backup file: missing required business tables. Existing database preserved."
            }
            var restoredCount = 0
            db.withTransaction {
                val existingProducts = db.productDao().getAll().associateBy { it.uuid }
                val productUuidToId = mutableMapOf<String, Long>()
                val pArr = root.optJSONArray("products") ?: JSONArray()
                for (i in 0 until pArr.length()) {
                    val o = pArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingProducts[uuid]
                    val id = db.productDao().upsert(
                        ProductEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            name = o.getString("name"),
                            sku = o.optString("sku"),
                            barcode = o.optString("barcode"),
                            category = o.optString("category"),
                            brand = o.optString("brand"),
                            modelNumber = o.optString("modelNumber"),
                            purchasePrice = o.optDouble("purchasePrice", 0.0),
                            sellingPrice = o.optDouble("sellingPrice", 0.0),
                            wholesalePrice = o.optDouble("wholesalePrice", 0.0),
                            currentStock = o.optInt("currentStock", 0),
                            minStockAlert = o.optInt("minStockAlert", 5),
                            imageUri = o.optString("imageUri"),
                            description = o.optString("description"),
                            supplierId = if (o.isNull("supplierId")) null else o.optLong("supplierId"),
                            supplierName = o.optString("supplierName"),
                            warrantyPeriod = o.optString("warrantyPeriod"),
                            serialOrImei = o.optString("serialOrImei"),
                            status = o.optString("status", "ACTIVE"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    productUuidToId[uuid] = existing?.id ?: id
                    restoredCount++
                }

                val existingCustomers = db.customerDao().getAll().associateBy { it.uuid }
                val customerUuidToId = mutableMapOf<String, Long>()
                val cArr = root.optJSONArray("customers") ?: JSONArray()
                for (i in 0 until cArr.length()) {
                    val o = cArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingCustomers[uuid]
                    val id = db.customerDao().upsert(
                        CustomerEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            name = o.getString("name"),
                            phone = o.optString("phone"),
                            address = o.optString("address"),
                            totalPurchase = o.optDouble("totalPurchase", 0.0),
                            totalPaid = o.optDouble("totalPaid", 0.0),
                            totalDue = o.optDouble("totalDue", 0.0),
                            isDefault = o.optBoolean("isDefault", false),
                            isActive = o.optBoolean("isActive", true),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    customerUuidToId[uuid] = existing?.id ?: id
                    restoredCount++
                }

                val existingSuppliers = db.supplierDao().getAll().associateBy { it.uuid }
                val sArr = root.optJSONArray("suppliers") ?: JSONArray()
                for (i in 0 until sArr.length()) {
                    val o = sArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingSuppliers[uuid]
                    db.supplierDao().upsert(
                        SupplierEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            name = o.getString("name"),
                            phone = o.optString("phone"),
                            address = o.optString("address"),
                            companyName = o.optString("companyName"),
                            totalPurchased = o.optDouble("totalPurchased", 0.0),
                            totalPaid = o.optDouble("totalPaid", 0.0),
                            totalDue = o.optDouble("totalDue", 0.0),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                // Deduplicate sales by BOTH uuid and invoiceNumber to prevent duplicate transactions
                val allExistingSales = db.saleDao().getAllSales()
                val existingSalesByUuid = allExistingSales.associateBy { it.uuid }
                val existingSalesByInvoice = allExistingSales.associateBy { it.invoiceNumber }
                val saleUuidToId = mutableMapOf<String, Long>()
                val salesArr = root.optJSONArray("sales") ?: JSONArray()
                for (i in 0 until salesArr.length()) {
                    val o = salesArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val invoiceNumber = o.getString("invoiceNumber")
                    val existing = existingSalesByUuid[uuid] ?: existingSalesByInvoice[invoiceNumber]
                    val custUuid = o.optString("customerUuid")
                    val targetUuid = existing?.uuid ?: uuid
                    val id = db.saleDao().upsertSale(
                        SaleEntity(
                            id = existing?.id ?: 0L,
                            uuid = targetUuid,
                            invoiceNumber = invoiceNumber,
                            customerId = customerUuidToId[custUuid] ?: existing?.customerId,
                            customerUuid = custUuid,
                            customerName = o.getString("customerName"),
                            customerPhone = o.optString("customerPhone"),
                            subtotal = o.optDouble("subtotal", 0.0),
                            discountAmount = o.optDouble("discountAmount", 0.0),
                            grandTotal = o.optDouble("grandTotal", 0.0),
                            paidAmount = o.optDouble("paidAmount", 0.0),
                            dueAmount = o.optDouble("dueAmount", 0.0),
                            totalPurchaseCost = o.optDouble("totalPurchaseCost", 0.0),
                            grossProfit = o.optDouble("grossProfit", 0.0),
                            paymentMethod = o.optString("paymentMethod", "CASH"),
                            customPaymentMethod = o.optString("customPaymentMethod"),
                            notes = o.optString("notes"),
                            userId = o.optString("userId", "restore"),
                            userName = o.optString("userName", "Admin"),
                            saleDate = o.optLong("saleDate", System.currentTimeMillis()),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    saleUuidToId[uuid] = existing?.id ?: id
                    restoredCount++
                }

                val existingSaleItems = db.saleDao().getAllSaleItems().associateBy { it.uuid }
                val siArr = root.optJSONArray("saleItems") ?: JSONArray()
                val itemsToUpsert = mutableListOf<SaleItemEntity>()
                for (i in 0 until siArr.length()) {
                    val o = siArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingSaleItems[uuid]
                    val saleUuid = o.optString("saleUuid")
                    val prodUuid = o.optString("productUuid")
                    val resolvedSaleId = saleUuidToId[saleUuid] ?: existing?.saleId ?: 0L
                    val resolvedProdId = productUuidToId[prodUuid] ?: existing?.productId ?: 0L
                    if (resolvedSaleId > 0L) {
                        itemsToUpsert.add(
                            SaleItemEntity(
                                id = existing?.id ?: 0L,
                                uuid = uuid,
                                saleId = resolvedSaleId,
                                saleUuid = saleUuid,
                                productId = resolvedProdId,
                                productUuid = prodUuid,
                                productName = o.getString("productName"),
                                sku = o.optString("sku"),
                                quantity = o.optInt("quantity", 1),
                                unitPrice = o.optDouble("unitPrice", 0.0),
                                purchasePrice = o.optDouble("purchasePrice", 0.0),
                                discount = o.optDouble("discount", 0.0),
                                lineTotal = o.optDouble("lineTotal", 0.0),
                                lineProfit = o.optDouble("lineProfit", 0.0),
                                warrantyPeriod = o.optString("warrantyPeriod"),
                                serialOrImei = o.optString("serialOrImei"),
                                returnedQuantity = o.optInt("returnedQuantity", 0)
                            )
                        )
                        restoredCount++
                    }
                }
                if (itemsToUpsert.isNotEmpty()) {
                    db.saleDao().upsertSaleItems(itemsToUpsert)
                }

                val existingPayments = db.paymentDao().getAll().associateBy { it.uuid }
                val payArr = root.optJSONArray("payments") ?: JSONArray()
                for (i in 0 until payArr.length()) {
                    val o = payArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingPayments[uuid]
                    db.paymentDao().upsert(
                        PaymentEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            referenceType = o.optString("referenceType", "SALE"),
                            referenceUuid = o.optString("referenceUuid"),
                            partyType = o.optString("partyType", "CUSTOMER"),
                            partyId = if (o.isNull("partyId")) null else o.optLong("partyId"),
                            partyName = o.optString("partyName"),
                            amount = o.optDouble("amount", 0.0),
                            paymentMethod = o.optString("paymentMethod", "CASH"),
                            customPaymentMethod = o.optString("customPaymentMethod"),
                            direction = o.optString("direction", "IN"),
                            notes = o.optString("notes"),
                            userId = o.optString("userId", "restore"),
                            paymentDate = o.optLong("paymentDate", System.currentTimeMillis()),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                val existingExpenses = db.expenseDao().getAll().associateBy { it.uuid }
                val eArr = root.optJSONArray("expenses") ?: JSONArray()
                for (i in 0 until eArr.length()) {
                    val o = eArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingExpenses[uuid]
                    db.expenseDao().upsert(
                        ExpenseEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            title = o.getString("title"),
                            category = o.optString("category"),
                            amount = o.optDouble("amount", 0.0),
                            expenseDate = o.optLong("expenseDate", System.currentTimeMillis()),
                            paymentMethod = o.optString("paymentMethod", "CASH"),
                            customPaymentMethod = o.optString("customPaymentMethod"),
                            description = o.optString("description"),
                            receiptImageUri = o.optString("receiptImageUri"),
                            userId = o.optString("userId", "restore"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                val existingMovements = db.stockMovementDao().getAll().associateBy { it.uuid }
                val stArr = root.optJSONArray("stockMovements") ?: JSONArray()
                for (i in 0 until stArr.length()) {
                    val o = stArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingMovements[uuid]
                    val prodUuid = o.optString("productUuid")
                    db.stockMovementDao().insert(
                        StockMovementEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            productId = productUuidToId[prodUuid] ?: existing?.productId ?: 0L,
                            productUuid = prodUuid,
                            productName = o.optString("productName"),
                            movementType = o.optString("movementType", "ADJUSTMENT"),
                            quantityDelta = o.optInt("quantityDelta", 0),
                            stockBefore = o.optInt("stockBefore", 0),
                            stockAfter = o.optInt("stockAfter", 0),
                            unitCost = o.optDouble("unitCost", 0.0),
                            referenceUuid = o.optString("referenceUuid"),
                            notes = o.optString("notes"),
                            userId = o.optString("userId", "restore"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                val existingCash = db.cashBookDao().getAll().associateBy { it.uuid }
                val cbArr = root.optJSONArray("cashBookEntries") ?: JSONArray()
                for (i in 0 until cbArr.length()) {
                    val o = cbArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingCash[uuid]
                    db.cashBookDao().insert(
                        CashBookEntryEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            entryType = o.optString("entryType", "CASH_IN"),
                            sourceType = o.optString("sourceType", "MANUAL"),
                            referenceUuid = o.optString("referenceUuid"),
                            description = o.optString("description"),
                            amount = o.optDouble("amount", 0.0),
                            balanceAfter = o.optDouble("balanceAfter", 0.0),
                            entryDate = o.optLong("entryDate", System.currentTimeMillis()),
                            userId = o.optString("userId", "restore"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                val existingAudits = db.auditLogDao().getAll().associateBy { it.uuid }
                val auArr = root.optJSONArray("auditLogs") ?: JSONArray()
                for (i in 0 until auArr.length()) {
                    val o = auArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingAudits[uuid]
                    db.auditLogDao().insert(
                        AuditLogEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            userId = o.optString("userId"),
                            username = o.optString("username"),
                            action = o.optString("action"),
                            entityType = o.optString("entityType"),
                            entityUuid = o.optString("entityUuid"),
                            details = o.optString("details"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    restoredCount++
                }

                // Restore non-secret user profiles (roles & permissions).
                // SECURITY: Never import/export plaintext or hashed passwords; preserve local hashes
                // and require Admin password assignment for newly discovered staff accounts.
                val existingUsersByName = db.userDao().getAll().associateBy { it.username.lowercase() }
                val uArr = root.optJSONArray("users") ?: JSONArray()
                for (i in 0 until uArr.length()) {
                    val o = uArr.getJSONObject(i)
                    val uname = o.optString("username").trim()
                    if (uname.isBlank()) continue
                    val existing = existingUsersByName[uname.lowercase()]
                    val role = UserRole.fromName(o.optString("role"))
                    val restoredUser = if (existing != null) {
                        existing.copy(
                            fullName = o.optString("fullName", existing.fullName),
                            role = role.name,
                            permissionsRaw = o.optString("permissionsRaw")
                                .ifBlank { AppPermission.serialize(AppPermission.defaultForRole(role)) },
                            isActive = o.optBoolean("isActive", existing.isActive),
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = "SYNCED"
                        )
                    } else {
                        UserEntity(
                            uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() },
                            username = uname,
                            fullName = o.optString("fullName", uname),
                            passwordHash = "RESTORED_RESET_REQUIRED",
                            role = role.name,
                            permissionsRaw = o.optString("permissionsRaw")
                                .ifBlank { AppPermission.serialize(AppPermission.defaultForRole(role)) },
                            mustChangePassword = true,
                            isActive = o.optBoolean("isActive", true),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = System.currentTimeMillis(),
                            syncStatus = "SYNCED"
                        )
                    }
                    db.userDao().upsert(restoredUser)
                    restoredCount++
                }

                val existingTallyPersons = db.tallyPersonDao().getAll().associateBy { it.uuid }
                val tallyPersonUuidToId = mutableMapOf<String, Long>()
                existingTallyPersons.forEach { (u, p) -> tallyPersonUuidToId[u] = p.id }
                val tpArr = root.optJSONArray("tallyPersons") ?: JSONArray()
                for (i in 0 until tpArr.length()) {
                    val o = tpArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingTallyPersons[uuid]
                    val id = db.tallyPersonDao().upsert(
                        TallyPersonEntity(
                            id = existing?.id ?: 0L,
                            uuid = uuid,
                            name = o.optString("name", existing?.name ?: "Person"),
                            phone = o.optString("phone"),
                            address = o.optString("address", existing?.address ?: ""),
                            photoData = o.optString("photoData", existing?.photoData ?: ""),
                            notes = o.optString("notes"),
                            totalGiven = o.optDouble("totalGiven", 0.0),
                            totalReceived = o.optDouble("totalReceived", 0.0),
                            netBalance = o.optDouble("netBalance", 0.0),
                            lastEntryAt = o.optLong("lastEntryAt", System.currentTimeMillis()),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                            syncStatus = o.optString("syncStatus", "SYNCED")
                        )
                    )
                    tallyPersonUuidToId[uuid] = existing?.id ?: id
                    restoredCount++
                }

                val existingTallyEntries = db.tallyEntryDao().getAll().associateBy { it.uuid }
                val teArr = root.optJSONArray("tallyEntries") ?: JSONArray()
                for (i in 0 until teArr.length()) {
                    val o = teArr.getJSONObject(i)
                    val uuid = o.optString("uuid").ifBlank { UUID.randomUUID().toString() }
                    val existing = existingTallyEntries[uuid]
                    val personUuid = o.optString("personUuid")
                    val resolvedPersonId = tallyPersonUuidToId[personUuid] ?: existing?.personId ?: 0L
                    if (resolvedPersonId > 0L) {
                        val cleanType = if (o.optString("entryType", "GIVEN").uppercase() == "RECEIVED") "RECEIVED" else "GIVEN"
                        db.tallyEntryDao().upsert(
                            TallyEntryEntity(
                                id = existing?.id ?: 0L,
                                uuid = uuid,
                                personId = resolvedPersonId,
                                personUuid = personUuid,
                                personName = o.optString("personName", "Person"),
                                entryType = cleanType,
                                amount = o.optDouble("amount", 0.0),
                                purpose = o.optString("purpose"),
                                notes = o.optString("notes"),
                                entryDate = o.optLong("entryDate", System.currentTimeMillis()),
                                userId = o.optString("userId", "restore"),
                                createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                                updatedAt = o.optLong("updatedAt", System.currentTimeMillis()),
                                syncStatus = o.optString("syncStatus", "SYNCED")
                            )
                        )
                        restoredCount++
                    }
                }
            }
            restoredCount
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }
}
