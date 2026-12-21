package oneapp

import com.codewithrish.pdfreader.multiplatform.PrivatePhotoItem
import com.codewithrish.pdfreader.multiplatform.PrivateVaultCatalog
import com.codewithrish.pdfreader.multiplatform.PrivateVaultEnvelope
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.SecureRandom
import java.util.UUID
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

internal class DesktopVaultSession(private val secret: ByteArray) : AutoCloseable {
    private var closed = false

    @Synchronized
    fun key(): SecretKey {
        check(!closed) { "Private gallery is locked." }
        return SecretKeySpec(secret, "AES")
    }

    @Synchronized
    override fun close() {
        secret.fill(0)
        closed = true
    }
}

/**
 * Separate AES-256-GCM encrypted photo vault for JVM Desktop, matching Android's envelope format:
 * [version: 1 byte][nonce: 12 bytes][ciphertext + 16-byte tag] with AAD = item id/label.
 * Key is derived from a user passphrase using PBKDF2-HMAC-SHA256 (210,000 iterations) + random salt.
 */
internal class DesktopVault(private val root: File) {
    private val catalog = PrivateVaultCatalog()
    private val saltFile = File(root, "vault.salt")
    private val indexFile = File(root, "catalog.vault")
    private val checkFile = File(root, "verifier.vault")
    private val photosDir = File(root, "photos")
    private val random = SecureRandom()

    fun isInitialized(): Boolean = saltFile.isFile && checkFile.isFile

    fun setup(passphrase: CharArray): DesktopVaultSession {
        require(passphrase.size >= 4) { "Use a passphrase of at least 4 characters." }
        require(!isInitialized()) { "Private gallery is already set up." }
        root.mkdirs()
        photosDir.mkdirs()
        val salt = ByteArray(PrivateVaultEnvelope.SALT_BYTES).also(random::nextBytes)
        val keyBytes = deriveKey(passphrase, salt)
        val session = DesktopVaultSession(keyBytes)
        try {
            writeAtomic(saltFile, salt)
            writeAtomic(checkFile, encrypt(session.key(), "oneapp-vault-v1".toByteArray(Charsets.UTF_8), "verifier"))
            writeAtomic(indexFile, encrypt(session.key(), catalog.encode(emptyList()).toByteArray(Charsets.UTF_8), "catalog"))
            return session
        } catch (error: Exception) {
            session.close()
            throw error
        }
    }

    fun unlock(passphrase: CharArray): DesktopVaultSession {
        require(isInitialized()) { "Set up a vault passphrase first." }
        val salt = saltFile.readBytes()
        val session = DesktopVaultSession(deriveKey(passphrase, salt))
        return try {
            val check = decrypt(session.key(), checkFile.readBytes(), "verifier")
            if (check.toString(Charsets.UTF_8) != "oneapp-vault-v1") {
                session.close()
                throw IllegalArgumentException("Incorrect passphrase.")
            }
            session
        } catch (_: AEADBadTagException) {
            session.close()
            throw IllegalArgumentException("Incorrect passphrase.")
        } catch (error: Exception) {
            session.close()
            throw error
        }
    }

    @Synchronized
    fun list(session: DesktopVaultSession): List<PrivatePhotoItem> {
        if (!indexFile.isFile) return emptyList()
        val plain = decrypt(session.key(), indexFile.readBytes(), "catalog")
        return try {
            catalog.decode(plain.toString(Charsets.UTF_8))
        } finally {
            plain.fill(0)
        }
    }

    @Synchronized
    fun copyIn(session: DesktopVaultSession, source: File): PrivatePhotoItem {
        val key = session.key()
        require(source.isFile && source.length() in 1..PrivateVaultEnvelope.MAX_PHOTO_BYTES.toLong()) {
            "Select an image up to 32 MB."
        }
        val bytes = source.readBytes()
        try {
            val id = UUID.randomUUID().toString()
            val item = PrivatePhotoItem(
                id = id,
                name = source.name.take(200).ifBlank { "Photo" },
                bytes = bytes.size,
                favorite = false,
                addedAt = System.currentTimeMillis(),
            )
            photosDir.mkdirs()
            val target = photoFile(id)
            writeAtomic(target, encrypt(key, bytes, id))
            try {
                writeCatalog(session, listOf(item) + list(session))
            } catch (error: Exception) {
                target.delete()
                throw error
            }
            return item
        } finally {
            bytes.fill(0)
        }
    }

    @Synchronized
    fun read(session: DesktopVaultSession, id: String): ByteArray {
        val key = session.key()
        require(list(session).any { it.id == id }) { "This private photo is unavailable." }
        return decrypt(key, photoFile(id).readBytes(), id)
    }

    @Synchronized
    fun setFavorite(session: DesktopVaultSession, id: String, favorite: Boolean): List<PrivatePhotoItem> {
        val updated = list(session).map { if (it.id == id) it.copy(favorite = favorite) else it }
        writeCatalog(session, updated)
        return updated
    }

    @Synchronized
    fun delete(session: DesktopVaultSession, id: String): List<PrivatePhotoItem> {
        val updated = list(session).filterNot { it.id == id }
        writeCatalog(session, updated)
        photoFile(id).delete()
        return updated
    }

    private fun writeCatalog(session: DesktopVaultSession, items: List<PrivatePhotoItem>) {
        val plain = catalog.encode(items).toByteArray(Charsets.UTF_8)
        try {
            writeAtomic(indexFile, encrypt(session.key(), plain, "catalog"))
        } finally {
            plain.fill(0)
        }
    }

    private fun photoFile(id: String): File {
        require(UUID.fromString(id).toString() == id) { "Invalid private photo identifier." }
        return File(photosDir, "$id.vault")
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(passphrase, salt, PrivateVaultEnvelope.PBKDF2_ITERATIONS, 256)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun encrypt(key: SecretKey, contents: ByteArray, label: String): ByteArray {
        val nonce = ByteArray(PrivateVaultEnvelope.NONCE_BYTES).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, nonce))
        cipher.updateAAD(label.toByteArray(Charsets.UTF_8))
        return byteArrayOf(PrivateVaultEnvelope.VERSION) + nonce + cipher.doFinal(contents)
    }

    private fun decrypt(key: SecretKey, envelope: ByteArray, label: String): ByteArray {
        require(
            envelope.size >= 1 + PrivateVaultEnvelope.NONCE_BYTES + PrivateVaultEnvelope.TAG_BYTES &&
                envelope[0] == PrivateVaultEnvelope.VERSION,
        ) { "Invalid private gallery file." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, envelope, 1, PrivateVaultEnvelope.NONCE_BYTES))
        cipher.updateAAD(label.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(envelope, 1 + PrivateVaultEnvelope.NONCE_BYTES, envelope.size - 1 - PrivateVaultEnvelope.NONCE_BYTES)
    }

    private fun writeAtomic(target: File, bytes: ByteArray) {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, ".${target.name}.tmp")
        temp.writeBytes(bytes)
        try {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: Exception) {
            Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }
}
