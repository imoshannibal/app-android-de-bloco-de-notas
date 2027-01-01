package com.blocodenotas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.ui.NoteColor
import kotlinx.coroutines.launch

/** Widget que mostra uma única nota, escolhida em [NoteWidgetConfigActivity]. */
class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        updateAsync(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        updateAsync(context, manager, intArrayOf(id))

    override fun onDeleted(context: Context, ids: IntArray) {
        val editor = prefs(context).edit()
        ids.forEach { editor.remove(it.toString()) }
        editor.apply()
    }

    /** Após restaurar um backup, o sistema dá ids novos aos widgets. */
    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        val notes = oldIds.map { noteId(context, it) }
        val editor = prefs(context).edit()
        oldIds.forEach { editor.remove(it.toString()) }
        newIds.forEachIndexed { i, id -> notes[i]?.let { editor.putLong(id.toString(), it) } }
        editor.apply()
    }

    private fun updateAsync(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val repository = (context.applicationContext as NotesApp).repository
        // goAsync() só devolve null quando o receiver é chamado direto, fora de um broadcast.
        val pending: PendingResult? = goAsync()
        repository.scope.launch {
            try {
                ids.forEach { update(context, manager, it) }
            } finally {
                pending?.finish()
            }
        }
    }

    companion object {
        private fun prefs(context: Context) = context.getSharedPreferences("note_widgets", Context.MODE_PRIVATE)

        fun noteId(context: Context, widgetId: Int): Long? =
            prefs(context).getLong(widgetId.toString(), 0L).takeIf { it != 0L }

        fun setNoteId(context: Context, widgetId: Int, noteId: Long) =
            prefs(context).edit().putLong(widgetId.toString(), noteId).apply()

        suspend fun update(context: Context, manager: AppWidgetManager, widgetId: Int) {
            // Sem escolha ainda: a tela de configuração está aberta e desenhará o widget.
            val noteId = noteId(context, widgetId) ?: return
            val app = context.applicationContext as NotesApp
            if (app.lock.enabled.value) {
                manager.updateAppWidget(widgetId, lockedViews(context, noteId))
                return
            }
            val note = app.repository.get(noteId)
            val options = manager.getAppWidgetOptions(widgetId)
            fun views(heightOption: String) = views(context, widgetId, note, options.getInt(heightOption))
            // Convenção do Android: MIN_HEIGHT é a altura deitado; MAX_HEIGHT, em pé.
            val landscape = views(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
            val portrait = views(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
            manager.updateAppWidget(widgetId, RemoteViews(landscape, portrait))
        }

        private fun lockedViews(context: Context, noteId: Long) =
            RemoteViews(context.packageName, R.layout.widget_note).apply {
                setTextViewText(R.id.widget_note_title, context.getString(R.string.notes_locked))
                setTextViewText(R.id.widget_note_body, context.getString(R.string.widget_locked))
                setOnClickPendingIntent(android.R.id.background, openNote(context, noteId))
            }

        fun views(context: Context, widgetId: Int, note: Note?, heightDp: Int): RemoteViews =
            RemoteViews(context.packageName, R.layout.widget_note).apply {
                if (note == null) {
                    setTextViewText(R.id.widget_note_title, context.getString(R.string.widget_note_deleted))
                    setTextViewText(R.id.widget_note_body, context.getString(R.string.widget_note_missing))
                    setOnClickPendingIntent(android.R.id.background, chooseAnother(context, widgetId))
                    return@apply
                }
                val lines = bodyLines(heightDp, note.title.trim(), context.resources.configuration.fontScale)
                setInt(android.R.id.background, "setBackgroundResource", NoteColor.of(note.color).widgetBackground)
                if (note.title.isBlank()) {
                    setViewVisibility(R.id.widget_note_title, View.GONE)
                } else {
                    setTextViewText(R.id.widget_note_title, note.title.trim())
                }
                setTextViewText(R.id.widget_note_body, if (note.title.isBlank()) note.headline else note.plainBody)
                setInt(R.id.widget_note_body, "setMaxLines", lines)
                setOnClickPendingIntent(android.R.id.background, openNote(context, note.id))
            }

        /** Quantas linhas inteiras cabem, para o texto terminar em "…" e não cortado ao meio. */
        private fun bodyLines(heightDp: Int, title: String, fontScale: Float): Int {
            if (heightDp == 0) return 6
            // Título longo pode quebrar em duas linhas no widget estreito: reserva o espaço.
            val titleLines = if (title.length > 14) 2 else if (title.isEmpty()) 0 else 1
            val available = heightDp - PADDING_DP - titleLines * TITLE_LINE_SP * fontScale
            return (available / (BODY_LINE_SP * fontScale)).toInt().coerceAtLeast(1)
        }

        /** Margens de 16 dp e 6 dp entre título e texto. */
        private const val PADDING_DP = 38
        private const val TITLE_LINE_SP = 22
        private const val BODY_LINE_SP = 18

        private fun chooseAnother(context: Context, widgetId: Int) = PendingIntent.getActivity(
            context,
            widgetId,
            Intent(context, NoteWidgetConfigActivity::class.java)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
