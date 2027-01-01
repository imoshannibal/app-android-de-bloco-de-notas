package com.blocodenotas.export

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.scale
import com.blocodenotas.photo.PhotoStore
import java.io.File
import java.io.OutputStream
import kotlin.math.sqrt

// Folha A4 em pontos (1/72 de polegada).
internal const val PAGE_WIDTH = 595
internal const val PAGE_HEIGHT = 842
private const val MARGIN = 56f
private const val CONTENT_WIDTH = PAGE_WIDTH - 2 * MARGIN.toInt()
private const val BOTTOM = PAGE_HEIGHT - MARGIN
private const val PHOTO_MEMORY = 120_000_000f

/** Folhas em branco onde o texto é desenhado, uma de cada vez. */
internal interface Sheets {
    fun open(number: Int): Canvas
    fun close()
}

internal fun writePdf(sections: List<DocSection>, out: OutputStream) {
    val pdf = PdfDocument()
    try {
        drawSections(
            sections,
            object : Sheets {
                private lateinit var page: PdfDocument.Page
                override fun open(number: Int): Canvas {
                    page = pdf.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, number).create())
                    return page.canvas
                }
                override fun close() = pdf.finishPage(page)
            },
        )
        pdf.writeTo(out)
    } finally {
        pdf.close()
    }
}

internal fun drawSections(sections: List<DocSection>, sheets: Sheets) {
    fun paint(size: Float, color: Int, bold: Boolean = false) = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }
    val title = paint(20f, Color.rgb(16, 22, 20), bold = true)
    val subtitle = paint(10f, Color.rgb(76, 87, 83))
    val body = paint(12f, Color.rgb(16, 22, 20))

    // O PdfDocument guarda todas as imagens na memória até o fim: com muitas fotos, cada uma vai menor.
    val count = sections.sumOf { it.photos.size }.coerceAtLeast(1)
    val photoSide = sqrt(PHOTO_MEMORY / (count * 3f)).toInt().coerceIn(200, 1200)

    val pages = PdfPages(sheets)
    sections.forEachIndexed { index, section ->
        if (index > 0) pages.space(30f)
        // Não deixa o título sozinho no pé da página.
        pages.keepTogether(90f)
        section.title?.let { pages.text(it, title) }
        if (section.subtitle.isNotEmpty()) pages.text(section.subtitle, subtitle)
        pages.space(8f)
        section.lines.forEach { line ->
            if (line.done == null) pages.text(line.text, body)
            else pages.text(line.text, body, if (line.done) "☑" else "☐")
        }
        section.photos.forEach { pages.photo(it, photoSide) }
    }
    sheets.close()
}

/** Distribui o texto pelas páginas, quebrando entre linhas quando uma acaba. */
private class PdfPages(private val sheets: Sheets) {
    private var number = 1
    private var canvas = sheets.open(number)
    private var y = MARGIN

    private fun nextPage() {
        sheets.close()
        canvas = sheets.open(++number)
        y = MARGIN
    }

    fun space(height: Float) {
        if (y > MARGIN) y += height
    }

    fun keepTogether(height: Float) {
        if (y > MARGIN && y + height > BOTTOM) nextPage()
    }

    fun photo(file: File, side: Int) {
        val (width, height) = fitPhoto(file, CONTENT_WIDTH.toFloat(), 310f) ?: return
        val loaded = PhotoStore.read(file, side) ?: return
        val scale = side.toFloat() / maxOf(loaded.width, loaded.height)
        val bitmap = if (scale >= 1f) loaded else loaded.scale(
            (loaded.width * scale).toInt().coerceAtLeast(1),
            (loaded.height * scale).toInt().coerceAtLeast(1),
        )
        space(12f)
        keepTogether(height)
        canvas.drawBitmap(bitmap, null, RectF(MARGIN, y, MARGIN + width, y + height), Paint(Paint.FILTER_BITMAP_FLAG))
        y += height
    }

    /** @param marker caixinha desenhada à esquerda, com o texto recuado. */
    fun text(text: String, paint: TextPaint, marker: String? = null) {
        val indent = if (marker == null) 0 else 20
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, CONTENT_WIDTH - indent)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.25f)
            .build()
        for (line in 0 until layout.lineCount) {
            val top = layout.getLineTop(line)
            val height = layout.getLineBottom(line) - top
            if (y + height > BOTTOM) nextPage()
            if (line == 0 && marker != null) canvas.drawText(marker, MARGIN, y + layout.getLineBaseline(0), paint)
            canvas.save()
            canvas.translate(MARGIN + indent, y - top)
            canvas.clipRect(0, top, CONTENT_WIDTH - indent, top + height)
            layout.draw(canvas)
            canvas.restore()
            y += height
        }
    }
}
