package com.codewithrish.pdfreader.core.gallery

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

internal class AndroidVault(context: Context) {
    private val root = File(context.noBackupFilesDir, "private-gallery")
    private val wrappedKey = File(root, "key.vault")
    val store = VaultStore(root)

    fun unlock(): VaultSession = synchronized(keyLock) {
        val keystore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val rawKey = if (wrappedKey.exists()) {
            val wrappingKey = keystore.getKey(KEY_ALIAS, null) as? SecretKey
                ?: error("The original screen-lock key is no longer available.")
            VaultCipher.decrypt(wrappingKey, wrappedKey.readBytes(), KEY_LABEL)
        } else {
            check(!File(root, "catalog.vault").exists()) { "The original private gallery key is missing." }
            val wrappingKey = generateWrappingKey()
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            try {
                writeVaultFile(wrappedKey, VaultCipher.encrypt(wrappingKey, bytes, KEY_LABEL))
                bytes
            } catch (failure: Exception) {
                bytes.fill(0)
                throw failure
            }
        }
        VaultSession(rawKey)
    }

    @Suppress("DEPRECATION")
    private fun generateWrappingKey(): SecretKey {
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        ).setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setUserAuthenticationRequired(true)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            spec.setUserAuthenticationParameters(
                30, KeyProperties.AUTH_DEVICE_CREDENTIAL or KeyProperties.AUTH_BIOMETRIC_STRONG,
            )
        } else {
            spec.setUserAuthenticationValidityDurationSeconds(30)
        }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(spec.build())
            generateKey()
        }
    }

    private companion object {
        val keyLock = Any()
        const val KEY_ALIAS = "pdfreader.private-gallery"
        const val KEY_LABEL = "private-gallery-key"
    }
}
