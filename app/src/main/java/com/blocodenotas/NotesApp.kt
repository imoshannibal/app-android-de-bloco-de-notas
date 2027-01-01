package com.blocodenotas

import android.app.Application
import androidx.room.Room
import com.blocodenotas.backup.AutoBackup
import com.blocodenotas.data.NoteDatabase
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.lock.AppLock
import com.blocodenotas.photo.PhotoStore
import com.blocodenotas.reminder.DiaryReminder
import com.blocodenotas.reminder.Reminders
import com.blocodenotas.ui.TextDefaults
import com.blocodenotas.widget.updateWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class NotesApp : Application() {
    val repository: NoteRepository by lazy {
        val database = Room.databaseBuilder(this, NoteDatabase::class.java, "notes.db").build()
        NoteRepository(database.noteDao(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    val lock: AppLock by lazy { AppLock(this) }
    val reminders: Reminders by lazy { Reminders(this, repository, lock, diaryReminder) }
    val diaryReminder: DiaryReminder by lazy { DiaryReminder(this) }
    val textDefaults: TextDefaults by lazy { TextDefaults(this) }
    val photos: PhotoStore by lazy { PhotoStore(this) }
    val autoBackup: AutoBackup by lazy { AutoBackup(this) }

    override fun onCreate() {
        super.onCreate()
        autoBackup.ensureScheduled()
        repository.scope.launch {
            repository.purgeOldTrash()
            val used = repository.usedPhotos()
            withContext(Dispatchers.IO) { photos.cleanUp(used) }
        }
        // Qualquer mudança chega aos lembretes e widgets, com uma pausa para agrupar edições seguidas.
        repository.scope.launch {
            combine(repository.notes, lock.enabled, diaryReminder.state) { _, _, _ -> }.collectLatest {
                delay(300)
                reminders.sync()
                updateWidgets(this@NotesApp)
            }
        }
    }
}
