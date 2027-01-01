package com.blocodenotas.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Fontes das notas. O número é gravado no banco; 0 significa a fonte padrão do app.
 * @property scale compensa o desenho menor de algumas fontes.
 * @property document fonte equivalente que existe no Word e nos navegadores.
 */
@OptIn(ExperimentalTextApi::class)
enum class NoteFont(
    val id: Int,
    val label: String,
    @param:FontRes val file: Int,
    val document: String,
    val cssFallback: String,
    val scale: Float = 1f,
    @param:FontRes private val italicFile: Int? = null,
) {
    FIGTREE(1, "Figtree", R.font.figtree, "Calibri", "sans-serif"),
    NUNITO(2, "Nunito", R.font.nunito, "Trebuchet MS", "sans-serif"),
    LEXEND(3, "Lexend", R.font.lexend, "Verdana", "sans-serif", 0.96f),
    LORA(4, "Lora", R.font.lora, "Georgia", "serif", italicFile = R.font.lora_italic),
    BRICOLAGE(5, "Bricolage", R.font.bricolage_grotesque, "Arial", "sans-serif"),
    CAVEAT(6, "Caveat", R.font.caveat, "Segoe Script", "cursive", 1.25f),
    MONO(7, "JetBrains Mono", R.font.jetbrains_mono, "Courier New", "monospace", 0.92f);

    val family: FontFamily by lazy {
        fun font(file: Int, weight: Int, style: FontStyle) = Font(
            file, FontWeight(weight), style, variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
        )
        // Sem arquivo itálico, o Android inclina a normal.
        FontFamily(
            listOfNotNull(FontStyle.Normal to file, italicFile?.let { FontStyle.Italic to it })
                .flatMap { (style, file) -> listOf(400, 700).map { font(file, it, style) } },
        )
    }

    /** Para desenhar PDF. As fontes são variáveis, e só a partir de um arquivo se escolhe o peso. */
    @SuppressLint("ResourceType") // openRawResource() também lê fontes.
    fun typeface(context: Context, weight: Int): Typeface {
        if (this == FIGTREE) return Typeface.create("sans-serif", if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
        val copy = File(context.cacheDir, "fonte-$id.ttf")
        if (!copy.exists()) {
            val partial = File.createTempFile("fonte", null, context.cacheDir)
            context.resources.openRawResource(file).use { input -> partial.outputStream().use { input.copyTo(it) } }
            partial.renameTo(copy)
        }
        return Typeface.Builder(copy).setFontVariationSettings("'wght' $weight").setWeight(weight).build()
            ?: Typeface.DEFAULT
    }

    companion object {
        fun of(id: Int): NoteFont? = entries.firstOrNull { it.id == id }
    }
}

/** Tamanhos do texto, em porcentagem do normal. */
val TextSizes = listOf(80, 90, 100, 115, 130, 150, 175, 200)

/** Fonte e tamanho usados nas notas que não têm os seus. */
class TextDefaults(context: Context) {
    data class State(val font: NoteFont, val size: Int)

    private val prefs = context.getSharedPreferences("text", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        State(NoteFont.of(prefs.getInt("font", 1)) ?: NoteFont.FIGTREE, prefs.getInt("size", 100)),
    )
    val state: StateFlow<State> = _state.asStateFlow()

    fun set(state: State) {
        prefs.edit().putInt("font", state.font.id).putInt("size", state.size).apply()
        _state.value = state
    }

    fun font(note: Note) = NoteFont.of(note.font) ?: state.value.font
    fun size(note: Note) = if (note.textSize == 0) state.value.size else note.textSize
}

/** A posição é gravada no banco. */
val TextAlignments = listOf(TextAlign.Start, TextAlign.Center, TextAlign.End, TextAlign.Justify)

@Composable
private fun defaults(): TextDefaults.State {
    val state by (LocalContext.current.applicationContext as NotesApp).textDefaults.state.collectAsStateWithLifecycle()
    return state
}

@Composable
fun noteFont(note: Note): NoteFont = NoteFont.of(note.font) ?: defaults().font

@Composable
fun noteSize(note: Note): Int = if (note.textSize == 0) defaults().size else note.textSize

/** [base] com a fonte, o tamanho e o alinhamento da nota. */
@Composable
fun noteStyle(note: Note, base: TextStyle): TextStyle {
    val scale = noteSize(note) / 100f
    return fontStyle(note, base).copy(
        fontSize = base.fontSize * scale * noteFont(note).scale,
        lineHeight = base.lineHeight * scale * noteFont(note).scale,
        textAlign = TextAlignments.getOrElse(note.align) { TextAlign.Start },
    )
}

/** Só a fonte, para os cartões, onde o tamanho é o da lista. */
@Composable
fun fontStyle(note: Note, base: TextStyle): TextStyle {
    val font = noteFont(note)
    // Linhas com letras maiores crescem, e o marca-texto não cobre a linha de cima.
    val line = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None, LineHeightStyle.Mode.Minimum)
    return base.copy(
        fontFamily = if (font == NoteFont.FIGTREE) base.fontFamily else font.family,
        fontSize = base.fontSize * font.scale,
        lineHeight = base.lineHeight * font.scale,
        lineHeightStyle = line,
    )
}
