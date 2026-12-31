package com.blocodenotas.export

import android.content.Context
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.parseChecklist
import com.blocodenotas.ui.Mood
import com.blocodenotas.ui.diaryDate
import com.blocodenotas.ui.fullDate
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Linha de uma nota; [done] é null quando não é item de lista. */
class DocLine(val text: String, val done: Boolean? = null)

/** Uma nota ou um dia do diário, já pronta para qualquer formato. */
class DocSection(val title: String?, val subtitle: String, val lines: List<DocLine>)

fun Note.toSection(context: Context): DocSection {
    val lines = when {
        body.isBlank() -> emptyList()
        checklist -> parseChecklist(body).filter { it.text.isNotBlank() }.map { DocLine(it.text.trim(), it.done) }
        else -> body.trim().lines().map { DocLine(it.trimEnd()) }
    }
    return if (isDiary) {
        val mood = Mood.of(mood)?.let { context.getString(it.label) }.orEmpty()
        DocSection(diaryDate(diaryDay), mood, lines)
    } else {
        DocSection(title.trim().ifEmpty { null }, fullDate(updatedAt), lines)
    }
}

enum class DocFormat(val label: Int, val mime: String, val extension: String) {
    PDF(R.string.format_pdf, "application/pdf", "pdf"),
    WORD(R.string.format_word, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    TXT(R.string.format_txt, "text/plain", "txt"),
    HTML(R.string.format_html, "text/html", "html"),
    MARKDOWN(R.string.format_markdown, "text/markdown", "md");

    fun write(sections: List<DocSection>, out: OutputStream) = when (this) {
        PDF -> writePdf(sections, out)
        WORD -> writeWord(sections, out)
        TXT -> out.write(text(sections).toByteArray())
        HTML -> out.write(html(sections).toByteArray())
        MARKDOWN -> out.write(markdown(sections).toByteArray())
    }
}

private fun DocLine.withBox() = when (done) {
    null -> text
    true -> "☑ $text"
    false -> "☐ $text"
}

private fun text(sections: List<DocSection>) = sections.joinToString("\n\n----------\n\n", postfix = "\n") { section ->
    val head = listOfNotNull(section.title, section.subtitle.ifEmpty { null }).joinToString("\n")
    if (section.lines.isEmpty()) head else head + "\n\n" + section.lines.joinToString("\n") { it.withBox() }
}

private fun markdown(sections: List<DocSection>) = sections.joinToString("\n\n---\n\n", postfix = "\n") { section ->
    buildList {
        section.title?.let { add("# $it") }
        if (section.subtitle.isNotEmpty()) add("*${section.subtitle}*")
        if (section.lines.isNotEmpty()) {
            add(
                section.lines.joinToString("\n") {
                    when (it.done) {
                        true -> "- [x] ${it.text}"
                        false -> "- [ ] ${it.text}"
                        // Dois espaços no fim mantêm a quebra de linha no Markdown.
                        null -> if (it.text.isEmpty()) "" else it.text + "  "
                    }
                },
            )
        }
    }.joinToString("\n\n")
}

/** Escapa para XML/HTML e tira os caracteres de controle, que deixariam o arquivo inválido. */
private fun String.escaped() = filter { it >= ' ' || it == '\t' }
    .filterNot { it == '\uFFFE' || it == '\uFFFF' }
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun html(sections: List<DocSection>) = buildString {
    append("<!DOCTYPE html>\n<html lang=\"pt-BR\">\n<head>\n<meta charset=\"utf-8\">\n")
    append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
    append("<title>${(sections.singleOrNull()?.title ?: "Bloco de Notas").escaped()}</title>\n")
    append("<style>body{font:17px/1.6 system-ui,sans-serif;max-width:42rem;margin:2rem auto;padding:0 1rem;color:#101614}")
    append("article{margin-bottom:3rem}h1{line-height:1.2;margin-bottom:.2rem}small{color:#4c5753}")
    append("p{white-space:pre-wrap;overflow-wrap:anywhere}</style>\n</head>\n<body>\n")
    sections.forEach { section ->
        append("<article>\n")
        section.title?.let { append("<h1>${it.escaped()}</h1>\n") }
        if (section.subtitle.isNotEmpty()) append("<small>${section.subtitle.escaped()}</small>\n")
        append("<p>${section.lines.joinToString("\n") { it.withBox().escaped() }}</p>\n</article>\n")
    }
    append("</body>\n</html>\n")
}

/** Um .docx é um zip com alguns XML; o mínimo abaixo abre no Word, no Google Docs e no LibreOffice. */
private fun writeWord(sections: List<DocSection>, out: OutputStream) {
    val header = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>\n"
    val main = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
    val officeRels = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    val packageRels = "http://schemas.openxmlformats.org/package/2006/relationships"
    val wordType = "application/vnd.openxmlformats-officedocument.wordprocessingml"

    fun paragraph(text: String, style: String? = null) = buildString {
        append("<w:p>")
        if (style != null) append("<w:pPr><w:pStyle w:val=\"$style\"/></w:pPr>")
        if (text.isNotEmpty()) append("<w:r><w:t xml:space=\"preserve\">${text.escaped()}</w:t></w:r>")
        append("</w:p>")
    }

    val body = buildString {
        sections.forEach { section ->
            section.title?.let { append(paragraph(it, "Heading1")) }
            if (section.subtitle.isNotEmpty()) append(paragraph(section.subtitle, "Subtitle"))
            section.lines.forEach { append(paragraph(it.withBox())) }
        }
    }
    val styles = """<w:styles xmlns:w="$main"><w:docDefaults><w:rPrDefault><w:rPr>""" +
        """<w:rFonts w:ascii="Calibri" w:hAnsi="Calibri" w:cs="Calibri"/><w:sz w:val="24"/><w:lang w:val="pt-BR"/>""" +
        """</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr><w:spacing w:after="60" w:line="288" w:lineRule="auto"/></w:pPr></w:pPrDefault></w:docDefaults>""" +
        """<w:style w:type="paragraph" w:default="1" w:styleId="Normal"><w:name w:val="Normal"/></w:style>""" +
        """<w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:basedOn w:val="Normal"/>""" +
        """<w:pPr><w:keepNext/><w:spacing w:before="480" w:after="40"/><w:outlineLvl w:val="0"/></w:pPr><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>""" +
        """<w:style w:type="paragraph" w:styleId="Subtitle"><w:name w:val="Subtitle"/><w:basedOn w:val="Normal"/>""" +
        """<w:pPr><w:keepNext/><w:spacing w:after="160"/></w:pPr><w:rPr><w:color w:val="4C5753"/><w:sz w:val="20"/></w:rPr></w:style></w:styles>"""

    ZipOutputStream(out).use { zip ->
        fun entry(name: String, xml: String) {
            zip.putNextEntry(ZipEntry(name))
            zip.write((header + xml).toByteArray())
            zip.closeEntry()
        }
        entry(
            "[Content_Types].xml",
            """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">""" +
                """<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>""" +
                """<Default Extension="xml" ContentType="application/xml"/>""" +
                """<Override PartName="/word/document.xml" ContentType="$wordType.document.main+xml"/>""" +
                """<Override PartName="/word/styles.xml" ContentType="$wordType.styles+xml"/></Types>""",
        )
        entry(
            "_rels/.rels",
            """<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/officeDocument" Target="word/document.xml"/></Relationships>""",
        )
        entry(
            "word/_rels/document.xml.rels",
            """<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/styles" Target="styles.xml"/></Relationships>""",
        )
        entry("word/styles.xml", styles)
        entry(
            "word/document.xml",
            """<w:document xmlns:w="$main"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>""",
        )
    }
}
