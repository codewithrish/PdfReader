package com.codewithrish.pdfreader.core.model

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocumentTypeTest {

    @Test
    fun pdf_hasPdfMimeType() {
        val mimeTypes = DocumentType.PDF.mimeTypes
        assertThat(mimeTypes).containsExactly("application/pdf")
    }

    @Test
    fun docx_hasDocxMimeType() {
        val mimeTypes = DocumentType.WORD.mimeTypes
        assertThat(mimeTypes).isNotEmpty()
        assertThat(mimeTypes.filterNotNull()).isNotEmpty()
    }

    @Test
    fun xlsx_hasXlsxMimeType() {
        val mimeTypes = DocumentType.EXCEL.mimeTypes
        assertThat(mimeTypes.filterNotNull()).isNotEmpty()
    }

    @Test
    fun pptx_hasPptxMimeType() {
        val mimeTypes = DocumentType.PPT.mimeTypes
        assertThat(mimeTypes.filterNotNull()).isNotEmpty()
    }

    @Test
    fun txt_hasTextMimeType() {
        val mimeTypes = DocumentType.TXT.mimeTypes
        assertThat(mimeTypes).contains("text/plain")
    }

    @Test
    fun image_hasPngAndJpegMimeTypes() {
        val mimeTypes = DocumentType.IMAGE.mimeTypes.filterNotNull()
        assertThat(mimeTypes).contains("image/png")
        assertThat(mimeTypes).contains("image/jpeg")
    }

    @Test
    fun csv_shouldHaveCorrectMimeType() {
        val mimeTypes = DocumentType.CSV.mimeTypes
        assertThat(mimeTypes).contains("text/csv")
    }
}
