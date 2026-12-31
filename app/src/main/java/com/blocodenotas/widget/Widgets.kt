package com.blocodenotas.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import com.blocodenotas.MainActivity
import com.blocodenotas.R
import com.blocodenotas.data.NoteRepository

/** Redesenha todos os widgets que estão na tela inicial. */
suspend fun updateWidgets(context: Context, repository: NoteRepository) {
    val manager = AppWidgetManager.getInstance(context) ?: return
    fun ids(provider: Class<out AppWidgetProvider>) =
        manager.getAppWidgetIds(ComponentName(context, provider)) ?: intArrayOf()

    val lists = ids(ListWidget::class.java)
    if (lists.isNotEmpty()) manager.notifyAppWidgetViewDataChanged(lists, R.id.widget_list)
    ids(NoteWidget::class.java).forEach { NoteWidget.update(context, manager, it, repository) }
}

internal fun openNote(context: Context, id: Long): PendingIntent = PendingIntent.getActivity(
    context,
    0,
    MainActivity.intent(context).setData(MainActivity.noteUri(id)),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
