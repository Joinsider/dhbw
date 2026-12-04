package de.fampopprol.dhbwhorb.testutil

import de.fampopprol.dhbwhorb.data.storage.database.AppDatabase
import de.fampopprol.dhbwhorb.data.storage.database.dao.documents.CachedDocumentDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.grades.GradeDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.grades.GradeCacheMetadataDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.LecturerDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.LectureEventDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.LectureLecturerCrossRefDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.SyncMetadataDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.mensa.MensaDayCacheDao
import de.fampopprol.dhbwhorb.data.storage.database.dao.timetable.TimetableChangeDao
import de.fampopprol.dhbwhorb.data.storage.database.entities.mensa.MensaDayCacheEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureEventEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LecturerEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureLecturerCrossRef
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.LectureWithLecturers
import de.fampopprol.dhbwhorb.data.storage.database.entities.timetable.TimetableChangeEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.documents.CachedDocumentEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.documents.CachedDocumentHead
import de.fampopprol.dhbwhorb.data.storage.database.entities.grades.GradeEntity
import de.fampopprol.dhbwhorb.data.storage.database.entities.grades.GradeCacheMetadata
import de.fampopprol.dhbwhorb.data.storage.database.entities.SyncMetadataEntity
import androidx.room.InvalidationTracker
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDateTime

class MockAppDatabase : AppDatabase() {
    override fun lectureDao(): LectureEventDao = MockLectureEventDao()
    override fun lecturerDao(): LecturerDao = MockLecturerDao()
    override fun lectureLecturerCrossRefDao(): LectureLecturerCrossRefDao = MockLectureLecturerCrossRefDao()
    override fun gradeDao(): GradeDao = MockGradeDao()
    override fun gradeCacheMetadataDao(): GradeCacheMetadataDao = MockGradeCacheMetadataDao()
    override fun cachedDocumentDao(): CachedDocumentDao = InMemoryCachedDocumentDao()
    override fun syncMetadataDao(): SyncMetadataDao = MockSyncMetadataDao()
    override fun mensaDayCacheDao(): MensaDayCacheDao = InMemoryMensaDayCacheDao()
    override fun timetableChangeDao(): TimetableChangeDao = InMemoryTimetableChangeDao()
    override fun createInvalidationTracker(): InvalidationTracker = throw NotImplementedError()
    
    @Suppress("NOTHING_TO_OVERRIDE")
    override fun clearAllTables() { /* no-op: test double does not need to persist writes */ }
}

// Open so a test can answer one query for real without reimplementing the other twelve.
open class MockLectureEventDao : LectureEventDao {
    override suspend fun insert(lecture: LectureEventEntity): Long = 0L
    override suspend fun insertAll(lectures: List<LectureEventEntity>) { /* no-op: test double does not need to persist writes */ }
    override suspend fun update(lecture: LectureEventEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun delete(lecture: LectureEventEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun getById(id: Long): LectureEventEntity? = null
    override fun getAllFlow(): Flow<List<LectureEventEntity>> = flowOf(emptyList())
    override suspend fun getAll(): List<LectureEventEntity> = emptyList()
    override suspend fun getByIdWithLecturers(id: Long): LectureWithLecturers? = null
    override suspend fun getAllWithLecturers(): List<LectureWithLecturers> = emptyList()
    override fun getAllWithLecturersFlow(): Flow<List<LectureWithLecturers>> = flowOf(emptyList())
    override suspend fun deleteById(id: Long) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteAll() { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteInRange(start: LocalDateTime, end: LocalDateTime) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteEndedBefore(cutoff: LocalDateTime) { /* no-op: test double does not need to persist writes */ }
}

class MockLecturerDao : LecturerDao {
    override suspend fun insert(lecturer: LecturerEntity): Long = 0L
    override suspend fun insertAll(lecturers: List<LecturerEntity>) { /* no-op: test double does not need to persist writes */ }
    override suspend fun update(lecturer: LecturerEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun delete(lecturer: LecturerEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteById(id: Long) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteAll() { /* no-op: test double does not need to persist writes */ }
    override suspend fun getAll(): List<LecturerEntity> = emptyList()
    override fun getAllFlow(): Flow<List<LecturerEntity>> = flowOf(emptyList())
    override suspend fun getById(id: Long): LecturerEntity? = null
    override suspend fun searchByName(searchQuery: String): List<LecturerEntity> = emptyList()
}

class MockLectureLecturerCrossRefDao : LectureLecturerCrossRefDao {
    override suspend fun insert(crossRef: LectureLecturerCrossRef) { /* no-op: test double does not need to persist writes */ }
    override suspend fun insertAll(crossRefs: List<LectureLecturerCrossRef>) { /* no-op: test double does not need to persist writes */ }
    override suspend fun delete(crossRef: LectureLecturerCrossRef) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteByLectureId(lectureId: Long) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteByLecturerId(lecturerId: Long) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteAll() { /* no-op: test double does not need to persist writes */ }
    override suspend fun getByLectureId(lectureId: Long): List<LectureLecturerCrossRef> = emptyList()
    override suspend fun getByLecturerId(lecturerId: Long): List<LectureLecturerCrossRef> = emptyList()
}

class MockGradeDao : GradeDao {
    override suspend fun insert(grade: GradeEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun insertAll(grades: List<GradeEntity>) { /* no-op: test double does not need to persist writes */ }
    override suspend fun getGradesForSemester(studentId: String, semesterId: String): List<GradeEntity> = emptyList()
    override suspend fun deleteGradesForSemester(studentId: String, semesterId: String) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteAll() { /* no-op: test double does not need to persist writes */ }
}

class MockGradeCacheMetadataDao : GradeCacheMetadataDao {
    override suspend fun insert(metadata: GradeCacheMetadata) { /* no-op: test double does not need to persist writes */ }
    override suspend fun getMetadata(studentId: String, semesterId: String): GradeCacheMetadata? = null
    override suspend fun deleteMetadata(studentId: String, semesterId: String) { /* no-op: test double does not need to persist writes */ }
    override suspend fun deleteAll() { /* no-op: test double does not need to persist writes */ }
}

class MockSyncMetadataDao : SyncMetadataDao {
    override suspend fun insert(syncMetadataEntity: SyncMetadataEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun insertAll(syncMetadataEntities: List<SyncMetadataEntity>) { /* no-op: test double does not need to persist writes */ }
    override suspend fun update(syncMetadataEntity: SyncMetadataEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun delete(syncMetadataEntity: SyncMetadataEntity) { /* no-op: test double does not need to persist writes */ }
    override suspend fun getSyncMetadata(key: String): SyncMetadataEntity? = null
    override suspend fun clearAllSyncMetadata() { /* no-op: test double does not need to persist writes */ }
    override suspend fun getAllSyncMetadata(): List<SyncMetadataEntity> = emptyList()
    override suspend fun deleteByKey(key: String) { /* no-op: test double does not need to persist writes */ }
}

/**
 * The document cache, in a map.
 *
 * Behaves like the real DAO rather than answering nothing: the cache's whole job is what it does
 * on the second call, which a stub that always returns null can never show.
 */
open class InMemoryCachedDocumentDao : CachedDocumentDao {
    private val stored = mutableMapOf<String, CachedDocumentEntity>()

    override suspend fun insert(document: CachedDocumentEntity) {
        stored[document.downloadUrl] = document
    }

    override suspend fun get(downloadUrl: String): CachedDocumentEntity? = stored[downloadUrl]

    override suspend fun delete(downloadUrl: String) {
        stored.remove(downloadUrl)
    }

    override suspend fun deleteCachedAtOrBefore(cutoffTimestamp: Long): Int {
        val doomed = stored.values.filter { it.cachedAtTimestamp <= cutoffTimestamp }.map { it.downloadUrl }
        doomed.forEach { stored.remove(it) }
        return doomed.size
    }

    override suspend fun heads(headLength: Int): List<CachedDocumentHead> =
        stored.values.map { CachedDocumentHead(it.downloadUrl, it.content.copyOf(minOf(headLength, it.content.size))) }

    override suspend fun deleteAll() {
        stored.clear()
    }

    /** For the assertions: how many documents are held right now. */
    val size: Int get() = stored.size
}

open class InMemoryMensaDayCacheDao : MensaDayCacheDao {
    private val stored = mutableMapOf<String, MensaDayCacheEntity>()

    override suspend fun getAllDays(): List<MensaDayCacheEntity> =
        stored.values.sortedBy { it.dateIso }

    override suspend fun getDay(dateIso: String): MensaDayCacheEntity? = stored[dateIso]

    override suspend fun upsertDay(day: MensaDayCacheEntity) {
        stored[day.dateIso] = day
    }

    override suspend fun upsertDays(days: List<MensaDayCacheEntity>) {
        days.forEach { stored[it.dateIso] = it }
    }

    override suspend fun deleteBefore(cutoffDateIso: String) {
        val doomed = stored.keys.filter { it < cutoffDateIso }
        doomed.forEach { stored.remove(it) }
    }

    override suspend fun deleteAll() {
        stored.clear()
    }
}

/**
 * The change history table, in a list — with the same ordering and pruning the SQL does, so the
 * repository's retention rules can be tested without a database.
 */
open class InMemoryTimetableChangeDao : TimetableChangeDao {
    private val stored = MutableStateFlow<List<TimetableChangeEntity>>(emptyList())
    private var nextId = 1L

    /** Every row, in insertion order, for the assertions. */
    val rows: List<TimetableChangeEntity> get() = stored.value

    override fun observeAll(): Flow<List<TimetableChangeEntity>> = stored.map { rows ->
        rows.sortedWith(compareByDescending<TimetableChangeEntity> { it.detectedAtMillis }.thenBy { it.id })
    }

    override suspend fun insertAll(changes: List<TimetableChangeEntity>) {
        stored.value = stored.value + changes.map { it.copy(id = nextId++) }
    }

    override suspend fun markAllSeen() {
        stored.value = stored.value.map { it.copy(seen = true) }
    }

    override suspend fun deleteDetectedBefore(cutoffMillis: Long) {
        stored.value = stored.value.filter { it.detectedAtMillis >= cutoffMillis }
    }

    override suspend fun keepNewest(keep: Int) {
        val kept = stored.value
            .sortedWith(compareByDescending<TimetableChangeEntity> { it.detectedAtMillis }.thenByDescending { it.id })
            .take(keep)
            .map { it.id }
            .toSet()
        stored.value = stored.value.filter { it.id in kept }
    }

    override suspend fun deleteAll() {
        stored.value = emptyList()
    }
}
