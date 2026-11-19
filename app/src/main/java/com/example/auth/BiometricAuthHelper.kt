package com.example.auth

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

enum class BiometricCapability {
    STRONG_AVAILABLE,
    WEAK_AVAILABLE,
    NONE_ENROLLED,
    UNAVAILABLE
}

sealed class BiometricOutcome {
    data object Success : BiometricOutcome()
    data object BiometricChangedInvalidated : BiometricOutcome()
    data class CancelledOrFailed(val message: String) : BiometricOutcome()
}

object BiometricAuthHelper {
    private const val STRONG_KEY_ALIAS = "mr_shop_biometric_strong_key"

    fun checkCapability(context: Context): BiometricCapability {
        val manager = BiometricManager.from(context)
        return when {
            manager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_SUCCESS ->
                BiometricCapability.STRONG_AVAILABLE
            manager.canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS ->
                BiometricCapability.WEAK_AVAILABLE
            manager.canAuthenticate(BIOMETRIC_STRONG) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ||
                manager.canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED ->
                BiometricCapability.NONE_ENROLLED
            else -> BiometricCapability.UNAVAILABLE
        }
    }

    fun canPrompt(context: Context): Boolean {
        val cap = checkCapability(context)
        return cap == BiometricCapability.STRONG_AVAILABLE || cap == BiometricCapability.WEAK_AVAILABLE
    }

    fun recreateStrongKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(STRONG_KEY_ALIAS)) {
                keyStore.deleteEntry(STRONG_KEY_ALIAS)
            }
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    STRONG_KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                    .setUserAuthenticationRequired(true)
                    .setInvalidatedByBiometricEnrollment(true)
                    .build()
            )
            keyGenerator.generateKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun getOrCreateStrongKey(): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (keyStore.getKey(STRONG_KEY_ALIAS, null) as? SecretKey) ?: recreateStrongKey()
        } catch (_: Exception) {
            null
        }
    }

    private fun initBiometricCipher(): Pair<Cipher?, Boolean> {
        val key = getOrCreateStrongKey() ?: return null to false
        return try {
            val cipher = Cipher.getInstance("AES/CBC/PKCS7Padding")
            cipher.init(Cipher.ENCRYPT_MODE, key)
            cipher to false
        } catch (_: KeyPermanentlyInvalidatedException) {
            null to true
        } catch (_: Exception) {
            null to false
        }
    }

    /**
     * Triggers real Android BiometricPrompt hardware authentication on [activity].
     * Uses BIOMETRIC_STRONG + Keystore CryptoObject when supported so newly enrolled fingerprints
     * automatically invalidate stale biometric sign-in sessions. Never simulates biometrics.
     */
    fun authenticate(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        useStrongCrypto: Boolean = true,
        onResult: (BiometricOutcome) -> Unit
    ) {
        val cap = checkCapability(activity)
        if (cap != BiometricCapability.STRONG_AVAILABLE && cap != BiometricCapability.WEAK_AVAILABLE) {
            onResult(BiometricOutcome.CancelledOrFailed("Biometric hardware not ready ($cap)"))
            return
        }

        val executor = ContextCompat.getMainExecutor(activity)
        val prompt = BiometricPrompt(
            activity,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onResult(BiometricOutcome.Success)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    onResult(BiometricOutcome.CancelledOrFailed(errString.toString()))
                }

                override fun onAuthenticationFailed() {
                    // System keeps prompt open for retry; no callback needed here
                }
            }
        )

        if (cap == BiometricCapability.STRONG_AVAILABLE && useStrongCrypto) {
            val (cipher, invalidated) = initBiometricCipher()
            if (invalidated) {
                onResult(BiometricOutcome.BiometricChangedInvalidated)
                return
            }
            if (cipher != null) {
                val info = BiometricPrompt.PromptInfo.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setNegativeButtonText(negativeButtonText)
                    .setAllowedAuthenticators(BIOMETRIC_STRONG)
                    .build()
                prompt.authenticate(info, BiometricPrompt.CryptoObject(cipher))
                return
            }
        }

        val authenticators = if (cap == BiometricCapability.STRONG_AVAILABLE) BIOMETRIC_STRONG else BIOMETRIC_WEAK
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setNegativeButtonText(negativeButtonText)
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}
