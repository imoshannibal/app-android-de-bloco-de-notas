package com.blocodenotas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import com.blocodenotas.MainActivity
import com.blocodenotas.NotesApp

/** Redesenha todos os widgets que estão na tela inicial. */
suspend fun updateWidgets(app: NotesApp) {
    val manager = AppWidgetManager.getInstance(app) ?: return
    fun ids(provider: Class<out AppWidgetProvider>) =
        manager.getAppWidgetIds(ComponentName(app, provider)) ?: intArrayOf()

    val lists = ids(ListWidget::class.java)
    if (lists.isNotEmpty()) ListWidget.update(app, manager, lists)
    ids(NoteWidget::class.java).forEach { NoteWidget.update(app, manager, it) }
}

internal fun openNote(context: Context, id: Long): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    MainActivity.intent(context).setData(MainActivity.noteUri(id)),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
