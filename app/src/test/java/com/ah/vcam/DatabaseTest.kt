package com.ah.vcam

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.ah.vcam.data.*
import com.ah.vcam.ui.AppViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import android.os.Looper

@RunWith(RobolectricTestRunner::class)
class DatabaseTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var db: AppDatabase

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(app, AppDatabase::class.java).allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    @Test fun mediaAndPlaylists() = runBlocking {
        db.media().insert(MediaEntity("u", "Clip", "VIDEO"))
        db.media().toggleFavorite("u")
        db.media().savePosition("u", 1234)
        assertTrue(db.media().get("u")!!.favorite)
        assertEquals(1234, db.media().get("u")!!.positionMs)
        val id = db.playlists().insert(PlaylistEntity(name = "Mix"))
        db.playlists().add(PlaylistItemEntity(id, "u", 1))
        db.media().delete("u")
        assertTrue("items cascade", db.playlists().items().first().isEmpty())
    }

    @Test fun onlyOneActiveProfile() = runBlocking {
        val a = db.profiles().insert(ProfileEntity(name = "A"))
        val b = db.profiles().insert(ProfileEntity(name = "B"))
        db.profiles().activate(a, 1)
        db.profiles().activate(b, 2)
        assertEquals(listOf("B"), db.profiles().all().first().filter { it.active }.map { it.name })
    }

    @Test fun clearingHistoryKeepsFavoriteStreams() = runBlocking {
        db.streams().put(StreamEntity("https://a.example", favorite = true))
        db.streams().put(StreamEntity("https://b.example"))
        db.streams().clearHistory()
        assertEquals(listOf("https://a.example"), db.streams().all().first().map { it.url })
    }

    @Test fun viewModelIgnoresInvalidStreamAndSavesValid() {
        val model = AppViewModel(app, db, Dispatchers.Main)
        model.useStream("http://insecure.example")
        model.useStream("https://ok.example/a.m3u8")
        waitFor { runBlocking { db.streams().all().first().isNotEmpty() } }
        assertEquals(listOf("https://ok.example/a.m3u8"), runBlocking { db.streams().all().first().map { it.url } })
    }

    private fun waitFor(condition: () -> Boolean) {
        repeat(200) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condition()) return
            Thread.sleep(10)
        }
        fail("Timed out")
    }
}
