package com.codewithrish.pdfreader.pbt

import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.domain.usecase.UpdateBookmarkStatusUseCase
import com.google.common.truth.Truth.assertThat
import io.kotest.property.Arb
import io.kotest.property.arbitrary.boolean
import io.kotest.property.arbitrary.long
import io.kotest.property.forAll
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * PBT: Idempotence property for [UpdateBookmarkStatusUseCase] (PBT-04).
 *
 * Property: calling UpdateBookmarkStatus twice with the same (id, isBookmarked)
 * should produce the same effect as calling it once — i.e., the repository's
 * updateBookmark function is called with the same arguments both times.
 */
class UpdateBookmarkIdempotencePBT {

    @Test
    fun updateBookmarkStatus_calledTwice_passesIdenticalArgsToRepository() = runTest {
        forAll(
            Arb.long(1L..1_000_000L),
            Arb.boolean()
        ) { id, isBookmarked ->
            val repository = mockk<DocumentsRepository>(relaxed = true)
            val useCase = UpdateBookmarkStatusUseCase(repository)

            // Collect both invocations to drive the channelFlow to completion
            useCase(id, isBookmarked).collect {}
            useCase(id, isBookmarked).collect {}

            // Idempotence: both calls forward the same (id, isBookmarked) to the repository
            coVerify(exactly = 2) { repository.updateBookmark(id, isBookmarked) }
            true
        }
    }
}
