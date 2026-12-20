package com.codewithrish.pdfreader.core.gallery

import com.google.common.truth.Truth.assertThat
import java.io.InputStream
import javax.crypto.AEADBadTagException
import javax.crypto.spec.SecretKeySpec
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.rules.TemporaryFolder

class VaultStoreTest {
    @get:Rule val temp = TemporaryFolder()

    private fun key(seed: Int = 7) = ByteArray(32) { seed.toByte() }
    private val source = "synthetic image payload".toByteArray()

    @Test
    fun encryptedPhotosAndNamesSurviveReopening() {
        val root = temp.newFolder()
        val original = VaultStore(root)
        val photo = VaultSession(key()).use { original.copyIn(it, "Private image.png", source.inputStream()) }
        VaultSession(key()).use { newSession ->
            val reopened = VaultStore(root)
            assertThat(reopened.list(newSession)).containsExactly(photo)
            assertArrayEquals(source, reopened.read(newSession, photo.id))
        }
        assertThat(root.listFiles().orEmpty().map { it.readBytes().decodeToString() }.joinToString())
            .doesNotContain("Private image.png")
        assertThat(root.listFiles().orEmpty().map { it.readBytes().decodeToString() }.joinToString())
            .doesNotContain("synthetic image payload")
    }

    @Test
    fun privateFavoritesPersistInTheEncryptedCatalog() {
        val root = temp.newFolder()
        val store = VaultStore(root)
        VaultSession(key()).use { session ->
            val first = store.copyIn(session, "first.png", source.inputStream())
            val second = store.copyIn(session, "second.png", source.inputStream())
            assertThat(first.favorite).isFalse()
            store.setFavorite(session, first.id, true)
            val reopened = VaultStore(root).list(session)
            assertThat(reopened.filter { it.favorite }.map { it.id }).containsExactly(first.id)
            assertThat(reopened.first().id).isEqualTo(second.id)
            assertThat(store.setFavorite(session, first.id, false).none { it.favorite }).isTrue()
            assertArrayEquals(source, store.read(session, first.id))
        }
    }

    @Test
    fun deletingOneCopyDoesNotRemoveAnother() {
        val root = temp.newFolder()
        val store = VaultStore(root)
        VaultSession(key()).use { session ->
            val first = store.copyIn(session, "repeat.png", source.inputStream())
            val second = store.copyIn(session, "repeat.png", source.inputStream())
            store.delete(session, first.id)
            assertThat(store.list(session)).containsExactly(second)
            assertThrows(IllegalArgumentException::class.java) { store.read(session, first.id) }
            assertArrayEquals(source, store.read(session, second.id))
            assertThat(root.resolve("${first.id}.vault").exists()).isFalse()
        }
    }

    @Test
    fun lockedSessionRejectsReadsAndErasesItsSecret() {
        val secret = key()
        val session = VaultSession(secret)
        val store = VaultStore(temp.newFolder())
        store.copyIn(session, "one.png", source.inputStream())
        session.close()
        assertThat(secret.all { it == 0.toByte() }).isTrue()
        assertThrows(IllegalStateException::class.java) { store.list(session) }
        assertThrows(IllegalStateException::class.java) { store.copyIn(session, "two.png", source.inputStream()) }
    }

    @Test
    fun emptyAndOversizeImportsDoNotCreatePrivateFiles() {
        val root = temp.newFolder()
        val store = VaultStore(root)
        VaultSession(key()).use { session ->
            assertThrows(IllegalArgumentException::class.java) { store.copyIn(session, "empty.png", byteArrayOf().inputStream()) }
            val oversize = object : InputStream() {
                private var left = VaultStore.MAX_PHOTO_BYTES + 1
                override fun read(): Int = if (left-- > 0) 0 else -1
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (left <= 0) return -1
                    val count = minOf(left, len)
                    left -= count
                    return count
                }
            }
            assertThrows(IllegalArgumentException::class.java) { store.copyIn(session, "large.png", oversize) }
            assertThat(store.list(session)).isEmpty()
            assertThat(root.listFiles().orEmpty().asList()).isEmpty()
        }
    }

    @Test
    fun wrongKeyAndCorruptedCatalogAreRejected() {
        val root = temp.newFolder()
        val store = VaultStore(root)
        VaultSession(key()).use { store.copyIn(it, "one.png", source.inputStream()) }
        VaultSession(key(8)).use { session ->
            assertThrows(AEADBadTagException::class.java) { store.list(session) }
        }
        root.resolve("catalog.vault").apply { writeBytes(readBytes().also { it[it.lastIndex] = (it.last().toInt() xor 1).toByte() }) }
        VaultSession(key()).use { session ->
            assertThrows(AEADBadTagException::class.java) { store.list(session) }
            assertThrows(AEADBadTagException::class.java) { store.copyIn(session, "two.png", source.inputStream()) }
        }
    }

    @Test
    fun authenticatedCipherUsesFreshNoncesAndBindsFileIdentity() {
        val key = SecretKeySpec(key(), "AES")
        val first = VaultCipher.encrypt(key, source, "photo-a")
        val second = VaultCipher.encrypt(key, source, "photo-a")
        assertThat(first.copyOfRange(1, 13).contentEquals(second.copyOfRange(1, 13))).isFalse()
        assertArrayEquals(source, VaultCipher.decrypt(key, first, "photo-a"))
        assertThrows(AEADBadTagException::class.java) { VaultCipher.decrypt(key, first, "photo-b") }
        assertThrows(IllegalArgumentException::class.java) { VaultCipher.decrypt(key, first.copyOf(11), "photo-a") }
        assertThrows(IllegalArgumentException::class.java) { VaultCipher.decrypt(key, first.copyOf().apply { this[0] = 2 }, "photo-a") }
    }
}
