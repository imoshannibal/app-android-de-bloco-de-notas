package com.blocodenotas.data

/** Junta etiquetas para gravar, sem repetidas (nem só por maiúsculas) e em ordem alfabética. */
fun joinLabels(labels: Collection<String>): String = labels.map(::cleanLabel).filter { it.isNotEmpty() }
    .distinctBy { it.lowercase() }.sortedBy { it.lowercase() }.joinToString("\n")

fun cleanLabel(text: String): String = text.replace(Regex("\\s+"), " ").trim().take(30).trim()

/** Todas as etiquetas em uso. */
fun List<Note>.allLabels(): List<String> = joinLabels(flatMap { it.labelNames }).split('\n').filter { it.isNotEmpty() }
