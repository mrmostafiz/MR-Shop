package com.example.utils

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordHasher {
    private const val ITERATIONS = 65536
    private const val KEY_LENGTH = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun hashPassword(password: String): String {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(password.toCharArray(), salt)
        val encoder = Base64.getEncoder()
        return "${encoder.encodeToString(salt)}:${encoder.encodeToString(hash)}"
    }

    fun verifyPassword(password: String, storedHash: String): Boolean {
        val parts = storedHash.split(":")
        if (parts.size != 2) return false
        return try {
            val decoder = Base64.getDecoder()
            val salt = decoder.decode(parts[0])
            val expectedHash = decoder.decode(parts[1])
            val actualHash = pbkdf2(password.toCharArray(), salt)
            MessageDigest.isEqual(expectedHash, actualHash)
        } catch (_: Exception) {
            false
        }
    }

    fun isValidPinFormat(pin: String): Boolean =
        pin.length in 6..8 && pin.all { it.isDigit() }

    fun hashPin(pin: String): String = hashPassword(pin)

    fun verifyFlexiblePin(pin: String, storedHash: String): Boolean {
        val cleanStored = storedHash.trim()
        if (cleanStored.isBlank()) return false
        if (cleanStored.contains(":")) {
            return verifyPassword(pin, cleanStored)
        }
        // Fallback for legacy 64-char hex SHA-256 hashes synced across platforms
        if (cleanStored.length == 64 && cleanStored.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(pin.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
            return MessageDigest.isEqual(
                digest.lowercase().toByteArray(Charsets.UTF_8),
                cleanStored.lowercase().toByteArray(Charsets.UTF_8)
            )
        }
        return false
    }

    private fun pbkdf2(password: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        return factory.generateSecret(spec).encoded
    }
}
