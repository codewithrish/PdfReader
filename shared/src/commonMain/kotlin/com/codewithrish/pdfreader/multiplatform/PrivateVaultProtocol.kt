package com.codewithrish.pdfreader.multiplatform

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class PrivatePhotoItem(
    val id: String,
    val name: String,
    val bytes: Int,
    val favorite: Boolean = false,
    val addedAt: Long = 0L,
)

/** Shared encrypted vault envelope constants matching Android VaultCipher (AES-GCM-NoPadding). */
object PrivateVaultEnvelope {
    const val VERSION: Byte = 1
    const val NONCE_BYTES: Int = 12
    const val TAG_BYTES: Int = 16
    const val MAX_PHOTO_BYTES: Int = 32 * 1024 * 1024
    const val PBKDF2_ITERATIONS: Int = 210_000
    const val SALT_BYTES: Int = 16
}

/** Pure metadata catalog persisted inside each platform's encrypted vault container. */
class PrivateVaultCatalog {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    fun encode(items: List<PrivatePhotoItem>): String =
        json.encodeToString(kotlinx.serialization.builtins.ListSerializer(PrivatePhotoItem.serializer()), items)

    @Throws(IllegalArgumentException::class)
    fun decode(encoded: String): List<PrivatePhotoItem> {
        val items = json.decodeFromString(kotlinx.serialization.builtins.ListSerializer(PrivatePhotoItem.serializer()), encoded)
        require(items.distinctBy { it.id }.size == items.size) { "Duplicate private gallery records found." }
        return items
    }

    fun filter(
        items: List<PrivatePhotoItem>,
        query: String,
        favoritesOnly: Boolean,
        sort: WorkspaceGallerySort,
    ): List<PrivatePhotoItem> {
        val term = query.trim()
        val matching = items.filter {
            (!favoritesOnly || it.favorite) && (term.isEmpty() || it.name.contains(term, ignoreCase = true))
        }
        return when (sort) {
            WorkspaceGallerySort.RECENT -> matching.sortedByDescending { it.addedAt }
            WorkspaceGallerySort.OLDEST -> matching.sortedBy { it.addedAt }
            WorkspaceGallerySort.NAME -> matching.sortedBy { it.name.lowercase() }
        }
    }
}
