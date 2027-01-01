package com.blocodenotas.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.blocodenotas.MainActivity
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Backup
import com.blocodenotas.ui.fileOperation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Pasta onde as cópias ficam. */
interface BackupFolder {
    fun create(name: String, write: (OutputStream) -> Unit)
    fun names(): List<String>
    fun delete(name: String)
}

/** Cópia de segurança periódica em uma pasta escolhida pela pessoa. */
class AutoBackup(
    private val app: NotesApp,
    private val openFolder: (Uri) -> BackupFolder = { TreeFolder(app.contentResolver, it) },
) {
    /** @property folder null quando a cópia automática está desligada. */
    data class State(val folder: String?, val days: Int, val lastAt: Long, val failed: Boolean)

    private val prefs = app.getSharedPreferences("auto_backup", Context.MODE_PRIVATE)
    private val jobs = app.getSystemService(JobScheduler::class.java)
    private val running = Mutex()

    private val _state = MutableStateFlow(
        State(prefs.getString("folder", null), prefs.getInt("days", 7), prefs.getLong("lastAt", 0), prefs.getBoolean("failed", false)),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    private fun update(new: State) {
        prefs.edit().putString("folder", new.folder).putInt("days", new.days)
            .putLong("lastAt", new.lastAt).putBoolean("failed", new.failed).apply()
        _state.value = new
    }

    suspend fun enable(folder: Uri) {
        val previous = state.value.folder
        app.contentResolver.takePersistableUriPermission(folder, PERMISSION)
        if (previous != null && previous != folder.toString()) release(previous)
        update(State(folder.toString(), state.value.days, 0, false))
        schedule()
        run(force = true)
    }

    fun disable() {
        val folder = state.value.folder ?: return
        release(folder)
        jobs.cancel(JOB_ID)
        update(state.value.copy(folder = null, failed = false))
    }

    /** A permissão pode já ter sido retirada nas configurações do Android. */
    private fun release(folder: String) {
        runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(folder), PERMISSION) }
    }

    fun setDays(days: Int) {
        update(state.value.copy(days = days))
        schedule()
    }

    /** Ao abrir o app: o sistema pode ter descartado o agendamento. */
    fun ensureScheduled() {
        if (state.value.folder != null && jobs.getPendingJob(JOB_ID) == null) schedule()
    }

    private fun schedule() {
        jobs.schedule(
            JobInfo.Builder(JOB_ID, ComponentName(app, BackupJob::class.java))
                .setPeriodic(state.value.days * 86_400_000L)
                .setPersisted(true)
                .build(),
        )
    }

    /** @param force grava mesmo que nada tenha mudado desde a última cópia. */
    suspend fun run(force: Boolean = false) = running.withLock {
        val folder = state.value.folder ?: return@withLock
        val notes = app.repository.everything().filterNot { it.isBlank }
        // Um app vazio não deve empurrar para fora as cópias que têm notas.
        if (notes.isEmpty()) return@withLock
        val saved = withContext(Dispatchers.IO) {
            val digest = MessageDigest.getInstance("SHA-256").digest(Backup.write(notes).toByteArray())
                .joinToString("") { "%02x".format(it) }
            if (!force && digest == prefs.getString("digest", null) && !state.value.failed) return@withContext true
            fileOperation {
                val target = openFolder(Uri.parse(folder))
                target.create(PREFIX + LocalDateTime.now().format(stamp) + ".zip") {
                    BackupFile.write(notes, app.photos::file, it)
                }
                // A cópia nova já está salva; não conseguir apagar uma antiga não é uma falha.
                runCatching {
                    target.names().filter { it.startsWith(PREFIX) }.sortedDescending().drop(KEEP).forEach(target::delete)
                }
                prefs.edit().putString("digest", digest).apply()
            } != null
        }
        // A pessoa pode ter desligado ou trocado de pasta enquanto gravava.
        if (state.value.folder != folder) return@withLock
        if (saved) update(state.value.copy(lastAt = System.currentTimeMillis(), failed = false))
        else {
            update(state.value.copy(failed = true))
            notifyFailure()
        }
    }

    /** Uma cópia que falha em silêncio só seria descoberta tarde demais. */
    private fun notifyFailure() {
        val manager = app.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel("backup", app.getString(R.string.backup), NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.notify(
            Int.MAX_VALUE - 1,
            Notification.Builder(app, "backup")
                .setSmallIcon(R.drawable.ic_notification)
                .setColor(app.getColor(R.color.widget_accent))
                .setContentTitle(app.getString(R.string.auto_backup_failed_title))
                .setContentText(app.getString(R.string.auto_backup_failed))
                .setContentIntent(PendingIntent.getActivity(app, 0, MainActivity.intent(app), PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        const val PERMISSION = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        const val PREFIX = "bloco-de-notas-auto-"
        const val KEEP = 5
        private const val JOB_ID = 1
        // Em ordem alfabética, os nomes também ficam em ordem de data.
        private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")
    }
}

class BackupJob : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val app = application as NotesApp
        app.repository.scope.launch {
            app.autoBackup.run()
            jobFinished(params, false)
        }
        return true
    }

    /** Interrompido pelo sistema: tenta de novo mais tarde. */
    override fun onStopJob(params: JobParameters) = true
}

/** Pasta do seletor do Android ("Storage Access Framework"). */
private class TreeFolder(private val resolver: ContentResolver, private val tree: Uri) : BackupFolder {
    private val rootId = DocumentsContract.getTreeDocumentId(tree)

    override fun create(name: String, write: (OutputStream) -> Unit) {
        val root = DocumentsContract.buildDocumentUriUsingTree(tree, rootId)
        val file = DocumentsContract.createDocument(resolver, root, "application/zip", name) ?: throw IOException()
        try {
            (resolver.openOutputStream(file) ?: throw IOException()).use(write)
        } catch (e: Exception) {
            // Não deixa uma cópia pela metade parecendo boa.
            runCatching { DocumentsContract.deleteDocument(resolver, file) }
            throw e
        }
    }

    private fun children(): Map<String, String> {
        val uri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, rootId)
        val columns = arrayOf(Document.COLUMN_DISPLAY_NAME, Document.COLUMN_DOCUMENT_ID)
        return resolver.query(uri, columns, null, null, null)?.use { cursor ->
            buildMap { while (cursor.moveToNext()) put(cursor.getString(0), cursor.getString(1)) }
        }.orEmpty()
    }

    override fun names() = children().keys.toList()

    override fun delete(name: String) {
        val id = children()[name] ?: return
        DocumentsContract.deleteDocument(resolver, DocumentsContract.buildDocumentUriUsingTree(tree, id))
    }
}
