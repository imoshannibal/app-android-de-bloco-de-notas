package com.blocodenotas.export

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Base64
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import com.blocodenotas.data.Note
import com.blocodenotas.data.Segment
import com.blocodenotas.data.Span
import com.blocodenotas.data.TextStyles
import com.blocodenotas.data.parseChecklist
import com.blocodenotas.data.parseSpans
import com.blocodenotas.data.segments
import com.blocodenotas.data.slice
import com.blocodenotas.ui.LightText
import com.blocodenotas.ui.Mood
import com.blocodenotas.ui.NoteFont
import com.blocodenotas.ui.diaryDate
import com.blocodenotas.ui.fullDate
import com.blocodenotas.ui.isBold
import com.blocodenotas.ui.sizeOf
import java.io.File
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToInt

/** Linha de uma nota; [done] é null quando não é item de lista. */
class DocLine(val text: String, val done: Boolean? = null, val spans: List<Span> = emptyList()) {
    val isListItem: Boolean get() = done != null || LIST_ITEM.containsMatchIn(text)
    val segments: List<Segment> get() = segments(text.length, spans)
}

/** @property scale multiplicador do tamanho. @property align índice em TextAlignments. */
class DocLook(val font: NoteFont = NoteFont.FIGTREE, val scale: Float = 1f, val align: Int = 0)

/** Uma nota ou um dia do diário, já pronta para qualquer formato. */
class DocSection(val title: String?, val subtitle: String, val lines: List<DocLine>, val photos: List<File> = emptyList(), val look: DocLook = DocLook())

fun Note.toSection(context: Context): DocSection {
    val lines = when {
        body.isBlank() -> emptyList()
        checklist -> parseChecklist(body).filter { it.text.isNotBlank() }.map { DocLine(it.text.trim(), it.done) }
        else -> {
            val spans = parseSpans(spans, body.length)
            val text = body.trim()
            var at = body.indexOf(text)
            text.split('\n').map { line ->
                val shown = line.trimEnd()
                DocLine(shown, spans = spans.slice(at, at + shown.length)).also { at += line.length + 1 }
            }
        }
    }
    val app = context.applicationContext as NotesApp
    val store = app.photos
    val look = DocLook(app.textDefaults.font(this), app.textDefaults.size(this) / 100f, align)
    val photos = photoNames.map(store::file).filter { it.exists() }
    return if (isDiary) {
        val mood = Mood.of(mood)?.let { context.getString(it.label) }.orEmpty()
        DocSection(diaryDate(diaryDay), mood, lines, photos, look)
    } else {
        DocSection(title.trim().ifEmpty { null }, fullDate(updatedAt), lines, photos, look)
    }
}

enum class DocFormat(val label: Int, val mime: String, val extension: String) {
    PDF(R.string.format_pdf, "application/pdf", "pdf"),
    WORD(R.string.format_word, "application/vnd.openxmlformats-officedocument.wordprocessingml.document", "docx"),
    TXT(R.string.format_txt, "text/plain", "txt"),
    HTML(R.string.format_html, "text/html", "html"),
    MARKDOWN(R.string.format_markdown, "text/markdown", "md");

    fun write(context: Context, sections: List<DocSection>, out: OutputStream) = when (this) {
        PDF -> writePdf(context, sections, out)
        WORD -> writeWord(sections, out)
        TXT -> out.write(text(sections).toByteArray())
        HTML -> writeHtml(sections, out)
        MARKDOWN -> out.write(markdown(sections).toByteArray())
    }
}

private fun DocLine.withBox() = when (done) {
    null -> text
    true -> "☑ $text"
    false -> "☐ $text"
}

/** Nos formatos só de texto, as fotos viram uma indicação. */
private fun hex(color: Long) = "%06X".format(color and 0xFFFFFF)

private fun DocLine.html(): String = if (done != null) withBox().escaped() else segments.joinToString("") { segment ->
    val part = text.substring(segment.start, segment.end).escaped()
    val styles = segment.styles
    val css = listOfNotNull(
        "font-weight:700".takeIf { isBold(styles) },
        "font-style:italic".takeIf { TextStyles.ITALIC in styles },
        listOfNotNull("underline".takeIf { TextStyles.UNDERLINE in styles }, "line-through".takeIf { TextStyles.STRIKE in styles })
            .ifEmpty { null }?.joinToString(" ", prefix = "text-decoration:"),
        sizeOf(styles).takeIf { it != 1f }?.let { "font-size:${it}em" },
        LightText.color(styles)?.let { "color:#" + hex(it) },
        LightText.highlight(styles)?.let { "background:#" + hex(it) },
    )
    if (css.isEmpty()) part else "<span style=\"${css.joinToString(";")}\">$part</span>"
}

private fun DocSection.photoNote() = when (photos.size) {
    0 -> null
    1 -> "[1 foto]"
    else -> "[${photos.size} fotos]"
}

private fun text(sections: List<DocSection>) = sections.joinToString("\n\n----------\n\n", postfix = "\n") { section ->
    val head = listOfNotNull(section.title, section.subtitle.ifEmpty { null }).joinToString("\n")
    listOfNotNull(
        head,
        section.lines.ifEmpty { null }?.joinToString("\n") { it.withBox() },
        section.photoNote(),
    ).joinToString("\n\n")
}

private fun DocLine.markdown(): String {
    if (text.isBlank()) return ""
    val title = segments.all { TextStyles.TITLE in it.styles }
    val bullet = text.startsWith("• ")
    val line = segments.joinToString("") { segment ->
        val from = if (bullet) maxOf(segment.start, 2) else segment.start
        val part = if (from >= segment.end) "" else text.substring(from, segment.end)
        val core = part.trim()
        if (core.isEmpty()) return@joinToString part
        val marks = listOfNotNull(
            "~~".takeIf { TextStyles.STRIKE in segment.styles },
            "**".takeIf { isBold(segment.styles) && !title },
            "*".takeIf { TextStyles.ITALIC in segment.styles },
        )
        // Os sinais precisam encostar no texto: os espaços ficam do lado de fora.
        part.takeWhile { it.isWhitespace() } + marks.joinToString("") + core + marks.reversed().joinToString("") +
            part.takeLastWhile { it.isWhitespace() }
    }
    return when {
        title -> "## $line\n"
        // O marcador fica fora dos sinais, mesmo quando a linha toda tem um estilo.
        bullet -> "- $line"
        else -> "$line  "
    }
}

private fun markdown(sections: List<DocSection>) = sections.joinToString("\n\n---\n\n", postfix = "\n") { section ->
    buildList {
        section.title?.let { add("# $it") }
        if (section.subtitle.isNotEmpty()) add("*${section.subtitle}*")
        if (section.lines.isNotEmpty()) {
            add(
                section.lines.zip(listOf(null) + section.lines).joinToString("\n") { (line, previous) ->
                    // Sem uma linha em branco, o texto depois de uma lista viraria parte do último item.
                    val leavesList = previous?.isListItem == true && !line.isListItem && line.text.isNotBlank()
                    (if (leavesList) "\n" else "") + when (line.done) {
                        true -> "- [x] ${line.text}"
                        false -> "- [ ] ${line.text}"
                        // Dois espaços no fim mantêm a quebra de linha no Markdown.
                        null -> line.markdown()
                    }
                },
            )
        }
        section.photoNote()?.let { add("\\$it") }
    }.joinToString("\n\n")
}

/** Escapa para XML/HTML e tira os caracteres de controle, que deixariam o arquivo inválido. */
private fun String.escaped() = filter { it >= ' ' || it == '\t' }
    .filterNot { it == '\uFFFE' || it == '\uFFFF' }
    .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

/** Grava aos poucos: as fotos vão dentro do arquivo e não caberiam todas na memória. */
private fun writeHtml(sections: List<DocSection>, out: OutputStream) {
    fun append(text: String) = out.write(text.toByteArray())
    append("<!DOCTYPE html>\n<html lang=\"pt-BR\">\n<head>\n<meta charset=\"utf-8\">\n")
    append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n")
    append("<title>${(sections.singleOrNull()?.title ?: "Bloco de Notas").escaped()}</title>\n")
    append("<style>body{font:17px/1.6 system-ui,sans-serif;max-width:42rem;margin:2rem auto;padding:0 1rem;color:#101614}")
    append("article{margin-bottom:3rem}h1{line-height:1.2;margin-bottom:.2rem}small{color:#4c5753}")
    append("p{white-space:pre-wrap;overflow-wrap:anywhere}img{max-width:100%;max-height:90vh;border-radius:12px;margin:.5rem 0}</style>\n</head>\n<body>\n")
    sections.forEach { section ->
        append("<article>\n")
        section.title?.let { append("<h1>${it.escaped()}</h1>\n") }
        if (section.subtitle.isNotEmpty()) append("<small>${section.subtitle.escaped()}</small>\n")
        val look = section.look
        val align = listOf("left", "center", "right", "justify").getOrElse(look.align) { "left" }
        append("<p style=\"font-family:'${look.font.label}','${look.font.document}',${look.font.cssFallback};font-size:${look.scale}em;text-align:$align\">")
        append(section.lines.joinToString("\n") { it.html() } + "</p>\n")
        section.photos.forEach { photo ->
            append("<img alt=\"Foto\" src=\"data:image/jpeg;base64,")
            out.write(Base64.encode(photo.readBytes(), Base64.NO_WRAP))
            append("\">\n")
        }
        append("</article>\n")
    }
    append("</body>\n</html>\n")
}

/** Tamanho, em pontos, para a foto caber no espaço; null se o arquivo não for legível. */
internal fun fitPhoto(photo: File, maxWidth: Float, maxHeight: Float): Pair<Float, Float>? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(photo.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    val scale = minOf(maxWidth / bounds.outWidth, maxHeight / bounds.outHeight)
    return bounds.outWidth * scale to bounds.outHeight * scale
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

    /** Fonte em meios-pontos; a ordem dos elementos de w:rPr é a que o formato exige. */
    fun run(text: String, styles: Set<String>, look: DocLook): String {
        val font = look.font.document
        return "<w:r><w:rPr><w:rFonts w:ascii=\"$font\" w:hAnsi=\"$font\" w:cs=\"$font\"/>" +
            (if (isBold(styles)) "<w:b/>" else "") +
            (if (TextStyles.ITALIC in styles) "<w:i/>" else "") +
            (if (TextStyles.STRIKE in styles) "<w:strike/>" else "") +
            LightText.color(styles)?.let { "<w:color w:val=\"${hex(it)}\"/>" }.orEmpty() +
            "<w:sz w:val=\"${(24 * look.scale * sizeOf(styles)).roundToInt()}\"/>" +
            (if (TextStyles.UNDERLINE in styles) "<w:u w:val=\"single\"/>" else "") +
            LightText.highlight(styles)?.let { "<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"${hex(it)}\"/>" }.orEmpty() +
            "</w:rPr><w:t xml:space=\"preserve\">${text.escaped()}</w:t></w:r>"
    }
    fun line(line: DocLine, look: DocLook): String {
        val align = listOf("", "center", "right", "both").getOrElse(look.align) { "" }.takeIf { line.done == null }.orEmpty()
        return "<w:p>" + (if (align.isEmpty()) "" else "<w:pPr><w:jc w:val=\"$align\"/></w:pPr>") +
            (if (line.done != null) run(line.withBox(), emptySet(), look)
            else line.segments.joinToString("") { run(line.text.substring(it.start, it.end), it.styles, look) }) + "</w:p>"
    }

    val photos = mutableListOf<File>()
    fun picture(number: Int, photo: File): String {
        val (width, height) = fitPhoto(photo, 480f, 310f) ?: return ""
        // O Word mede em EMU: 12700 por ponto.
        val size = """cx="${(width * 12_700).toInt()}" cy="${(height * 12_700).toInt()}""""
        val drawing = "http://schemas.openxmlformats.org/drawingml/2006"
        return """<w:p><w:r><w:drawing><wp:inline xmlns:wp="$drawing/wordprocessingDrawing" distT="0" distB="0" distL="0" distR="0">""" +
            """<wp:extent $size/><wp:docPr id="$number" name="Foto $number" descr="Foto"/><a:graphic xmlns:a="$drawing/main">""" +
            """<a:graphicData uri="$drawing/picture"><pic:pic xmlns:pic="$drawing/picture"><pic:nvPicPr><pic:cNvPr id="$number" name="Foto $number"/>""" +
            """<pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="foto$number"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>""" +
            """<pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext $size/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr>""" +
            """</pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>"""
    }

    val body = buildString {
        sections.forEach { section ->
            section.title?.let { append(paragraph(it, "Heading1")) }
            if (section.subtitle.isNotEmpty()) append(paragraph(section.subtitle, "Subtitle"))
            section.lines.forEach { append(line(it, section.look)) }
            section.photos.forEach { photo ->
                photos += photo
                append(picture(photos.size, photo))
            }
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
                """<Default Extension="jpg" ContentType="image/jpeg"/>""" +
                """<Override PartName="/word/document.xml" ContentType="$wordType.document.main+xml"/>""" +
                """<Override PartName="/word/styles.xml" ContentType="$wordType.styles+xml"/></Types>""",
        )
        entry(
            "_rels/.rels",
            """<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/officeDocument" Target="word/document.xml"/></Relationships>""",
        )
        entry(
            "word/_rels/document.xml.rels",
            """<Relationships xmlns="$packageRels"><Relationship Id="rId1" Type="$officeRels/styles" Target="styles.xml"/>""" +
                photos.indices.joinToString("") {
                    """<Relationship Id="foto${it + 1}" Type="$officeRels/image" Target="media/foto${it + 1}.jpg"/>"""
                } + "</Relationships>",
        )
        photos.forEachIndexed { index, photo ->
            zip.putNextEntry(ZipEntry("word/media/foto${index + 1}.jpg"))
            photo.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
        }
        entry("word/styles.xml", styles)
        entry(
            "word/document.xml",
            """<w:document xmlns:w="$main" xmlns:r="$officeRels"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/>""" +
                """<w:pgMar w:top="1134" w:right="1134" w:bottom="1134" w:left="1134" w:header="708" w:footer="708" w:gutter="0"/></w:sectPr></w:body></w:document>""",
        )
    }
}

private val LIST_ITEM = Regex("^(• |\\d{1,3}\\. )")
