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

    @Query("SELECT * FROM notes WHERE deletedAt = 0 AND reminderAt != 0 ORDER BY reminderAt")
    suspend fun withReminder(): List<Note>

    /** Devolve o id gerado ao inserir, ou -1 ao atualizar. */
    @Upsert
    suspend fun upsert(note: Note): Long

    @Insert
    suspend fun insertAll(notes: List<Note>)

    @Query("UPDATE notes SET pinned = :pinned WHERE id = :id")
    suspend fun setPinned(id: Long, pinned: Boolean)

    /** Só limpa se o lembrete ainda for o mesmo que foi entregue. */
    @Query("UPDATE notes SET reminderAt = 0 WHERE id = :id AND reminderAt = :reminderAt")
    suspend fun clearReminder(id: Long, reminderAt: Long)

    @Query("UPDATE notes SET reminderAt = :at, alarm = 1 WHERE id = :id AND deletedAt = 0")
    suspend fun setAlarm(id: Long, at: Long)

    @Query("UPDATE notes SET deletedAt = :now WHERE id = :id")
    suspend fun moveToTrash(id: Long, now: Long)

    /** Um lembrete que venceu enquanto a nota estava na lixeira não deve tocar atrasado. */
    @Query(
        "UPDATE notes SET deletedAt = 0, " +
            "reminderAt = CASE WHEN reminderAt > :now THEN reminderAt ELSE 0 END WHERE id = :id",
    )
    suspend fun restore(id: Long, now: Long)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM notes WHERE deletedAt != 0 AND deletedAt < :before")
    suspend fun purgeTrash(before: Long)
}

@Database(
    entities = [Note::class],
    version = 4,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class NoteDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}
