package com.codewithrish.pdfreader.core.gallery

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal object VaultCipher {
    private const val version: Byte = 1
    private const val nonceSize = 12

    fun encrypt(key: SecretKey, contents: ByteArray, label: String): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        check(cipher.iv.size == nonceSize)
        cipher.updateAAD(label.toByteArray(Charsets.UTF_8))
        return byteArrayOf(version) + cipher.iv + cipher.doFinal(contents)
    }

    fun decrypt(key: SecretKey, envelope: ByteArray, label: String): ByteArray {
        require(envelope.size >= 1 + nonceSize + 16 && envelope[0] == version) { "Invalid private gallery file." }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, envelope, 1, nonceSize))
        cipher.updateAAD(label.toByteArray(Charsets.UTF_8))
        return cipher.doFinal(envelope, 1 + nonceSize, envelope.size - 1 - nonceSize)
    }
}

internal class VaultSession(private val secret: ByteArray) : AutoCloseable {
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

@Serializable
internal data class PrivatePhoto(
    val id: String,
    val name: String,
    val bytes: Int,
    val favorite: Boolean = false,
)

internal class VaultStore(private val root: File) {
    private val index = File(root, "catalog.vault")

    @Synchronized
    fun list(session: VaultSession): List<PrivatePhoto> = readIndex(session.key())

    @Synchronized
    fun copyIn(session: VaultSession, name: String, input: InputStream): PrivatePhoto {
        val key = session.key()
        val photos = readIndex(key)
        val data = ByteArrayOutputStream().use { sink ->
            val buffer = ByteArray(8192)
            try {
                var count = input.read(buffer)
                while (count != -1) {
                    require(sink.size() + count <= MAX_PHOTO_BYTES) { "Select an image up to 32 MB." }
                    sink.write(buffer, 0, count)
                    count = input.read(buffer)
                }
                sink.toByteArray()
            } finally {
                buffer.fill(0)
            }
        }
        try {
            require(data.isNotEmpty() && data.size <= MAX_PHOTO_BYTES) { "Select an image up to 32 MB." }
            val id = UUID.randomUUID().toString()
            val item = PrivatePhoto(id, name.take(200).ifBlank { "Photo" }, data.size)
            val file = photoFile(id)
            writeVaultFile(file, VaultCipher.encrypt(key, data, id))
            try {
                writeIndex(session.key(), listOf(item) + photos)
            } catch (failure: Exception) {
                file.delete()
                throw failure
            }
            return item
        } finally {
            data.fill(0)
        }
    }

    @Synchronized
    fun read(session: VaultSession, id: String): ByteArray {
        val key = session.key()
        require(readIndex(key).any { it.id == id }) { "This private photo is unavailable." }
        return VaultCipher.decrypt(key, photoFile(id).readBytes(), id)
    }

    @Synchronized
    fun setFavorite(session: VaultSession, id: String, favorite: Boolean): List<PrivatePhoto> {
        val key = session.key()
        val photos = readIndex(key)
        require(photos.any { it.id == id }) { "This private photo is unavailable." }
        val revised = photos.map { if (it.id == id) it.copy(favorite = favorite) else it }
        if (revised != photos) writeIndex(key, revised)
        return revised
    }

    @Synchronized
    fun delete(session: VaultSession, id: String) {
        val key = session.key()
        val photos = readIndex(key)
        require(photos.any { it.id == id }) { "This private photo is unavailable." }
        writeIndex(key, photos.filterNot { it.id == id })
        photoFile(id).delete()
    }

    private fun photoFile(id: String): File {
        require(UUID.fromString(id).toString() == id)
        return File(root, "$id.vault")
    }

    private fun readIndex(key: SecretKey): List<PrivatePhoto> {
        if (!index.exists()) return emptyList()
        val contents = VaultCipher.decrypt(key, index.readBytes(), INDEX_LABEL)
        return try {
            Json.decodeFromString(contents.decodeToString())
        } finally {
            contents.fill(0)
        }
    }

    private fun writeIndex(key: SecretKey, photos: List<PrivatePhoto>) {
        val contents = Json.encodeToString(photos).toByteArray()
        try {
            writeVaultFile(index, VaultCipher.encrypt(key, contents, INDEX_LABEL))
        } finally {
            contents.fill(0)
        }
    }

    companion object {
        internal const val MAX_PHOTO_BYTES = 32 * 1024 * 1024
        private const val INDEX_LABEL = "private-gallery-index"
    }
}

internal fun writeVaultFile(file: File, bytes: ByteArray) {
    val root = checkNotNull(file.parentFile)
    check(root.isDirectory || root.mkdirs())
    val temp = File.createTempFile(".vault-", ".tmp", root)
    try {
        FileOutputStream(temp).use {
            it.write(bytes)
            it.fd.sync()
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
    } finally {
        temp.delete()
    }
}
