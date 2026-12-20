package com.codewithrish.pdfreader.core.data.room.db

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.common.truth.Truth.assertThat
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        db = Room.inMemoryDatabaseBuilder(
            ApplicationProvider.getApplicationContext(),
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        // Room opens the underlying SQLite connection on first access.
        db.openHelper.writableDatabase
    }

    @After
    fun closeDb() = db.close()

    @Test
    fun database_canBeCreated() {
        assertThat(db).isNotNull()
        assertThat(db.isOpen).isTrue()
    }

    @Test
    fun documentDao_isNotNull() {
        assertThat(db.documentDao()).isNotNull()
    }

    @Test
    fun database_closesCleanly() {
        db.close()
        assertThat(db.isOpen).isFalse()
    }
}
