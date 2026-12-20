package com.codewithrish.pdfreader.ui.screen.home

import androidx.lifecycle.ViewModel
import com.codewithrish.pdfreader.core.data.repository.DocumentsRepository
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.toDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

@HiltViewModel
internal class HomeRecentsViewModel @Inject constructor(
    private val repository: DocumentsRepository,
) : ViewModel() {
    fun observe(ids: List<Long>): Flow<List<Document>> {
        if (ids.isEmpty()) return flowOf(emptyList())
        return repository.getDocumentsByIds(ids).map { rows ->
            val byId = rows.orEmpty().filterNotNull().associateBy { it.id }
            ids.mapNotNull { id -> byId[id]?.toDocument() }
        }
    }
}
