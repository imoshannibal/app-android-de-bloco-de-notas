package com.blocodenotas.ui

import androidx.annotation.StringRes
import com.blocodenotas.R
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Humor do dia. O número é gravado no banco, e [color] (índice em NoteColors)
 * pinta a página e o dia no calendário.
 */
enum class Mood(val id: Int, val emoji: String, @param:StringRes val label: Int, val color: Int) {
    GREAT(1, "😄", R.string.mood_great, 1),
    GOOD(2, "🙂", R.string.mood_good, 2),
    OKAY(3, "😐", R.string.mood_okay, 3),
    BAD(4, "😕", R.string.mood_bad, 5),
    AWFUL(5, "😢", R.string.mood_awful, 4);

    companion object {
        fun of(id: Int): Mood? = entries.firstOrNull { it.id == id }
    }
}

private val long = DateTimeFormatter.ofPattern("EEEE, d 'de' MMMM 'de' yyyy", portuguese)
private val heading = DateTimeFormatter.ofPattern("d 'de' MMMM", portuguese)
private val weekday = DateTimeFormatter.ofPattern("EEEE", portuguese)
private val shortWeekday = DateTimeFormatter.ofPattern("EEE", portuguese)
internal val monthYear = DateTimeFormatter.ofPattern("MMMM 'de' yyyy", portuguese)

internal fun String.capitalized() = replaceFirstChar { it.titlecase(portuguese) }

/** "Quinta-feira, 31 de dezembro de 2026". */
fun diaryDate(epochDay: Long): String = long.format(LocalDate.ofEpochDay(epochDay)).capitalized()

/** "31 de dezembro". */
fun diaryHeading(epochDay: Long): String = heading.format(LocalDate.ofEpochDay(epochDay))

/** "Quinta-feira", com o ano quando não é o atual. */
fun diarySubheading(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).let {
        weekday.format(it).capitalized() + if (it.year == LocalDate.now().year) "" else ", ${it.year}"
    }

/** "qui". */
fun diaryWeekday(epochDay: Long): String = shortWeekday.format(LocalDate.ofEpochDay(epochDay)).trimEnd('.')

private val monthShort = DateTimeFormatter.ofPattern("MMM", portuguese)

/** "nov/26". */
fun diaryMonth(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).let { monthShort.format(it).trimEnd('.') + "/%02d".format(it.year % 100) }
