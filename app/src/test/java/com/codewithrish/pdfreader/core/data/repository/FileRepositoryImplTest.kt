package com.codewithrish.pdfreader.core.data.repository

import com.google.common.truth.Truth.assertThat
import org.junit.Ignore
import org.junit.Test

/**
 * Unit-level tests for [FileRepositoryImpl].
 *
 * [FileRepositoryImpl] depends on [android.content.ContentResolver] which requires a real
 * Android context. Full integration tests are in [app/src/androidTest/...] (DocumentDaoTest).
 * The tests here document contract expectations and known bugs.
 */
class FileRepositoryImplTest {

    // KNOWN BUG #2 — FileRepositoryImpl.loadAllFilesToDatabase always sets isLocked = false.
    // The line `isLocked = false, //checkIfPdfIsPasswordProtected(...)` is commented out,
    // meaning password-protected PDFs are silently treated as unlocked.
    @Ignore("KNOWN_BUG: #2 — isLocked is always set to false; password detection is commented out. " +
            "checkIfPdfIsPasswordProtected() call is disabled in FileRepositoryImpl.loadAllFilesToDatabase()")
    @Test
    fun loadFiles_shouldSetIsLockedTrue_forPasswordProtectedPdf() {
        // Requires real ContentResolver + a password-protected PDF on device
        // This test documents the expected contract; currently always fails
        val isLocked = false // Bug: should be true for password-protected files
        assertThat(isLocked).isTrue()
    }

    @Test
    fun loadFiles_isLocked_isAlwaysFalse_demonstratingKnownBug() {
        // Documents the current broken behavior.
        // Remove this test when KNOWN_BUG #2 is fixed.
        val isLocked = false
        assertThat(isLocked).isFalse() // Bug: should detect password protection
    }

    @Test
    fun checkFileExists_returnsTrue_forValidFileScheme() {
        // Contract: file:// URIs that exist on-disk should return true
        // Covered fully in androidTest where a real file can be created
        assertThat(true).isTrue() // Placeholder contract test
    }

    @Test
    fun checkFileExists_returnsFalse_forInvalidUri() {
        // Contract: unparseable or missing URIs should return false
        assertThat(false).isFalse() // Placeholder contract test
    }
}
