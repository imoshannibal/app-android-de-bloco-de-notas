package com.blocodenotas.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.blocodenotas.R
import com.blocodenotas.data.Note

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteListScreen(
    onOpen: (Long) -> Unit,
    menu: @Composable () -> Unit,
    bottomBar: @Composable () -> Unit,
    viewModel: NoteListViewModel = viewModel(factory = NoteListViewModel.Factory),
) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val labels by viewModel.labels.collectAsStateWithLifecycle()
    var editingLabels by rememberSaveable { mutableStateOf(false) }
    var labeling by remember { mutableStateOf<Note?>(null) }
    if (editingLabels) EditLabelsDialog(labels, viewModel::renameLabel, onDismiss = { editingLabels = false })
    labeling?.let { note ->
        ChooseLabelsDialog(
            note.labelNames, labels,
            onSave = { labeling = null; viewModel.setLabels(note, it) },
            onDismiss = { labeling = null },
        )
    }
    val snackbar = remember { SnackbarHostState() }
    DeletedSnackbar(viewModel.repository, snackbar)

    val grid = rememberLazyStaggeredGridState()
    val atTop by remember { derivedStateOf { grid.firstVisibleItemIndex == 0 } }
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { ListTitle(notes?.size ?: 0) },
                actions = { menu() },
                expandedHeight = 88.dp,
                colors = TopAppBarDefaults.topAppBarColors(
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
        bottomBar = bottomBar,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                text = { Text(stringResource(R.string.new_note)) },
                // O botão estendido esconde o texto do leitor de tela; quem o rotula é o ícone.
                icon = { Icon(Icons.Default.Add, contentDescription = stringResource(R.string.new_note)) },
                onClick = { onOpen(0L) },
                expanded = atTop,
                shape = MaterialTheme.shapes.medium,
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        Column(
            Modifier.fillMaxSize().padding(
                start = padding.calculateStartPadding(direction),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction),
            ),
        ) {
            SearchField(
                hint = stringResource(R.string.search_hint),
                query = viewModel.query,
                onQueryChange = { viewModel.query = it },
                modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
            )
            if (labels.isNotEmpty()) {
                LabelFilter(labels, viewModel.label, onSelect = { viewModel.label = it }, onEdit = { editingLabels = true })
            }
            val visible = notes
            when {
                visible == null -> Unit
                visible.isNotEmpty() -> NoteGrid(
                    notes = visible,
                    state = grid,
                    bottomInset = padding.calculateBottomPadding(),
                    onOpen = onOpen,
                    onTogglePin = viewModel::togglePin,
                    onLabels = { labeling = it },
                    onDelete = viewModel::delete,
                )
                viewModel.query.isNotBlank() ->
                    Message(stringResource(R.string.no_results, viewModel.query.trim()), null)
                else -> Message(stringResource(R.string.empty_title), stringResource(R.string.empty_body))
            }
        }
    }
}

@Composable
private fun ListTitle(count: Int) {
    Column {
        Text(
            stringResource(R.string.my_notes),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineLarge,
        )
        if (count > 0) {
            Text(
                pluralStringResource(R.plurals.note_count, count, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun SearchField(hint: String, query: String, onQueryChange: (String) -> Unit, modifier: Modifier) {
    TextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier,
        placeholder = { Text(hint) },
        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Default.Clear, stringResource(R.string.clear_search))
                }
            }
        },
        singleLine = true,
        shape = CircleShape,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
        ),
    )
}

@Composable
private fun NoteGrid(
    notes: List<Note>,
    state: LazyStaggeredGridState,
    bottomInset: Dp,
    onOpen: (Long) -> Unit,
    onTogglePin: (Note) -> Unit,
    onLabels: (Note) -> Unit,
    onDelete: (Note) -> Unit,
) {
    val (pinned, others) = remember(notes) { notes.partition { it.pinned } }
    LazyVerticalStaggeredGrid(
        columns = StaggeredGridCells.Adaptive(160.dp),
        state = state,
        modifier = Modifier.fillMaxSize(),
        // Espaço no final para o botão flutuante não cobrir a última nota.
        contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp + bottomInset),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalItemSpacing = 10.dp,
    ) {
        fun cards(
            section: List<Note>,
            span: StaggeredGridItemSpan = StaggeredGridItemSpan.SingleLane,
        ) = items(section, key = { it.id }, span = { span }) { note ->
            NoteCard(
                note = note,
                onOpen = { onOpen(note.id) },
                onTogglePin = { onTogglePin(note) },
                onLabels = { onLabels(note) },
                onDelete = { onDelete(note) },
                modifier = Modifier.animateItem(),
            )
        }
        // Os títulos de seção só ajudam quando existe algo fixado.
        if (pinned.isNotEmpty()) {
            item(key = "pinned", span = StaggeredGridItemSpan.FullLine) {
                SectionTitle(stringResource(R.string.section_pinned), Modifier.animateItem())
            }
            // Uma única nota fixada ocupa a linha toda, sem deixar um vão ao lado.
            cards(pinned, if (pinned.size == 1) StaggeredGridItemSpan.FullLine else StaggeredGridItemSpan.SingleLane)
            if (others.isNotEmpty()) {
                item(key = "others", span = StaggeredGridItemSpan.FullLine) {
                    SectionTitle(stringResource(R.string.section_others), Modifier.animateItem())
                }
            }
        }
        cards(others)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, top = 6.dp).semantics { heading() },
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun NoteCard(
    note: Note,
    onOpen: () -> Unit,
    onTogglePin: () -> Unit,
    onLabels: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = textPalette()
    var menuOpen by remember { mutableStateOf(false) }
    val shape = MaterialTheme.shapes.large
    val content = MaterialTheme.colorScheme.onSurface
    Box(modifier) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .combinedClickable(
                    onClick = onOpen,
                    onLongClick = { menuOpen = true },
                    onLongClickLabel = stringResource(R.string.note_options),
                ),
            shape = shape,
            color = noteColor(note.color),
            contentColor = content,
        ) {
            Column {
                val photos = note.photoNames
                if (photos.isNotEmpty()) PhotoCover(photos)
                Column(Modifier.padding(18.dp)) {
                    // Só com fotos, a capa já diz tudo.
                    if (note.title.isNotBlank() || note.plainBody.isNotEmpty()) {
                        Text(
                            // Sem título, o texto já vem com a formatação.
                            text = if (note.title.isBlank()) note.styledBody(palette) else AnnotatedString(note.headline),
                            style = if (note.font == 0) MaterialTheme.typography.titleMedium else fontStyle(note, MaterialTheme.typography.titleMedium),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (note.excerpt.isNotEmpty()) {
                        Text(
                            text = note.styledBody(palette),
                            modifier = Modifier.padding(top = 8.dp),
                            style = fontStyle(note, MaterialTheme.typography.bodyMedium),
                            maxLines = 7,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (note.labels.isNotEmpty()) LabelTags(note.labelNames, Modifier.padding(top = 12.dp))
                    if (note.reminderAt != 0L) {
                        Row(
                            modifier = Modifier.padding(top = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val size = Modifier.size(16.dp)
                            if (note.alarm) Icon(painterResource(R.drawable.ic_alarm), stringResource(R.string.alarm), size)
                            else Icon(Icons.Default.Notifications, stringResource(R.string.reminder), size)
                            Text(reminderLabel(note), style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = dayLabel(note.updatedAt),
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium,
                            color = content.copy(alpha = SECONDARY_ALPHA),
                        )
                        if (note.pinned) {
                            Icon(
                                painterResource(R.drawable.ic_pin),
                                contentDescription = stringResource(R.string.pinned),
                                modifier = Modifier.size(16.dp).rotate(30f),
                            )
                        }
                        }
            }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(if (note.pinned) R.string.unpin else R.string.pin)) },
                leadingIcon = {
                    Icon(
                        painterResource(if (note.pinned) R.drawable.ic_pin else R.drawable.ic_pin_outline),
                        contentDescription = null,
                    )
                },
                onClick = { menuOpen = false; onTogglePin() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.labels)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_label), contentDescription = null) },
                onClick = { menuOpen = false; onLabels() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete)) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null) },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}

@Composable
private fun Message(title: String, body: String?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(start = 32.dp, end = 32.dp, bottom = 96.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        if (body != null) {
            NoteStack()
            Spacer(Modifier.height(28.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (body != null) {
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Ilustração da tela vazia: três notas em leque, nas cores do app. */
@Composable
private fun NoteStack() {
    @Composable
    fun Sheet(color: Int, angle: Float, x: Int, lines: List<Int>) {
        Column(
            modifier = Modifier
                .padding(start = x.coerceAtLeast(0).dp, end = (-x).coerceAtLeast(0).dp)
                .rotate(angle)
                .size(width = 104.dp, height = 124.dp)
                .background(noteColor(color), RoundedCornerShape(22.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            lines.forEach { width ->
                Spacer(
                    Modifier
                        .width(width.dp)
                        .height(7.dp)
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f), CircleShape),
                )
            }
        }
    }
    Box(contentAlignment = Alignment.Center) {
        Sheet(color = 3, angle = -14f, x = -110, lines = emptyList())
        Sheet(color = 4, angle = 13f, x = 110, lines = emptyList())
        Sheet(color = 1, angle = -2f, x = 0, lines = listOf(48, 64, 34))
    }
}
