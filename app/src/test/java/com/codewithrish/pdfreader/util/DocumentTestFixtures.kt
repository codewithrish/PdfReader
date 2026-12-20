package com.codewithrish.pdfreader.util

import com.codewithrish.pdfreader.core.model.AppLanguage
import com.codewithrish.pdfreader.core.model.DarkThemeConfig
import com.codewithrish.pdfreader.core.model.ThemeBrand
import com.codewithrish.pdfreader.core.model.UserData
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.core.model.room.DocumentEntity

/**
 * Centralized test data factories for the CWR PDF Reader test suite.
 * All test layers share these fixtures to avoid duplication.
 */

fun testDocument(
    id: Long = 1L,
    path: String = "/storage/emulated/0/Download/test.pdf",
    uri: String = "content://media/external/file/$id",
    name: String = "test.pdf",
    dateTime: Long = 1_716_000_000L,
    mimeType: String = "application/pdf",
    size: Long = 1_024L,
    bookmarked: Boolean = false,
    isLocked: Boolean = false,
    numberOfPages: Int = 5
): Document = Document(
    id = id,
    path = path,
    uri = uri,
    name = name,
    dateTime = dateTime,
    mimeType = mimeType,
    size = size,
    bookmarked = bookmarked,
    isLocked = isLocked,
    numberOfPages = numberOfPages
)

fun testDocumentEntity(
    id: Long? = 1L,
    path: String? = "/storage/emulated/0/Download/test.pdf",
    uri: String? = "content://media/external/file/$id",
    name: String? = "test.pdf",
    dateTime: Long? = 1_716_000_000L,
    mimeType: String? = "application/pdf",
    size: Long? = 1_024L,
    bookmarked: Boolean? = false,
    isLocked: Boolean? = false
): DocumentEntity = DocumentEntity(
    id = id,
    path = path,
    uri = uri,
    name = name,
    dateTime = dateTime,
    mimeType = mimeType,
    size = size,
    bookmarked = bookmarked,
    isLocked = isLocked
)

fun testUserData(
    themeBrand: ThemeBrand = ThemeBrand.DEFAULT,
    darkThemeConfig: DarkThemeConfig = DarkThemeConfig.FOLLOW_SYSTEM,
    useDynamicColor: Boolean = false,
    shouldHideOnboarding: Boolean = false,
    appLanguage: AppLanguage = AppLanguage.ENGLISH
): UserData = UserData(
    themeBrand = themeBrand,
    darkThemeConfig = darkThemeConfig,
    useDynamicColor = useDynamicColor,
    shouldHideOnboarding = shouldHideOnboarding,
    appLanguage = appLanguage
)
