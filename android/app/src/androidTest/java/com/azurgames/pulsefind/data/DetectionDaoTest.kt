package com.azurgames.pulsefind.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The Room layer had zero test coverage before this — everything else in
 * the app either goes through Compose (needs a real screen) or is pure
 * Kotlin already covered by the JVM unit tests. An in-memory database run
 * on-device is the one way to actually exercise the queries
 * [DetectionDao] promises: ordering, per-device lookup, and full wipe.
 */
@RunWith(AndroidJUnit4::class)
class DetectionDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: DetectionDao

    @Before
    fun createDb() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        dao = db.detectionDao()
    }

    @After
    fun closeDb() {
        db.close()
    }

    private fun detection(address: String, timestamp: Long, name: String = "Device") = Detection(
        deviceAddress = address,
        deviceName = name,
        latitude = 55.75,
        longitude = 37.61,
        timestampMillis = timestamp,
    )

    @Test
    fun observeAll_onEmptyDatabase_emitsEmptyList() = runBlocking {
        assertTrue(dao.observeAll().first().isEmpty())
    }

    @Test
    fun observeAll_ordersNewestFirst_regardlessOfInsertOrder() = runBlocking {
        dao.insert(detection("AA", timestamp = 1_000))
        dao.insert(detection("BB", timestamp = 3_000))
        dao.insert(detection("CC", timestamp = 2_000))

        val ordered = dao.observeAll().first()
        assertEquals(listOf("BB", "CC", "AA"), ordered.map { it.deviceAddress })
    }

    @Test
    fun observeLastForDevice_returnsOnlyTheNewestRowForThatAddress() = runBlocking {
        dao.insert(detection("AA", timestamp = 1_000, name = "Old sighting"))
        dao.insert(detection("AA", timestamp = 5_000, name = "Newest sighting"))
        dao.insert(detection("BB", timestamp = 9_000, name = "Different device"))

        val last = dao.observeLastForDevice("AA").first()
        assertEquals("Newest sighting", last?.deviceName)
    }

    @Test
    fun observeLastForDevice_forUnknownAddress_returnsNull() = runBlocking {
        dao.insert(detection("AA", timestamp = 1_000))

        assertNull(dao.observeLastForDevice("NEVER_SEEN").first())
    }

    @Test
    fun clearAll_removesEveryRow() = runBlocking {
        dao.insert(detection("AA", timestamp = 1_000))
        dao.insert(detection("BB", timestamp = 2_000))

        dao.clearAll()

        assertTrue(dao.observeAll().first().isEmpty())
        assertNull(dao.observeLastForDevice("AA").first())
    }
}
