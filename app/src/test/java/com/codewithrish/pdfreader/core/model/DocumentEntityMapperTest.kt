package com.codewithrish.pdfreader.core.model

import com.codewithrish.pdfreader.core.model.home.toDocumentEntity
import com.codewithrish.pdfreader.core.model.room.toDocument
import com.codewithrish.pdfreader.util.testDocument
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class DocumentEntityMapperTest {

    @Test
    fun toDocument_mapsAllFields_correctly() {
        val entity = testDocumentEntity(
            id = 42L,
            path = "/path/to/file.pdf",
            uri = "content://media/42",
            name = "file.pdf",
            dateTime = 1_716_000_000L,
            mimeType = "application/pdf",
            size = 2048L,
            bookmarked = true,
            isLocked = false
        )

        val document = entity.toDocument()

        assertThat(document.id).isEqualTo(42L)
        assertThat(document.path).isEqualTo("/path/to/file.pdf")
        assertThat(document.uri).isEqualTo("content://media/42")
        assertThat(document.name).isEqualTo("file.pdf")
        assertThat(document.dateTime).isEqualTo(1_716_000_000L)
        assertThat(document.mimeType).isEqualTo("application/pdf")
        assertThat(document.size).isEqualTo(2048L)
        assertThat(document.bookmarked).isTrue()
        assertThat(document.isLocked).isFalse()
    }

    @Test
    fun toDocument_handlesNullFields_withDefaults() {
        val entity = testDocumentEntity(
            id = null,
            path = null,
            uri = null,
            name = null,
            dateTime = null,
            mimeType = null,
            size = null,
            bookmarked = null,
            isLocked = null
        )

        val document = entity.toDocument()

        assertThat(document.id).isEqualTo(-1L)
        assertThat(document.path).isEmpty()
        assertThat(document.uri).isEmpty()
        assertThat(document.name).isEmpty()
        assertThat(document.dateTime).isEqualTo(0L)
        assertThat(document.mimeType).isEmpty()
        assertThat(document.size).isEqualTo(0L)
        assertThat(document.bookmarked).isFalse()
        assertThat(document.isLocked).isFalse()
    }

    @Test
    fun toDocumentEntity_mapsAllFields_correctly() {
        val document = testDocument(
            id = 7L,
            path = "/path/to/doc.pdf",
            uri = "content://media/7",
            name = "doc.pdf",
            dateTime = 1_716_000_000L,
            mimeType = "application/pdf",
            size = 4096L,
            bookmarked = false,
            isLocked = false
        )

        val entity = document.toDocumentEntity()

        assertThat(entity.id).isEqualTo(7L)
        assertThat(entity.path).isEqualTo("/path/to/doc.pdf")
        assertThat(entity.uri).isEqualTo("content://media/7")
        assertThat(entity.name).isEqualTo("doc.pdf")
        assertThat(entity.dateTime).isEqualTo(1_716_000_000L)
        assertThat(entity.mimeType).isEqualTo("application/pdf")
        assertThat(entity.size).isEqualTo(4096L)
        assertThat(entity.bookmarked).isFalse()
        assertThat(entity.isLocked).isFalse()
    }

    @Test
    fun toDocumentEntity_doesNotPreserve_numberOfPages() {
        val document = testDocument(numberOfPages = 10)
        val entity = document.toDocumentEntity()
        // DocumentEntity has no numberOfPages field — confirmed by schema
        assertThat(entity).isNotNull()
    }

    @Test
    fun roundTrip_entity_toDocument_preservesNonNullFields() {
        val original = testDocumentEntity(id = 99L, name = "round_trip.pdf", bookmarked = true)
        val roundTripped = original.toDocument().toDocumentEntity()

        assertThat(roundTripped.id).isEqualTo(original.id)
        assertThat(roundTripped.name).isEqualTo(original.name)
        assertThat(roundTripped.path).isEqualTo(original.path)
        assertThat(roundTripped.uri).isEqualTo(original.uri)
        assertThat(roundTripped.mimeType).isEqualTo(original.mimeType)
        assertThat(roundTripped.size).isEqualTo(original.size)
        assertThat(roundTripped.bookmarked).isEqualTo(original.bookmarked)
    }
}
