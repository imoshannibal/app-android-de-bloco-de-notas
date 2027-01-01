package com.blocodenotas.backup

import com.blocodenotas.data.Backup
import com.blocodenotas.data.InvalidBackupException
import com.blocodenotas.data.Note
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** O arquivo de backup: um zip com notas.json e as fotos. */
object BackupFile {
    private const val NOTES = "notas.json"
    private const val PHOTOS = "fotos/"

    /** Só nomes gerados pelo app; um zip alterado não pode gravar fora da pasta de fotos. */
    private val photoName = Regex("[A-Za-z0-9-]{1,64}\\.jpg")

    fun write(notes: List<Note>, photo: (String) -> File, out: OutputStream) {
        ZipOutputStream(out.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(NOTES))
            zip.write(Backup.write(notes).toByteArray())
            zip.closeEntry()
            notes.flatMapTo(LinkedHashSet()) { it.photoNames }.map(photo).filter { it.exists() }.forEach { file ->
                zip.putNextEntry(ZipEntry(PHOTOS + file.name))
                file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /**
     * Lê um zip ou o .json das versões antigas. Fotos que o app ainda não tem vão para o
     * lugar definitivo; as de notas repetidas somem na limpeza seguinte.
     * @throws InvalidBackupException se não for um backup deste app.
     */
    fun read(input: InputStream, photo: (String) -> File): List<Note> {
        val buffered = BufferedInputStream(input)
        buffered.mark(2)
        val isZip = buffered.read() == 'P'.code && buffered.read() == 'K'.code
        buffered.reset()
        val notes = if (isZip) readZip(buffered, photo) else Backup.read(buffered.readBytes().decodeToString())
        return notes.map { note ->
            note.copy(photos = note.photoNames.filter { photoName.matches(it) && photo(it).exists() }.joinToString("\n"))
        }
    }

    private fun readZip(input: InputStream, photo: (String) -> File): List<Note> {
        var notes: List<Note>? = null
        ZipInputStream(input).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                if (entry.name == NOTES) {
                    notes = Backup.read(zip.readBytes().decodeToString())
                } else if (notes != null && entry.name.startsWith(PHOTOS)) {
                    val name = entry.name.removePrefix(PHOTOS)
                    if (photoName.matches(name) && !photo(name).exists()) {
                        val partial = File(photo(name).path + ".tmp")
                        partial.outputStream().use { zip.copyTo(it) }
                        partial.renameTo(photo(name))
                    }
                }
            }
        }
        return notes ?: throw InvalidBackupException()
    }
}
