package com.blocodenotas.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Log
import android.util.LruCache
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlin.math.max

/**
 * Fotos das notas, copiadas para dentro do app. Cada arquivo tem um nome único e nunca
 * muda; a nota guarda só os nomes, e [cleanUp] apaga os que nenhuma nota usa mais.
 */
class PhotoStore(private val context: Context) {
    private val folder = File(context.filesDir, "photos").apply { mkdirs() }
    private val camera = File(context.cacheDir, "camera").apply { mkdirs() }

    private val thumbnails = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    fun file(name: String) = File(folder, name)

    /** Arquivo temporário onde a câmera grava. */
    fun newCameraFile() = File(camera, "${UUID.randomUUID()}.jpg")

    fun shareUri(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)

    /**
     * Copia a imagem reduzida e na posição certa. Regravar o JPEG também descarta
     * os metadados, como a localização. Devolve null se não for uma imagem legível.
     */
    suspend fun add(source: Uri): String? = withContext(Dispatchers.IO) {
        try {
            val bitmap = decode(source)
            val name = "${UUID.randomUUID()}.jpg"
            val partial = File(folder, "$name.tmp")
            partial.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
            bitmap.recycle()
            source.path?.let(::File)?.takeIf { it.parentFile == camera }?.delete()
            if (partial.renameTo(file(name))) name else null
        } catch (e: IOException) {
            failed(e)
        } catch (e: RuntimeException) { // Os provedores de arquivos falham de muitas formas.
            failed(e)
        } catch (e: OutOfMemoryError) {
            failed(e)
        }
    }

    private fun failed(cause: Throwable): String? {
        Log.w("PhotoStore", "Foto não copiada", cause)
        return null
    }

    private fun decode(source: Uri): Bitmap {
        fun open() = context.contentResolver.openInputStream(source) ?: throw IOException()
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, options) }
        options.inSampleSize = sampleSize(options, MAX_SIDE)
        options.inJustDecodeBounds = false
        val decoded = open().use { BitmapFactory.decodeStream(it, null, options) } ?: throw IOException()

        // A câmera grava deitado e anota no EXIF como girar; selfies podem vir espelhadas.
        val orientation = runCatching {
            open().use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1) }
        }.getOrDefault(1)
        val scale = minOf(1f, MAX_SIDE.toFloat() / max(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            setScale(scale, scale)
            when (orientation) {
                2 -> postScale(-1f, 1f)
                3 -> postRotate(180f)
                4 -> postScale(1f, -1f)
                5 -> { postRotate(90f); postScale(-1f, 1f) }
                6 -> postRotate(90f)
                7 -> { postRotate(270f); postScale(-1f, 1f) }
                8 -> postRotate(270f)
            }
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        if (!upright.hasAlpha()) return upright
        // JPEG não tem transparência: sem isto o fundo ficaria preto.
        return Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(upright, 0f, 0f, null) }
        }
    }

    fun cached(name: String, side: Int): Bitmap? = thumbnails.get("$name@$side")

    /** Carrega para mostrar na tela, com o lado maior perto de [side] pixels. */
    suspend fun load(name: String, side: Int): Bitmap? = cached(name, side) ?: withContext(Dispatchers.IO) {
        read(file(name), side)?.also { thumbnails.put("$name@$side", it) }
    }

    /** Apaga fotos sem nota; as recentes podem ser de uma nota que ainda não foi gravada. */
    fun cleanUp(used: Set<String>) {
        val before = System.currentTimeMillis() - 24 * 3_600_000L
        folder.listFiles()?.forEach { if (it.name !in used && it.lastModified() < before) it.delete() }
        camera.listFiles()?.forEach { if (it.lastModified() < before) it.delete() }
    }

    companion object {
        private const val MAX_SIDE = 2048

        private fun sampleSize(bounds: BitmapFactory.Options, side: Int): Int {
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
            return sample
        }

        fun read(file: File, side: Int): Bitmap? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, options)
            options.inSampleSize = sampleSize(options, side)
            options.inJustDecodeBounds = false
            return BitmapFactory.decodeFile(file.path, options)
        }
    }
}
