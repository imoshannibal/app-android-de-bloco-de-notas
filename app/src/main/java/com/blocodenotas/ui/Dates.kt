package com.blocodenotas.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.Repeat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// O app só existe em português; as datas acompanham, seja qual for o idioma do aparelho.
internal val portuguese = Locale.forLanguageTag("pt-BR")
private val sameYear = DateTimeFormatter.ofPattern("d 'de' MMM", portuguese)
private val otherYear = DateTimeFormatter.ofPattern("d 'de' MMM 'de' yyyy", portuguese)
private val time = DateTimeFormatter.ofPattern("HH:mm", portuguese)

/** "3 de mar. de 2026". */
fun fullDate(millis: Long): String = otherYear.format(local(millis))

private fun local(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())

/** "Hoje", "Ontem", "Amanhã", "3 de mar." ou "3 de mar. de 2024". */
@Composable
fun dayLabel(millis: Long): String {
    val day = local(millis).toLocalDate()
    val today = LocalDate.now()
    return when {
        day == today -> stringResource(R.string.today)
        day == today.minusDays(1) -> stringResource(R.string.yesterday)
        day == today.plusDays(1) -> stringResource(R.string.tomorrow)
        day.year == today.year -> sameYear.format(day)
        else -> otherYear.format(day)
    }
}

/** "14:05". */
fun timeLabel(millis: Long): String = time.format(local(millis))

/** "Hoje, 09:00 · Todo dia". */
@Composable
fun reminderLabel(note: Note): String {
    val repeat = Repeat.of(note.repeatMode)
    return momentLabel(note.reminderAt) + if (repeat == Repeat.NEVER) "" else " · " + stringResource(repeat.label)
}

@Composable
fun momentLabel(millis: Long): String =
    stringResource(R.string.edited_at, dayLabel(millis), time.format(local(millis)))
