package com.blocodenotas.data

/** Trecho [start, end) do texto com um estilo de [TextStyles]. */
data class Span(val start: Int, val end: Int, val style: String)

/** Códigos gravados no banco: só acrescente. */
object TextStyles {
    const val BOLD = "b"
    const val ITALIC = "i"
    const val UNDERLINE = "u"
    const val STRIKE = "s"
    const val SMALL = "z1"
    const val LARGE = "z2"
    const val TITLE = "z3"
    val sizes = listOf(SMALL, LARGE, TITLE)
    /** Vermelho, laranja, verde, azul, roxo e cinza. */
    val colors = List(6) { "c${it + 1}" }
    /** Amarelo, verde, rosa e azul. */
    val highlights = List(4) { "m${it + 1}" }
    val all = setOf(BOLD, ITALIC, UNDERLINE, STRIKE) + sizes + colors + highlights

    /** Estilos do mesmo grupo se substituem: um trecho tem uma só cor, um só tamanho. */
    fun group(style: String): String = if (style.length == 2) style.take(1) else style
}

/** Formato "b:0-5,c2:3-9"; o que não fizer sentido para um texto deste tamanho é ignorado. */
fun parseSpans(text: String, length: Int): List<Span> = text.split(',').mapNotNull { part ->
    val (style, range) = part.split(':').takeIf { it.size == 2 } ?: return@mapNotNull null
    val (start, end) = range.split('-').takeIf { it.size == 2 }?.map { it.toIntOrNull() ?: -1 } ?: return@mapNotNull null
    if (style in TextStyles.all && start in 0 until end && start < length) Span(start, minOf(end, length), style) else null
}

fun List<Span>.encode(): String = joinToString(",") { "${it.style}:${it.start}-${it.end}" }

private fun List<Span>.normalized(): List<Span> = groupBy { it.style }.values.flatMap { same ->
    val merged = mutableListOf<Span>()
    same.filter { it.start < it.end }.sortedBy { it.start }.forEach { span ->
        val last = merged.lastOrNull()
        if (last != null && span.start <= last.end) merged[merged.lastIndex] = last.copy(end = maxOf(last.end, span.end))
        else merged += span
    }
    merged
}.sortedWith(compareBy({ it.start }, { it.style }))

private fun List<Span>.without(from: Int, to: Int, matches: (String) -> Boolean) = flatMap { span ->
    if (!matches(span.style) || span.end <= from || span.start >= to) listOf(span)
    else listOf(span.copy(end = from), span.copy(start = to)).filter { it.start < it.end }
}

/** Pedaços seguidos do texto em que os estilos não mudam. */
class Segment(val start: Int, val end: Int, val styles: Set<String>)

fun segments(length: Int, spans: List<Span>): List<Segment> {
    val cuts = (spans.flatMap { listOf(it.start, it.end) } + 0 + length).filter { it in 0..length }.distinct().sorted()
    return cuts.zipWithNext { a, b -> Segment(a, b, spans.filter { it.start <= a && it.end >= b }.mapTo(LinkedHashSet()) { it.style }) }
}

/** Parte de [from] até [to], com as posições contadas a partir de [from]. */
fun List<Span>.slice(from: Int, to: Int): List<Span> = mapNotNull { span ->
    val start = maxOf(span.start, from) - from
    val end = minOf(span.end, to) - from
    if (start < end) Span(start, end, span.style) else null
}

private const val BULLET = "• "
private val marker = Regex("^(• |(\\d{1,3})\\. )")

/** Texto formatado com a seleção atual; cada operação devolve outro, sem mudar este. */
data class RichText(val text: String, val spans: List<Span>, val start: Int = text.length, val end: Int = start) {

    /**
     * Troca o trecho [from, to) por [with].
     * @param styles estilos exatos do texto novo; null para herdar os do texto à esquerda.
     */
    fun replace(from: Int, to: Int, with: String, styles: Set<String>? = null): RichText {
        val delta = with.length - (to - from)
        val newEnd = from + with.length
        // O que vem depois de Enter não continua sendo título.
        val inheritEnd = with.indexOf('\n').let { if (it < 0) newEnd else from + it }
        var moved = spans.map { span ->
            val start = when {
                span.start >= to -> span.start + delta
                span.start <= from -> span.start
                else -> newEnd
            }
            val end = when {
                span.end >= to && span.end > from -> span.end + delta
                span.end == from && from == to ->
                    if (TextStyles.group(span.style) == "z") inheritEnd else newEnd
                else -> minOf(span.end, from)
            }
            Span(start, maxOf(start, end), span.style)
        }
        if (styles != null) {
            moved = moved.without(from, newEnd) { true } + styles.map { Span(from, newEnd, it) }
        }
        fun shift(position: Int) = when {
            position >= to -> position + delta
            position > from -> newEnd
            else -> position
        }
        return RichText(text.replaceRange(from, to, with), moved.normalized(), shift(start), shift(end))
    }

    /** O campo de texto devolveu [new]: descobre o que mudou, perto do cursor, e ajusta os trechos. */
    fun typed(new: String, caretStart: Int, caretEnd: Int, styles: Set<String>?): RichText {
        val after = new.length - caretEnd
        var suffix = new.commonSuffixWith(text).length
        if (suffix > after && text.endsWith(new.substring(caretEnd))) suffix = after
        suffix = minOf(suffix, text.length, new.length)
        val prefix = minOf(new.commonPrefixWith(text).length, text.length - suffix, new.length - suffix)
        val inserted = new.substring(prefix, new.length - suffix)
        return replace(prefix, text.length - suffix, inserted, styles.takeIf { inserted.isNotEmpty() })
            .copy(start = caretStart, end = caretEnd)
    }

    /** Estilos da seleção inteira ou, sem seleção, os que o próximo caractere herdaria. */
    val activeStyles: Set<String>
        get() = spans.filter {
            if (start == end) it.start < start && it.end >= start else it.start <= start && it.end >= end
        }.mapTo(HashSet()) { it.style }

    /** Liga ou desliga [style] em [from, to), substituindo os do mesmo grupo. */
    private fun toggleIn(from: Int, to: Int, style: String): RichText {
        val isOn = spans.any { it.style == style && it.start <= from && it.end >= to }
        val cleared = spans.without(from, to) { TextStyles.group(it) == TextStyles.group(style) }
        return copy(spans = (if (isOn) cleared else cleared + Span(from, to, style)).normalized())
    }

    fun toggle(style: String): RichText = if (start == end) this else toggleIn(start, end, style)

    /** Tira da seleção todos os estilos do grupo de [style]. */
    fun clear(group: String): RichText = copy(spans = spans.without(start, end) { TextStyles.group(it) == group }.normalized())

    /** A linha do cursor, para os tamanhos valerem nela quando não há seleção. */
    fun selectLine(): RichText {
        val from = text.lastIndexOf('\n', start - 1) + 1
        val to = text.indexOf('\n', end).let { if (it < 0) text.length else it }
        return copy(start = from, end = to)
    }

    /** Liga, troca ou desliga os marcadores das linhas selecionadas. */
    fun toggleList(numbered: Boolean): RichText {
        val block = selectLine()
        val lines = mutableListOf<Int>()
        var at = block.start
        while (true) {
            lines += at
            val next = text.indexOf('\n', at)
            if (next < 0 || next >= block.end) break
            at = next + 1
        }
        fun markerAt(line: Int) = marker.find(text.substring(line))
        val filled = lines.filter { lines.size == 1 || (it < text.length && text[it] != '\n') }
        val isOn = filled.isNotEmpty() && filled.all { line ->
            markerAt(line)?.let { (it.groupValues[2].isNotEmpty()) == numbered } == true
        }
        var result = this
        // De trás para a frente, para as posições das linhas continuarem valendo.
        filled.withIndex().reversed().forEach { (index, line) ->
            val old = markerAt(line)?.value.orEmpty()
            val new = if (isOn) "" else if (numbered) "${index + 1}. " else BULLET
            result = result.replace(line, line + old.length, new, emptySet())
        }
        return result
    }

    /** Depois de Enter: continua a lista ou, numa linha vazia, sai dela. */
    fun continueList(): RichText {
        if (start != end || start == 0 || text[start - 1] != '\n') return this
        val line = text.lastIndexOf('\n', start - 2) + 1
        val found = marker.find(text.substring(line, start - 1)) ?: return this
        if (found.value.length == start - 1 - line) return replace(line, start, "")
        val next = found.groupValues[2].toIntOrNull()?.let { "${it + 1}. " } ?: BULLET
        return replace(start, start, next, emptySet())
    }
}
