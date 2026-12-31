package com.blocodenotas

import android.app.Application
import androidx.room.Room
import com.blocodenotas.data.NoteDatabase
import com.blocodenotas.data.NoteRepository
import com.blocodenotas.widget.updateWidgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class NotesApp : Application() {
    val repository: NoteRepository by lazy {
        val database = Room.databaseBuilder(this, NoteDatabase::class.java, "notes.db").build()
        NoteRepository(database.noteDao(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }

    override fun onCreate() {
        super.onCreate()
        // Qualquer mudança nas notas chega aos widgets, com uma pausa para agrupar edições seguidas.
        repository.scope.launch {
            repository.notes.collectLatest {
                delay(300)
                updateWidgets(this@NotesApp, repository)
            }
        }
    }
}
