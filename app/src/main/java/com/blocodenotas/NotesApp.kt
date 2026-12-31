package com.blocodenotas

import android.app.Application
import androidx.room.Room
import com.blocodenotas.data.NoteDatabase
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.lock.AppLock
import com.blocodenotas.reminder.Reminders
import com.blocodenotas.widget.updateWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class NotesApp : Application() {
    val repository: NoteRepository by lazy {
        val database = Room.databaseBuilder(this, NoteDatabase::class.java, "notes.db").build()
        NoteRepository(database.noteDao(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
    val lock: AppLock by lazy { AppLock(this) }
    val reminders: Reminders by lazy { Reminders(this, repository, lock) }

    override fun onCreate() {
        super.onCreate()
        repository.scope.launch { repository.purgeOldTrash() }
        // Qualquer mudança chega aos lembretes e widgets, com uma pausa para agrupar edições seguidas.
        repository.scope.launch {
            combine(repository.notes, lock.enabled) { _, _ -> }.collectLatest {
                delay(300)
                reminders.sync()
                updateWidgets(this@NotesApp)
            }
        }
    }
}
