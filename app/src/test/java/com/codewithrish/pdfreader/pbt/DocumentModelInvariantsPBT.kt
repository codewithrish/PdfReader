package com.codewithrish.pdfreader.pbt

import com.codewithrish.pdfreader.pbt.generators.DocumentGenerators
import io.kotest.property.forAll
import kotlinx.coroutines.test.runTest
import org.junit.Test

/**
 * PBT: Invariant properties for [Document] model (PBT-03).
 *
 * Properties:
 * - id is always positive for any generated document
 * - name is always non-blank
 * - uri is always non-blank
 * - size is always non-negative
 */
class DocumentModelInvariantsPBT {

    @Test
    fun document_id_isAlwaysPositive() = runTest {
        forAll(DocumentGenerators.document) { document ->
            document.id > 0L
        }
    }

    @Test
    fun document_name_isAlwaysNonBlank() = runTest {
        forAll(DocumentGenerators.document) { document ->
            document.name.isNotBlank()
        }
    }

    @Test
    fun document_uri_isAlwaysNonBlank() = runTest {
        forAll(DocumentGenerators.document) { document ->
            document.uri.isNotBlank()
        }
    }

    @Test
    fun document_size_isAlwaysNonNegative() = runTest {
        forAll(DocumentGenerators.document) { document ->
            document.size >= 0L
        }
    }

    @Test
    fun documentEntity_id_isAlwaysPositive() = runTest {
        forAll(DocumentGenerators.documentEntity) { entity ->
            (entity.id ?: -1L) > 0L
        }
    }
}
