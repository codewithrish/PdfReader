package com.codewithrish.pdfreader.ui.screen.home

import androidx.lifecycle.ViewModel
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.toDocument
import com.codewithrish.pdfreader.ui.screen.notes.Note
import com.codewithrish.pdfreader.ui.screen.notes.NoteLocation
import com.codewithrish.pdfreader.ui.screen.notes.NotesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
internal class HomeRecentsViewModel @Inject constructor(
    private val repository: DocumentsRepository,
    private val notes: NotesStore,
) : ViewModel() {
    fun searchDocuments(term: String): Flow<List<Document>> =
        if (term.isBlank()) flowOf(emptyList())
        else repository.searchByName("%$term%").map { rows ->
            rows.orEmpty().asSequence().filterNotNull().filter { it.name?.contains(term, true) == true }
                .take(30).map { it.toDocument() }.toList()
        }

    suspend fun searchNotes(term: String): List<Note> = withContext(Dispatchers.IO) {
        if (term.isBlank()) emptyList()
        else notes.load().filter { it.location == NoteLocation.ACTIVE && it.matches(term) }.take(20)
    }

    fun observe(ids: List<Long>): Flow<List<Document>> {
        if (ids.isEmpty()) return flowOf(emptyList())
        return repository.getDocumentsByIds(ids).map { rows ->
            val byId = rows.orEmpty().filterNotNull().associateBy { it.id }
            ids.mapNotNull { id -> byId[id]?.toDocument() }
        }
    }
}
