package com.blocodenotas

import android.app.Application
import androidx.room.Room
import com.blocodenotas.data.NoteDatabase
import com.blocodenotas.data.NoteRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class NotesApp : Application() {
    val repository: NoteRepository by lazy {
        val database = Room.databaseBuilder(this, NoteDatabase::class.java, "notes.db").build()
        NoteRepository(database.noteDao(), CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
    }
}
