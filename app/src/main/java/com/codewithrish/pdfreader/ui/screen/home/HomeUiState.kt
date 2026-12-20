package com.codewithrish.pdfreader.ui.screen.home

import com.codewithrish.pdfreader.core.model.home.Document
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

data class HomeUiState (
    val isLoading: Boolean = true,
    val documents: List<Document> = emptyList(),
    val selectedDocumentForDetails: Document? = null,
    val errorMessage: Pair<String, String> = Pair("Home Screen Error", "Something went wrong")
)