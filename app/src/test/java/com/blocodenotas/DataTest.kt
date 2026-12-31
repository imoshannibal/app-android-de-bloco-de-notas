package com.blocodenotas

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.data.Backup
import com.blocodenotas.data.CheckItem
import com.blocodenotas.data.InvalidBackupException
import com.blocodenotas.data.Note
import com.blocodenotas.data.NoteDatabase
import com.blocodenotas.data.parseChecklist
import com.blocodenotas.data.toBody
import com.blocodenotas.data.toggleChecklist
import com.blocodenotas.data.withText
import com.blocodenotas.ui.exportTo
import com.blocodenotas.ui.importFrom
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "pt-rBR")
class DataTest {
    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val repository = app.repository
    private val now = System.currentTimeMillis()
    private val hour = 3_600_000L
    private fun notes() = runBlocking { repository.notes.first() }
    private fun trash() = runBlocking { repository.trash.first() }

    @Test
    fun atualizarDaVersao1PreservaAsNotas() {
        val file = app.getDatabasePath("antigo.db").apply { parentFile!!.mkdirs() }
        // Recria o banco exatamente como a versão 1 publicada o criava.
        val schema = JSONObject(File("schemas/com.blocodenotas.data.NoteDatabase/1.json").readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(schema.getJSONArray("entities").getJSONObject(0).getString("createSql").replace("\${TABLE_NAME}", "notes"))
            val setup = schema.getJSONArray("setupQueries")
            repeat(setup.length()) { db.execSQL(setup.getString(it)) }
            db.execSQL("INSERT INTO notes (id, title, body, color, pinned, updatedAt) VALUES (5, 'Antiga', 'texto', 2, 1, 123)")
            db.version = 1
        }
        val database = Room.databaseBuilder(app, NoteDatabase::class.java, "antigo.db").build()
        val migrated = runBlocking { database.noteDao().observeAll().first() }
        database.close()
        assertEquals(listOf(Note(5, "Antiga", "texto", 2, true, 123)), migrated)
    }

    @Test
    fun lixeiraRestauraEApagaAntigas() = runBlocking {
        val id = repository.save(Note(title = "Um", body = "a", reminderAt = now - hour))
        val note = repository.get(id)!!
        repository.delete(note)
        assertTrue(notes().isEmpty())
        assertNull(repository.get(id))
        repository.purgeOldTrash()
        assertEquals(1, trash().size)

        repository.restore(trash().single())
        assertEquals("lembrete vencido não volta", 0L, notes().single().reminderAt)

        repository.save(Note(title = "Velha", deletedAt = now - 31 * 24 * hour))
        repository.purgeOldTrash()
        assertTrue(trash().isEmpty())
        assertEquals("Um", notes().single().title)
    }

    @Test
    fun exportarEImportarDevolveTudoSemDuplicar() = runBlocking {
        val original = listOf(
            Note(title = "Ação \"x\"", body = "linha 1\nlinha 2 ☕", color = 3, pinned = true, updatedAt = 10),
            Note(body = "Dia bom", diaryDay = 20_000, mood = 2, color = 2, updatedAt = 5),
            Note(title = "Compras", body = "[x] Pão\n[ ] Café", checklist = true, updatedAt = 20, reminderAt = now + hour),
        )
        original.forEach { repository.save(it) }
        val file = File(app.cacheDir, "backup.json")
        assertEquals("3 notas exportadas.", app.exportTo(Uri.fromFile(file)))

        repository.deleteForever(notes().first { it.title == "Compras" }.id)
        assertEquals("1 nota importada. 2 já existiam.", app.importFrom(Uri.fromFile(file)))
        assertEquals(original.toSet(), repository.everything().map { it.copy(id = 0) }.toSet())
        assertEquals("o diário não se mistura às notas", 2, notes().size)
    }

    @Test
    fun arquivoInvalidoNaoImportaNada() = runBlocking {
        listOf("", "não é json", "{}", "[1]",
            """{"formato":"bloco-de-notas","versao":1,"notas":[{"titulo":"","texto":"a","diario":"ontem"}]}""",
            """{"formato":"outro","versao":1,"notas":[]}""").forEach { json ->
            assertThrows(InvalidBackupException::class.java) { Backup.read(json) }
        }
        val file = File(app.cacheDir, "foto.jpg").apply { writeBytes(byteArrayOf(-1, 0, 5)) }
        assertEquals("Este arquivo não é um backup do Bloco de Notas.", app.importFrom(Uri.fromFile(file)))
        assertEquals("Não foi possível ler o arquivo.", app.importFrom(Uri.fromFile(File(app.cacheDir, "nada"))))
    }

    @Test
    fun checklistIdaEVolta() {
        val list = Note(body = "Pão\n\nCafé").toggleChecklist()
        assertEquals(listOf(CheckItem("Pão"), CheckItem("Café")), parseChecklist(list.body))
        assertEquals("☐ Pão\n☐ Café", list.plainBody)
        assertEquals("Pão\nCafé", list.toggleChecklist().body)
        assertTrue(Note().toggleChecklist().isBlank)

        val split = listOf(CheckItem("Pão e café", true), CheckItem("x")).withText(0, "Pão\n e café")
        assertEquals(listOf(CheckItem("Pão", true), CheckItem(" e café"), CheckItem("x")), split)
        assertEquals(split, parseChecklist(split.toBody()))
    }

    @Test
    fun lembreteVencidoNotificaUmaVezEAgendaOProximo() = runBlocking {
        val due = repository.save(Note(title = "Remédio", body = "Tomar às 8h", reminderAt = now - 1))
        repository.save(Note(title = "Depois", body = "b", reminderAt = now + 2 * hour))
        repository.save(Note(title = "Antes", body = "c", reminderAt = now + hour))
        app.reminders.sync()
        val manager = shadowOf(app.getSystemService(NotificationManager::class.java))
        val shown = manager.getNotification(due.toInt())
        assertEquals("Remédio", shown.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(0L, repository.get(due)!!.reminderAt)
        fun alarms() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(listOf(now + hour), alarms().map { it.triggerAtMs })

        app.reminders.sync()
        assertEquals(1, manager.size())
        notes().forEach { repository.delete(it) }
        app.reminders.sync()
        assertTrue("excluir a nota cancela o aviso", alarms().isEmpty())
    }

    @Test
    fun lembreteComAppBloqueadoNaoRevelaANota() = runBlocking {
        app.lock.setEnabled(true)
        val id = repository.save(Note(title = "Segredo", body = "abc", reminderAt = now - 1))
        app.reminders.sync()
        val extras = shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(id.toInt()).extras
        assertFalse(extras.keySet().any { key ->
            @Suppress("DEPRECATION") extras.get(key).toString().contains("Segredo")
        })
    }
}
