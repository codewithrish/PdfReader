package com.codewithrish.pdfreader.core.data.room.dao

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.core.data.room.db.AppDatabase
import com.codewithrish.pdfreader.core.model.room.DocumentEntity
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: DocumentDao

    private fun entity(
        id: Long = 1L,
        name: String = "test.pdf",
        bookmarked: Boolean = false
    ) = DocumentEntity(
        id = id,
        uri = "content://media/external/file/$id",
        path = "/storage/$name",
        name = name,
        dateTime = 1_716_000_000L,
        mimeType = "application/pdf",
        size = 1024L,
        bookmarked = bookmarked,
        isLocked = false
    )

    @Before
    fun createDb() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = db.documentDao()
    }

    @After
    fun closeDb() = db.close()

    @Test
    fun insert_andGetAll_returnsInsertedDocuments() = runTest {
        dao.insertDocument(entity(id = 1L))
        dao.insertDocument(entity(id = 2L))

        val result = dao.getAllDocuments().first()
        assertThat(result).hasSize(2)
    }

    @Test
    fun insert_andGetById_returnsCorrectDocument() = runTest {
        dao.insertDocument(entity(id = 42L, name = "specific.pdf"))

        val result = dao.getDocumentById(42L)
        assertThat(result).isNotNull()
        assertThat(result?.name).isEqualTo("specific.pdf")
    }

    @Test
    fun insert_andGetById_returnsNull_whenNotFound() = runTest {
        val result = dao.getDocumentById(9999L)
        assertThat(result).isNull()
    }

    @Test
    fun delete_removesDocumentFromDb() = runTest {
        dao.insertDocument(entity(id = 5L))
        dao.delete(5L)

        val result = dao.getAllDocumentsWithoutFlow()
        assertThat(result.none { it?.id == 5L }).isTrue()
    }

    @Test
    fun deleteByUri_removesDocumentByUri() = runTest {
        val uri = "content://media/external/file/7"
        dao.insertDocument(entity(id = 7L))
        dao.deleteByUri(uri)

        val result = dao.getAllDocumentsWithoutFlow()
        assertThat(result.none { it?.uri == uri }).isTrue()
    }

    @Test
    fun updateBookmark_togglesBookmarkStatus() = runTest {
        dao.insertDocument(entity(id = 3L, bookmarked = false))
        dao.updateBookmark(3L, true)

        val result = dao.getDocumentById(3L)
        assertThat(result?.bookmarked).isTrue()
    }

    @Test
    fun updateBookmarkStatus_togglesBookmarkStatus() = runTest {
        dao.insertDocument(entity(id = 4L, bookmarked = false))
        dao.updateBookmarkStatus(4L, true)

        val result = dao.getDocumentById(4L)
        assertThat(result?.bookmarked).isTrue()
    }

    @Test
    fun getBookmarkedDocuments_returnsOnlyBookmarked() = runTest {
        dao.insertDocument(entity(id = 10L, bookmarked = false))
        dao.insertDocument(entity(id = 11L, bookmarked = true))
        dao.insertDocument(entity(id = 12L, bookmarked = true))

        val result = dao.getBookmarkedDocuments()
        assertThat(result).hasSize(2)
        assertThat(result.all { it?.bookmarked == true }).isTrue()
    }

    @Test
    fun getDocumentsByIds_returnsCorrectSubset() = runTest {
        dao.insertDocument(entity(id = 20L))
        dao.insertDocument(entity(id = 21L))
        dao.insertDocument(entity(id = 22L))

        val result = dao.getDocumentsByIds(listOf(20L, 22L)).first()
        assertThat(result?.map { it?.id }).containsExactly(20L, 22L)
    }

    @Test
    fun insert_duplicateId_doesNotReplace_onConflictIgnore() = runTest {
        dao.insertDocument(entity(id = 1L, name = "original.pdf"))
        dao.insertDocument(entity(id = 1L, name = "duplicate.pdf"))

        val result = dao.getDocumentById(1L)
        // OnConflictStrategy.IGNORE keeps the original
        assertThat(result?.name).isEqualTo("original.pdf")
    }

    @Test
    fun getAllDocumentsWithoutFlow_returnsAll() = runTest {
        dao.insertDocument(entity(id = 100L))
        dao.insertDocument(entity(id = 101L))

        val result = dao.getAllDocumentsWithoutFlow()
        assertThat(result.size).isAtLeast(2)
    }
}
