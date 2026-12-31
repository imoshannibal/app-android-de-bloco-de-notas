package com.blocodenotas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import com.blocodenotas.MainActivity
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.ui.NoteColor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

/** Widget com a lista de notas e um botão para criar outra. */
class ListWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        update(context, manager, ids)

    companion object {
        fun update(context: Context, manager: AppWidgetManager, ids: IntArray) {
            manager.updateAppWidget(ids, views(context))
            manager.notifyAppWidgetViewDataChanged(ids, R.id.widget_list)
        }

        fun views(context: Context) = RemoteViews(context.packageName, R.layout.widget_list).apply {
            setRemoteAdapter(R.id.widget_list, Intent(context, ListWidgetService::class.java))
            setEmptyView(R.id.widget_list, R.id.widget_empty)
            // Bloqueado, o adaptador não devolve notas e este texto aparece no lugar delas.
            val locked = (context.applicationContext as NotesApp).lock.enabled.value
            setTextViewText(R.id.widget_empty, context.getString(if (locked) R.string.notes_locked else R.string.empty_title))
            setOnClickPendingIntent(R.id.widget_empty, openApp(context))
            setOnClickPendingIntent(R.id.widget_title, openApp(context))
            setOnClickPendingIntent(R.id.widget_add, openNote(context, 0L))
            setPendingIntentTemplate(R.id.widget_list, itemTemplate(context))
        }

        private fun openApp(context: Context) = PendingIntent.getActivity(
            context, 0, MainActivity.intent(context), PendingIntent.FLAG_IMMUTABLE,
        )

        /** Cada item completa este modelo com a URI da nota; por isso ele precisa ser mutável. */
        private fun itemTemplate(context: Context): PendingIntent {
            val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            return PendingIntent.getActivity(context, 1, MainActivity.intent(context), mutable)
        }
    }
}

class ListWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory = ListWidgetFactory(applicationContext)
}

class ListWidgetFactory(private val context: Context) : RemoteViewsService.RemoteViewsFactory {
    private var notes = emptyList<Note>()

    override fun onCreate() = Unit

    /** O sistema chama fora da thread principal, então pode bloquear. */
    override fun onDataSetChanged() {
        val app = context.applicationContext as NotesApp
        notes = if (app.lock.enabled.value) emptyList()
        else runBlocking { app.repository.notes.first() }.filterNot { it.isBlank }
    }

    override fun getViewAt(position: Int): RemoteViews? {
        val note = notes.getOrNull(position) ?: return null
        return RemoteViews(context.packageName, R.layout.widget_list_item).apply {
            setInt(R.id.widget_item, "setBackgroundResource", NoteColor.of(note.color).widgetBackground)
            setTextViewText(R.id.widget_item_title, note.headline)
            setTextViewText(R.id.widget_item_body, note.excerpt)
            setViewVisibility(R.id.widget_item_body, if (note.excerpt.isEmpty()) View.GONE else View.VISIBLE)
            setOnClickFillInIntent(R.id.widget_item, Intent().setData(MainActivity.noteUri(note.id)))
        }
    }

    override fun getCount() = notes.size
    override fun getItemId(position: Int) = notes.getOrNull(position)?.id ?: -1L
    override fun hasStableIds() = true
    override fun getViewTypeCount() = 1
    override fun getLoadingView(): RemoteViews? = null
    override fun onDestroy() = Unit
}
