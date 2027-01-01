package com.blocodenotas.data

import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt = 0 AND diaryDay = 0 ORDER BY pinned DESC, updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt = 0 AND diaryDay != 0 ORDER BY diaryDay DESC, updatedAt DESC, id DESC")
    fun observeDiary(): Flow<List<Note>>

    @Query("SELECT * FROM notes WHERE deletedAt != 0 ORDER BY deletedAt DESC, id DESC")
    fun observeTrash(): Flow<List<Note>>

    /** Notas na lixeira não são devolvidas. */
    @Query("SELECT * FROM notes WHERE id = :id AND deletedAt = 0")
    suspend fun get(id: Long): Note?

    @Query("SELECT * FROM notes WHERE deletedAt = 0 AND (reminderAt != 0 OR snoozeAt != 0)")
    suspend fun withReminder(): List<Note>

    /** Devolve o id gerado ao inserir, ou -1 ao atualizar. */
    @Upsert
    suspend fun upsert(note: Note): Long

    @Insert
    suspend fun insertAll(notes: List<Note>)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    /** Só muda se o lembrete ainda for o mesmo que foi entregue. */
    @Query(
        "UPDATE notes SET reminderAt = :newReminder, snoozeAt = :newSnooze " +
            "WHERE id = :id AND reminderAt = :reminderAt AND snoozeAt = :snoozeAt",
    )
    suspend fun advanceReminder(id: Long, reminderAt: Long, snoozeAt: Long, newReminder: Long, newSnooze: Long)

    /** Com a próxima repetição já marcada, o adiamento fica à parte e não a desloca. */
    @Query(
        "UPDATE notes SET alarm = 1, " +
            "reminderAt = CASE WHEN reminderAt = 0 THEN :at ELSE reminderAt END, " +
            "snoozeAt = CASE WHEN reminderAt = 0 THEN 0 ELSE :at END WHERE id = :id AND deletedAt = 0",
    )
    suspend fun snooze(id: Long, at: Long)

    @Query("UPDATE notes SET labels = :labels WHERE id = :id")
    suspend fun setLabels(id: Long, labels: String)

    /** Inclusive na lixeira. */
    @Query("SELECT * FROM notes WHERE labels != ''")
    suspend fun withLabels(): List<Note>

    @Query("SELECT photos FROM notes WHERE photos != ''")
    suspend fun allPhotos(): List<String>

    @Query("UPDATE notes SET deletedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    @Query("UPDATE notes SET deletedAt = 0, reminderAt = :reminderAt, snoozeAt = 0 WHERE id = :id")
    suspend fun restore(id: Long, reminderAt: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM notes WHERE deletedAt != 0 AND deletedAt < :before")
    suspend fun purgeTrash(before: Long)
}

@Database(
    entities = [Note::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2),
        AutoMigration(from = 2, to = 3),
        AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5),
        AutoMigration(from = 5, to = 6),
    ],
)
abstract class NoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}
