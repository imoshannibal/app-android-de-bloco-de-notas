package com.blocodenotas.data

/** Item de uma lista com caixinhas. */
data class CheckItem(val text: String, val done: Boolean = false)

private const val OPEN = "[ ] "
private const val DONE = "[x] "

/** Cada item é gravado no corpo da nota como uma linha "[ ] texto" ou "[x] texto". */
fun parseChecklist(body: String): List<CheckItem> = body.split('\n').map { line ->
    when {
        line.startsWith(DONE) -> CheckItem(line.drop(DONE.length), done = true)
        line.startsWith(OPEN) -> CheckItem(line.drop(OPEN.length))
        else -> CheckItem(line)
    }
}

fun List<CheckItem>.toBody(): String =
    joinToString("\n") { (if (it.done) DONE else OPEN) + it.text.replace('\n', ' ') }

/** Troca o texto de um item; quebras de linha (Enter ou colar) viram itens novos. */
fun List<CheckItem>.withText(index: Int, text: String): List<CheckItem> {
    val lines = text.split('\n')
    return flatMapIndexed { i, item ->
        if (i != index) listOf(item)
        else lines.mapIndexed { n, line -> CheckItem(line, item.done && n == 0) }
    }
}

/** Marcados no fim; dentro de cada grupo a ordem não muda. */
fun List<CheckItem>.doneLast(): List<CheckItem> = partition { !it.done }.let { (open, done) -> open + done }

/** Alterna entre texto e lista sem perder o conteúdo; a formatação de trechos só existe no texto. */
fun Note.toggleChecklist(): Note {
    val lines = (if (checklist) parseChecklist(body).map { it.text } else body.lines()).filter { it.isNotBlank() }
    return if (checklist) {
        copy(checklist = false, spans = "", body = lines.joinToString("\n"))
    } else {
        copy(checklist = true, spans = "", body = lines.ifEmpty { listOf("") }.map { CheckItem(it) }.toBody())
    }
}
