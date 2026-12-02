/*
 * SPDX-FileCopyrightText: 2024 Joinside <suitor-fall-life@duck.com>
 *
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package de.fampopprol.dhbwhorb.data.dualis.remote.services

import androidx.room.Room
import de.fampopprol.dhbwhorb.core.error.Outcome
import de.fampopprol.dhbwhorb.data.dualis.remote.DualisApiClient
import de.fampopprol.dhbwhorb.data.dualis.remote.session.ReAuthenticator
import de.fampopprol.dhbwhorb.data.dualis.remote.session.SessionManager
import de.fampopprol.dhbwhorb.data.helpers.TimeHelper
import de.fampopprol.dhbwhorb.data.storage.credentials.FakeSecureStorage
import de.fampopprol.dhbwhorb.data.storage.database.AppDatabase
import de.fampopprol.dhbwhorb.data.storage.database.RoomTransactionRunner
import de.fampopprol.dhbwhorb.data.storage.database.TransactionRunner
import de.fampopprol.dhbwhorb.data.storage.database.createRoomDatabase
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.LectureEventDao
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureEventEntity
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respondOk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Replacing a week has to be invisible until it is complete.
 *
 * Dualis lists a week row by row, so the lectures arrive — and used to be inserted — in time
 * order. Anything that read the table halfway through saw the morning lectures and nothing after
 * them. This runs against a real database file because the guarantee lives in SQLite: an
 * in-memory fake has no second connection to read from.
 */
class LectureWeekReplaceTest {

    private val databaseFile = Files.createTempFile("dhbw-week-replace", ".db").toFile()
    private val database: AppDatabase =
        createRoomDatabase(Room.databaseBuilder<AppDatabase>(name = databaseFile.absolutePath))

    // Relative to today: the save prunes anything that ended more than 60 days ago.
    private val monday = TimeHelper.now().date.plus(7, DateTimeUnit.DAY)
    private val weekStart = monday.atTime(0, 0)
    private val weekEnd = monday.plus(6, DateTimeUnit.DAY).atTime(23, 59)

    @AfterTest
    fun cleanUp() {
        database.close()
        databaseFile.delete()
        listOf("-wal", "-shm").forEach { java.io.File(databaseFile.absolutePath + it).delete() }
    }

    @Test
    fun aReaderDuringTheSaveSeesTheOldWeekNotAHalfWrittenOne() = runBlocking {
        val oldWeek = week("OLD", 8, 10, 13, 15)
        val newWeek = week("NEW", 8, 10, 13, 15)
        val seeded = service(RoomTransactionRunner(database), peekAfterInserts = Int.MAX_VALUE)
            .saveLecturesToDatabase(oldWeek, weekStart, weekEnd)
        assertTrue(seeded is Outcome.Ok, "seeding failed: $seeded")
        assertEquals(4, database.lectureDao().getAll().size)

        val peeks = mutableListOf<List<String>>()
        val result = service(RoomTransactionRunner(database), peekAfterInserts = 2) { peeks += it }
            .saveLecturesToDatabase(newWeek, weekStart, weekEnd)

        assertTrue(result is Outcome.Ok)
        assertEquals(1, peeks.size)
        assertEquals(
            listOf("OLD@8", "OLD@10", "OLD@13", "OLD@15"),
            peeks.single(),
            "halfway through the save, another reader must still see the complete old week"
        )
        assertEquals(
            listOf("NEW@8", "NEW@10", "NEW@13", "NEW@15"),
            database.lectureDao().getAll().sortedBy { it.startTime }.map { it.fullSubjectName }
        )
    }

    /** The control: without the transaction the same read sees exactly the bug. */
    @Test
    fun withoutATransactionTheReaderSeesOnlyTheMorning() = runBlocking {
        val peeks = mutableListOf<List<String>>()
        service(TransactionRunner.Direct, peekAfterInserts = 2) { peeks += it }
            .saveLecturesToDatabase(week("NEW", 8, 10, 13, 15), weekStart, weekEnd)

        assertEquals(listOf("NEW@8", "NEW@10"), peeks.single())
    }

    private fun week(name: String, vararg hours: Int) = hours.map { hour ->
        LectureEventEntity(
            lectureId = 0,
            shortSubjectName = name,
            fullSubjectName = "$name@$hour",
            startTime = monday.atTime(hour, 0),
            endTime = monday.atTime(hour + 1, 30),
            location = "HOR-120",
            isTest = false,
            fetchedAt = weekStart
        ).apply { lecturers = listOf("Dr. $name") }
    }

    /**
     * The real service on the real database, whose lecture DAO reads the table from a fresh
     * coroutine — outside any transaction, like the timetable screen — after [peekAfterInserts].
     */
    private fun service(
        transactions: TransactionRunner,
        peekAfterInserts: Int,
        onPeek: (List<String>) -> Unit = {}
    ): DualisLectureService {
        val real = database.lectureDao()
        val peeking = object : LectureEventDao by real {
            var inserts = 0
            override suspend fun insert(lecture: LectureEventEntity): Long {
                val id = real.insert(lecture)
                if (++inserts == peekAfterInserts) {
                    val seen = CoroutineScope(Dispatchers.IO).async { real.getAll() }.await()
                    onPeek(seen.sortedBy { it.startTime }.map { it.fullSubjectName.orEmpty() })
                }
                return id
            }
        }

        val sessionManager = SessionManager(FakeSecureStorage())
        val apiClient = DualisApiClient(HttpClient(MockEngine { respondOk() }))
        return DualisLectureService(
            apiClient = apiClient,
            sessionManager = sessionManager,
            gateway = DualisPageGateway(
                apiClient,
                sessionManager,
                ReAuthenticator(sessionManager, AuthenticationService(sessionManager, HttpClient(MockEngine { respondOk() })))
            ),
            lectureEventDao = peeking,
            lecturerDao = database.lecturerDao(),
            lectureLecturerCrossRefDao = database.lectureLecturerCrossRefDao(),
            transactions = transactions
        )
    }
}
