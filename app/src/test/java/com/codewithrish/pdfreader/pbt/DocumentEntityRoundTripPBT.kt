package com.codewithrish.pdfreader.pbt

import com.codewithrish.pdfreader.core.model.home.toDocumentEntity
import com.codewithrish.pdfreader.core.model.room.toDocument
import com.codewithrish.pdfreader.pbt.generators.DocumentGenerators
import com.google.common.truth.Truth.assertThat
import io.kotest.property.forAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * PBT: Round-trip property — [DocumentEntity] ↔ [Document] mapper (PBT-02).
 *
 * Property: for any [DocumentEntity] with non-null fields,
 * `entity.toDocument().toDocumentEntity()` should preserve all non-null fields.
 */
class DocumentEntityRoundTripPBT {

    @Test
    fun entityToDocument_roundTrip_preservesId() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.id == entity.id
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesName() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.name == entity.name
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesPath() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.path == entity.path
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesUri() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.uri == entity.uri
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesMimeType() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.mimeType == entity.mimeType
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesBookmarked() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.bookmarked == entity.bookmarked
        }
    }

    @Test
    fun entityToDocument_roundTrip_preservesSize() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            val roundTripped = entity.toDocument().toDocumentEntity()
            roundTripped.size == entity.size
        }
    }
}
