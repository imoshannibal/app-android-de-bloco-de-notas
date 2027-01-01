package com.blocodenotas.data

import androidx.annotation.StringRes
import com.blocodenotas.R
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** Repetição de um lembrete; o número é gravado no banco. */
enum class Repeat(val id: Int, @param:StringRes val label: Int) {
    NEVER(0, R.string.repeat_never),
    DAILY(1, R.string.repeat_daily),
    WEEKLY(2, R.string.repeat_weekly),
    MONTHLY(3, R.string.repeat_monthly);

    companion object {
        fun of(id: Int): Repeat = entries.firstOrNull { it.id == id } ?: NEVER
    }
}

/** Próxima vez que o lembrete toca depois de [now], ou 0 se ele não volta a tocar. */
fun Note.reminderAfter(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
    if (reminderAt == 0L || reminderAt > now) return reminderAt
    val first = Instant.ofEpochMilli(reminderAt).atZone(zone)
    val step: (Long) -> ZonedDateTime = when (Repeat.of(repeatMode)) {
        Repeat.NEVER -> return 0L
        Repeat.DAILY -> first::plusDays
        Repeat.WEEKLY -> first::plusWeeks
        // Dia 31 vira o último dia nos meses curtos e volta a ser 31 nos outros.
        Repeat.MONTHLY -> { n ->
            val month = YearMonth.from(first).plusMonths(n)
            first.with(month.atDay((if (repeatDay == 0) first.dayOfMonth else repeatDay).coerceIn(1, month.lengthOfMonth())))
        }
    }
    return generateSequence(1L) { it + 1 }.map { step(it).toInstant().toEpochMilli() }.first { it > now }
}
