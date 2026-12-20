package com.codewithrish.pdfreader.ui.screen.document_viewer

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavOptionsBuilder
import androidx.navigation.toRoute
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.pdf.PdfTool
import com.codewithrish.pdfreader.navigation.serializer.genericNavType
import com.codewithrish.pdfreader.navigation.wrapper.animatedComposable
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.codewithrish.pdfreader.ui.screen.home.type
import kotlinx.serialization.Serializable
import kotlin.reflect.typeOf

@Serializable data class ViewDocumentRoute(val document: Document)

fun NavController.navigateToViewDocument(
    document: Document,
    navOptions: NavOptionsBuilder.() -> Unit = {}
) = navigate(route = ViewDocumentRoute(document = document), navOptions)

fun NavGraphBuilder.documentScreen(
    goBack: () -> Unit,
    onTool: (PdfTool, Document) -> Unit,
) {
    animatedComposable<ViewDocumentRoute>(
        typeMap = mapOf(typeOf<Document>() to genericNavType<Document>())
    ) { backStackEntry ->
        val document = backStackEntry.toRoute<ViewDocumentRoute>().document
        if (document.type != DocumentType.PDF) {
            LibraryDocumentPreview(document, goBack)
            return@animatedComposable
        }
        ViewDocumentScreen(document, goBack, onTool)
    }
}
