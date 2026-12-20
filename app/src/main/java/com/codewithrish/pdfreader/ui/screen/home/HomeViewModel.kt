package com.codewithrish.pdfreader.ui.screen.home

import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlin.time.Duration.Companion.seconds
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.codewithrish.pdfreader.core.common.BaseViewModel
import com.codewithrish.pdfreader.core.common.network.DbResultState
import com.codewithrish.pdfreader.core.domain.usecase.CheckFileExistsUseCase
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentByUriUseCase
import com.codewithrish.pdfreader.core.domain.usecase.DeleteDocumentUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetAllDocumentsWithoutFlowUseCase
import com.codewithrish.pdfreader.core.domain.usecase.GetDocumentByIdUseCase
import com.codewithrish.pdfreader.core.domain.usecase.LoadFilesToDbUseCase
import com.codewithrish.pdfreader.core.domain.usecase.UpdateBookmarkStatusUseCase
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.toDocument
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val getDocumentByIdUseCase: GetDocumentByIdUseCase,
//    private val getDocumentByIdAsFlowUseCase: GetDocumentByIdAsFlowUseCase,
//    private val getAllDocumentsUseCase: GetAllDocumentsUseCase,
    private val getAllDocumentsWithoutFlowUseCase: GetAllDocumentsWithoutFlowUseCase,
    private val deleteDocumentUseCase: DeleteDocumentUseCase,
    private val updateBookmarkStatusUseCase: UpdateBookmarkStatusUseCase,
    private val loadFilesUseCase: LoadFilesToDbUseCase,
    private val checkFileExistsUseCase: CheckFileExistsUseCase,
    private val deleteDocumentByUriUseCase: DeleteDocumentByUriUseCase,
) : BaseViewModel<HomeUiState, HomeUiEvent>() {

    private var loadJob: Job? = null
    private var lastScanAt: TimeMark? = null
    private var mediaOnly = false
    private var galleryRevision = 0

    internal fun refreshIfStale(mediaOnly: Boolean = false, galleryRevision: Int = 0) {
        this.mediaOnly = mediaOnly
        val galleryChanged = this.galleryRevision != galleryRevision
        if (loadJob?.isActive == true) return
        this.galleryRevision = galleryRevision
        if (galleryChanged || lastScanAt?.let { it.elapsedNow() < 30.seconds } != true) {
            getAllDocuments(scanFiles = true)
        }
    }

    internal fun loadCachedMedia() {
        mediaOnly = true
        getAllDocuments()
    }

    override fun initState(): HomeUiState = HomeUiState()

    override fun onEvent(event: HomeUiEvent) {
        when (event) {
            is HomeUiEvent.OnDocumentsLoadInDb -> {
                Timber.tag("HomeViewModel").d("OnDocumentsLoadInDb")
                getAllDocuments(scanFiles = true)
            }
            is HomeUiEvent.OnDocumentsLoad -> {
                Timber.tag("HomeViewModel").d("OnDocumentsLoad")
                getAllDocuments()
            }
            is HomeUiEvent.OpenDocument -> {
            }
            is HomeUiEvent.DeleteDocument -> {
                deleteDocument(event.document)
            }

            is HomeUiEvent.OnBookmarkClick -> {
                updateBookmarkStatus(event.id, event.isBookmarked)
            }

            is HomeUiEvent.CheckFileExists -> {
                checkFileExists(event.uri)
            }

            is HomeUiEvent.UpdateSelectedDocument -> {
                updateSelectedDocument(event.document)
            }

            is HomeUiEvent.PrintDocument -> {
            }
            is HomeUiEvent.ShareDocument -> {
            }
        }
    }

    private fun updateBookmarkStatus(
        id: Long,
        isBookmarked: Boolean
    ) {
        viewModelScope.launch {
            updateBookmarkStatusUseCase(id, isBookmarked).collectLatest { result ->
                when (result) {
                    is DbResultState.Error -> updateState {
                        it.copy(errorMessage = Pair(it.errorMessage.first, result.error))
                    }
                    DbResultState.Idle -> {}
                    DbResultState.Loading -> {}
                    is DbResultState.Success -> updateState { state ->
                        state.copy(
                            documents = state.documents.map { document ->
                                if (document.id == id) document.copy(bookmarked = isBookmarked) else document
                            },
                            selectedDocumentForDetails = state.selectedDocumentForDetails?.let { document ->
                                if (document.id == id) document.copy(bookmarked = isBookmarked) else document
                            },
                        )
                    }
                }
            }
        }
    }

    private fun deleteDocument(document: Document) {
        viewModelScope.launch {
            deleteDocumentUseCase(document).collectLatest { result ->
                when (result) {
                    is DbResultState.Error -> updateState {
                        it.copy(errorMessage = Pair(it.errorMessage.first, result.error))
                    }
                    DbResultState.Idle -> {}
                    DbResultState.Loading -> {}
                    is DbResultState.Success -> {}
                }
            }
        }
    }

    private fun getAllDocuments(scanFiles: Boolean = false) {
        if (loadJob?.isActive == true) return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            updateState { it.copy(isLoading = true) }
            if (scanFiles) {
                // Wait for the scan and its inserts before reading the document list.
                loadFilesUseCase(mediaOnly).collect { result ->
                    if (result is DbResultState.Success) lastScanAt = TimeSource.Monotonic.markNow()
                    if (result is DbResultState.Error) {
                        updateState {
                            it.copy(errorMessage = Pair(it.errorMessage.first, result.error))
                        }
                    }
                }
            }

            getAllDocumentsWithoutFlowUseCase(mediaOnly).collect { result ->
                when (result) {
                    is DbResultState.Error -> updateState {
                        it.copy(
                            isLoading = false,
                            errorMessage = Pair(it.errorMessage.first, result.error)
                        )
                    }
                    is DbResultState.Success -> {
                        val documents = withContext(Dispatchers.Default) {
                            result.data.filterNotNull().map { entity -> entity.toDocument() }
                        }
                        updateState { it.copy(documents = documents, isLoading = false) }
                    }
                    DbResultState.Idle -> updateState { it.copy(isLoading = false) }
                    DbResultState.Loading -> Unit
                }
            }
        }
    }

    private fun checkFileExists(uri: String) {
        viewModelScope.launch {
            checkFileExistsUseCase(uri).collectLatest { result ->
                when (result) {
                    is DbResultState.Error -> {}
                    DbResultState.Idle -> {}
                    DbResultState.Loading -> {}
                    is DbResultState.Success -> {
                        if (!result.data) {
                            deleteDocumentByUri(uri)
                        }
                    }
                }
            }
        }
    }

    private fun deleteDocumentByUri(uri: String) {
        viewModelScope.launch {
            deleteDocumentByUriUseCase(uri).collectLatest { result ->
                when (result) {
                    is DbResultState.Error -> updateState {
                        it.copy(errorMessage = Pair(it.errorMessage.first, result.error))
                    }
                    DbResultState.Idle -> {}
                    DbResultState.Loading -> {}
                    is DbResultState.Success -> {}
                }
            }
        }
    }

    private fun updateSelectedDocument(document: Document?) {
        viewModelScope.launch {
            updateState { it.copy(selectedDocumentForDetails = document) }
        }
    }
}
