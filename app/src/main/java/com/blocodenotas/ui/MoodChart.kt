package com.blocodenotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.blocodenotas.R
import com.blocodenotas.data.Note

/** Quantos dias do mês tiveram cada humor. Uma cor só: quem identifica a barra é o emoji e o nome. */
@Composable
fun MoodChart(entries: List<Note>) {
    // Um backup pode trazer duas páginas do mesmo dia: vale a mais recente, como no calendário.
    val moods = entries.asReversed().associateBy { it.diaryDay }.values.mapNotNull { Mood.of(it.mood) }
    if (moods.isEmpty()) return
    val counts = Mood.entries.associateWith { mood -> moods.count { it == mood } }
    val most = counts.values.max()
    val top = counts.filterValues { it == most }.keys
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(20.dp)) {
            Text(
                stringResource(R.string.mood_of_month),
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.titleMedium,
            )
            val days = pluralStringResource(R.plurals.mood_days, moods.size, moods.size)
            Text(
                // Um empate não tem humor mais comum.
                if (top.size == 1) days + " · " + stringResource(R.string.mood_most, stringResource(top.single().label)) else days,
                modifier = Modifier.padding(top = 3.dp, bottom = 10.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            counts.forEach { (mood, count) ->
                val label = stringResource(mood.label)
                val description = label + ": " + pluralStringResource(R.plurals.days, count, count)
                Row(
                    Modifier.fillMaxWidth().height(32.dp).clearAndSetSemantics { contentDescription = description },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(mood.emoji, fontSize = 18.sp)
                    Text(label, Modifier.width(72.dp).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                    Box(Modifier.weight(1f)) {
                        if (count > 0) {
                            Box(
                                Modifier
                                    .fillMaxWidth(count.toFloat() / most)
                                    .height(14.dp)
                                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(topEnd = 4.dp, bottomEnd = 4.dp)),
                            )
                        }
                    }
                    Text(
                        count.toString(),
                        Modifier.widthIn(min = 32.dp),
                        style = MaterialTheme.typography.labelLarge,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}
