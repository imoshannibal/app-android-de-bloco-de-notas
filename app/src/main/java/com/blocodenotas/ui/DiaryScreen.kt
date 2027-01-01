package com.blocodenotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Create
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.search
import java.time.LocalDate
import java.time.YearMonth

/** @param onOpen recebe o id da página (0 = nova) e o dia dela. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiaryScreen(onOpen: (Long, Long) -> Unit, menu: @Composable () -> Unit, bottomBar: @Composable () -> Unit) {
    val repository = (LocalContext.current.applicationContext as NotesApp).repository
    val loaded by repository.diary.collectAsStateWithLifecycle(null)
    val snackbar = remember { SnackbarHostState() }
    DeletedSnackbar(repository, snackbar)

    val today = LocalDate.now()
    var shownMonth by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    val month = YearMonth.parse(shownMonth)
    val entries = loaded.orEmpty()
    // Uma página por dia; se um backup trouxer outra do mesmo dia, o calendário abre a mais recente.
    val byDay = remember(entries) { entries.asReversed().associateBy { it.diaryDay } }
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    val searching = query.isNotBlank()
    // A data e o humor também contam: "praia novembro", "ótimo".
    val found = remember(entries, query) {
        if (!searching) emptyList()
        else entries.search(query) { diaryDate(it.diaryDay) + " " + Mood.of(it.mood)?.let { m -> context.getString(m.label) }.orEmpty() }
    }
    val open = { day: Long -> onOpen(byDay[day]?.id ?: 0L, day) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            stringResource(R.string.diary),
                            modifier = Modifier.semantics { heading() },
                            style = MaterialTheme.typography.headlineLarge,
                        )
                        if (byDay.isNotEmpty()) {
                            Text(
                                pluralStringResource(R.plurals.diary_days, byDay.size, byDay.size),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = { menu() },
                expandedHeight = 88.dp,
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            // Espera carregar, para não criar outra página de hoje por engano.
            if (loaded != null) {
                ExtendedFloatingActionButton(
                    text = { Text(stringResource(R.string.write_today)) },
                    icon = { Icon(Icons.Default.Create, stringResource(R.string.write_today)) },
                    onClick = { open(today.toEpochDay()) },
                    shape = MaterialTheme.shapes.medium,
                )
            }
        },
    ) { padding ->
        if (loaded == null) return@Scaffold
        val ofMonth = entries.filter { YearMonth.from(LocalDate.ofEpochDay(it.diaryDay)) == month }
        Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
            SearchField(
                hint = stringResource(R.string.search_diary_hint),
                query = query,
                onQueryChange = { query = it },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    top = 10.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 96.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (searching) {
                    if (found.isEmpty()) item(key = "nothing") { Hint(stringResource(R.string.no_results, query.trim())) }
                    items(found, key = { it.id }) { entry ->
                        DiaryCard(entry, onClick = { onOpen(entry.id, entry.diaryDay) }, Modifier.animateItem(), showMonth = true)
                    }
                    return@LazyColumn
                }
                item(key = "calendar") {
                    Calendar(month, today, byDay, onMonth = { shownMonth = it.toString() }, onDay = open)
                }
                if (ofMonth.any { it.mood != 0 }) item(key = "mood") { MoodChart(ofMonth) }
            if (ofMonth.isEmpty()) {
                    item(key = "empty") { Hint(stringResource(R.string.diary_empty)) }
                }
                items(ofMonth, key = { it.id }) { entry ->
                    DiaryCard(entry, onClick = { onOpen(entry.id, entry.diaryDay) }, Modifier.animateItem())
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(
        text,
        modifier = Modifier.fillMaxWidth().padding(24.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Calendar(
    month: YearMonth,
    today: LocalDate,
    entries: Map<Long, Note>,
    onMonth: (YearMonth) -> Unit,
    onDay: (Long) -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 10.dp, top = 6.dp, end = 10.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    monthYear.format(month).capitalized(),
                    modifier = Modifier.weight(1f).padding(start = 10.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleMedium,
                )
                IconButton(onClick = { onMonth(month.minusMonths(1)) }) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.previous_month))
                }
                IconButton(onClick = { onMonth(month.plusMonths(1)) }, enabled = month < YearMonth.from(today)) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month))
                }
            }
            // As iniciais se repetem (S, S, Q, Q) e só atrapalhariam no leitor de tela.
            Row(Modifier.clearAndSetSemantics {}) {
                "DSTQQSS".forEach { initial ->
                    Text(
                        initial.toString(),
                        modifier = Modifier.weight(1f).padding(vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            // A semana começa no domingo, que o java.time numera como 7.
            val offset = month.atDay(1).dayOfWeek.value % 7
            val weeks = (offset + month.lengthOfMonth() + 6) / 7
            repeat(weeks) { week ->
                Row {
                    repeat(7) { column ->
                        val day = week * 7 + column - offset + 1
                        Box(Modifier.weight(1f).height(44.dp), contentAlignment = Alignment.Center) {
                            if (day in 1..month.lengthOfMonth()) {
                                val date = month.atDay(day)
                                Day(date, today, entries[date.toEpochDay()], onClick = { onDay(date.toEpochDay()) })
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(date: LocalDate, today: LocalDate, entry: Note?, onClick: () -> Unit) {
    val description = diaryDate(date.toEpochDay()) +
        if (entry != null) ", " + stringResource(R.string.has_entry) else ""
    val fill = when {
        entry == null -> Color.Transparent
        entry.color == 0 -> MaterialTheme.colorScheme.surfaceContainerHighest
        else -> noteColor(entry.color)
    }
    val content = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(fill)
            .then(if (date == today) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            .clickable(enabled = date <= today, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            modifier = Modifier.clearAndSetSemantics {},
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (entry != null || date == today) FontWeight.SemiBold else null,
            color = if (date > today) content.copy(alpha = 0.38f) else content,
        )
    }
}

@Composable
private fun DiaryCard(entry: Note, onClick: () -> Unit, modifier: Modifier, showMonth: Boolean = false) {
    val content = MaterialTheme.colorScheme.onSurface
    val mood = Mood.of(entry.mood)
    Surface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = noteColor(entry.color),
        contentColor = content,
    ) {
        Column {
            val photos = entry.photoNames
            if (photos.isNotEmpty()) PhotoCover(photos)
            Row(Modifier.padding(16.dp)) {
                Column(Modifier.width(48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        LocalDate.ofEpochDay(entry.diaryDay).dayOfMonth.toString(),
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        if (showMonth) diaryMonth(entry.diaryDay) else diaryWeekday(entry.diaryDay),
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.Center,
                        color = content.copy(alpha = SECONDARY_ALPHA),
                    )
                }
                Text(
                    if (entry.plainBody.isEmpty()) AnnotatedString(mood?.let { stringResource(it.label) }.orEmpty())
                    else entry.styledBody(textPalette()),
                    modifier = Modifier.weight(1f).padding(start = 12.dp, top = 6.dp, end = 8.dp),
                    style = fontStyle(entry, MaterialTheme.typography.bodyMedium),
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
                if (mood != null) {
                    val label = stringResource(mood.label)
                    Text(mood.emoji, Modifier.semantics { contentDescription = label }, fontSize = 24.sp)
                }
            }
        }
    }
}
