package com.codewithrish.pdfreader.pbt.generators

import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.DocumentEntity
import io.kotest.property.Arb
import io.kotest.property.arbitrary.arbitrary
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.long
import io.kotest.property.arbitrary.string
import io.kotest.property.arbitrary.stringPattern

/**
 * Kotest [Arb] generators for domain models.
 * Shared across all PBT test classes (PBT-07: Reusable generators).
 */
object DocumentGenerators {

    /**
     * Arbitrary [DocumentEntity] with valid (non-null) fields.
     * All fields that are nullable in the Room schema are given non-null values here
     * to match realistic data produced by the file scanner.
     */
    val documentEntity: Arb<DocumentEntity> = arbitrary {
        val id = Arb.long(1L..1_000_000L).bind()
        val name = Arb.string(1..40).bind() + ".pdf"
        DocumentEntity(
            id = id,
            path = "/storage/emulated/0/Download/$name",
            uri = "content://media/external/file/$id",
            name = name,
            dateTime = Arb.long(0L..System.currentTimeMillis()).bind(),
            mimeType = "application/pdf",
            size = Arb.long(0L..10_000_000L).bind(),
            bookmarked = Arb.boolean().bind(),
            isLocked = Arb.boolean().bind()
        )
    }

    /**
     * Arbitrary [Document] with valid (non-null) fields.
     */
    val document: Arb<Document> = arbitrary {
        val id = Arb.long(1L..1_000_000L).bind()
        val name = Arb.string(1..40).bind() + ".pdf"
        Document(
            id = id,
            path = "/storage/emulated/0/Download/$name",
            uri = "content://media/external/file/$id",
            name = name,
            dateTime = Arb.long(0L..System.currentTimeMillis()).bind(),
            mimeType = "application/pdf",
            size = Arb.long(0L..10_000_000L).bind(),
            bookmarked = Arb.boolean().bind(),
            isLocked = Arb.boolean().bind(),
            numberOfPages = Arb.long(1L..500L).bind().toInt()
        )
    }

    /**
     * Positive byte counts for formatDataSize PBT.
     */
    val positiveByteCount: Arb<Long> = Arb.long(0L..1_099_511_627_776L) // 0 to 1 TB
}
