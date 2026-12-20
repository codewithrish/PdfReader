package com.codewithrish.pdfreader.core.data.repository

import com.codewithrish.pdfreader.core.data.room.dao.DocumentDao
import com.codewithrish.pdfreader.util.testDocumentEntity
import com.google.common.truth.Truth.assertThat
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test

class DocumentsRepositoryImplTest {

    private lateinit var dao: DocumentDao
    private lateinit var repository: DocumentsRepositoryImpl

    @Before
    fun setUp() {
        dao = mockk(relaxed = true)
        repository = DocumentsRepositoryImpl(dao)
    }

    @Test
    fun getAllDocuments_delegatesToDao() = runTest {
        val entities = listOf(testDocumentEntity(id = 1L), testDocumentEntity(id = 2L))
        every { dao.getAllDocuments() } returns flowOf(entities)

        val result = repository.getAllDocuments().first()

        assertThat(result).hasSize(2)
        verify(exactly = 1) { dao.getAllDocuments() }
    }

    @Test
    fun getAllDocumentsWithoutFlow_returnsListFromDao() = runTest {
        val entities = listOf(testDocumentEntity())
        coEvery { dao.getAllDocumentsWithoutFlow() } returns entities

        val result = repository.getAllDocumentsWithoutFlow()

        assertThat(result).hasSize(1)
    }

    @Test
    fun getDocumentById_returnsDocument_whenFound() = runTest {
        val entity = testDocumentEntity(id = 5L)
        every { dao.getDocumentById(5L) } returns entity

        val result = repository.getDocumentById(5L)

        assertThat(result).isEqualTo(entity)
    }

    @Test
    fun getDocumentById_returnsNull_whenNotFound() = runTest {
        every { dao.getDocumentById(999L) } returns null

        val result = repository.getDocumentById(999L)

        assertThat(result).isNull()
    }

    @Test
    fun getBookmarkedDocuments_returnsOnlyBookmarked() = runTest {
        val bookmarked = listOf(testDocumentEntity(id = 1L, bookmarked = true))
        coEvery { dao.getBookmarkedDocuments() } returns bookmarked

        val result = repository.getBookmarkedDocuments()

        assertThat(result).hasSize(1)
        assertThat(result.first()?.bookmarked).isTrue()
    }

    @Test
    fun delete_callsDaoWithCorrectId() = runTest {
        repository.delete(3L)

        coVerify(exactly = 1) { dao.delete(3L) }
    }

    @Test
    fun deleteByUri_callsDaoWithCorrectUri() = runTest {
        val uri = "content://media/42"
        repository.deleteByUri(uri)

        coVerify(exactly = 1) { dao.deleteByUri(uri) }
    }

    @Test
    fun updateBookmarkStatus_callsDaoWithCorrectParams() = runTest {
        repository.updateBookmarkStatus(10L, true)

        coVerify(exactly = 1) { dao.updateBookmarkStatus(10L, true) }
    }

    @Test
    fun insertDocument_callsDaoInsert() = runTest {
        val entity = testDocumentEntity()
        repository.insertDocument(entity)

        coVerify(exactly = 1) { dao.insertDocument(entity) }
    }
}
