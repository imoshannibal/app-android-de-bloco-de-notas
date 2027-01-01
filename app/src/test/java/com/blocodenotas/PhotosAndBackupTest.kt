package com.blocodenotas

import android.app.Activity
import android.app.NotificationManager
import android.app.job.JobScheduler
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import android.net.Uri
import android.os.Looper
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.blocodenotas.backup.AutoBackup
import com.blocodenotas.backup.BackupFile
import com.blocodenotas.backup.BackupFolder
import com.blocodenotas.data.InvalidBackupException
import com.blocodenotas.data.Note
import com.blocodenotas.data.Repeat
import com.blocodenotas.data.reminderAfter
import com.blocodenotas.export.DocFormat
import com.blocodenotas.export.PAGE_HEIGHT
import com.blocodenotas.export.PAGE_WIDTH
import com.blocodenotas.export.Sheets
import com.blocodenotas.export.drawSections
import com.blocodenotas.export.toSection
import com.blocodenotas.ui.Mood
import com.blocodenotas.ui.exportTo
import com.blocodenotas.ui.importFrom
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "pt-rBR-w411dp-h891dp-xhdpi")
class PhotosAndBackupTest {
    @get:Rule
    val rule = createEmptyComposeRule()

    private val app: NotesApp = ApplicationProvider.getApplicationContext()
    private val repository = app.repository
    private val now = System.currentTimeMillis()
    private val zone = ZoneId.of("America/Sao_Paulo")

    private fun save(note: Note) = runBlocking { repository.save(note) }
    private fun millis(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun idle() = shadowOf(Looper.getMainLooper()).idle()
    private fun waitText(text: String) = rule.waitUntilAtLeastOneExists(hasText(text, substring = true), 5_000)

    /** Uma paisagem simples, para as telas parecerem reais. */
    private fun picture(width: Int = 1600, height: Int = 1200, sky: Int = Color.rgb(140, 200, 240)): Uri {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        Canvas(bitmap).apply {
            drawColor(sky)
            paint.color = Color.rgb(255, 230, 120)
            drawCircle(width * 0.72f, height * 0.3f, height * 0.12f, paint)
            paint.color = Color.rgb(40, 120, 150)
            drawRect(0f, height * 0.6f, width.toFloat(), height.toFloat(), paint)
            paint.color = Color.rgb(235, 210, 160)
            drawOval(-width * 0.2f, height * 0.75f, width * 0.9f, height * 1.4f, paint)
        }
        val file = File.createTempFile("foto", ".jpg", app.cacheDir)
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        return Uri.fromFile(file)
    }
    private fun photo(uri: Uri = picture()) = runBlocking { app.photos.add(uri) }!!

    private fun screenshot(name: String) {
        rule.waitForIdle()
        rule.runOnUiThread {
            val views = WindowInspector.getGlobalWindowViews().filter { it.isShown && it.width > 0 }
            val bitmap = Bitmap.createBitmap(views.maxOf { it.width }, views.maxOf { it.height }, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            views.forEachIndexed { i, view ->
                if (i > 0) canvas.drawColor(Color.argb(80, 0, 0, 0))
                val at = IntArray(2).also(view::getLocationOnScreen)
                canvas.save()
                canvas.translate(at[0].toFloat(), at[1].toFloat())
                view.draw(canvas)
                canvas.restore()
            }
            File("build/screenshots/$name.png").apply { parentFile!!.mkdirs() }.outputStream()
                .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    // ---- repetição

    @Test
    fun proximaRepeticao() {
        fun next(first: String, repeat: Repeat, now: String, day: Int = 0) =
            Note(reminderAt = millis(first), repeatMode = repeat.id, repeatDay = day).reminderAfter(millis(now), zone)
        assertEquals(0L, next("2026-03-10T08:00", Repeat.NEVER, "2026-03-10T08:00"))
        assertEquals(millis("2026-03-11T08:00"), next("2026-03-10T08:00", Repeat.DAILY, "2026-03-10T08:00"))
        assertEquals("semanas desligado", millis("2026-04-02T08:00"), next("2026-03-10T08:00", Repeat.DAILY, "2026-04-01T09:00"))
        assertEquals(millis("2026-03-17T08:00"), next("2026-03-10T08:00", Repeat.WEEKLY, "2026-03-10T08:01"))
        assertEquals(millis("2026-02-28T08:00"), next("2026-01-31T08:00", Repeat.MONTHLY, "2026-01-31T08:00", 31))
        assertEquals("volta ao 31", millis("2026-03-31T08:00"), next("2026-02-28T08:00", Repeat.MONTHLY, "2026-02-28T08:00", 31))
        // No fim do horário de verão, 8h continua sendo 8h.
        val newYork = ZoneId.of("America/New_York")
        val before = LocalDateTime.parse("2026-10-31T08:00").atZone(newYork)
        assertEquals(
            LocalDateTime.parse("2026-11-01T08:00").atZone(newYork).toInstant().toEpochMilli(),
            Note(reminderAt = before.toInstant().toEpochMilli(), repeatMode = 1).reminderAfter(before.toInstant().toEpochMilli(), newYork),
        )
    }

    @Test
    fun lembreteDiarioAvisaEMarcaOProximo() = runBlocking {
        val id = save(Note(title = "Remédio", reminderAt = now - 1_000, repeatMode = Repeat.DAILY.id))
        app.reminders.sync()
        assertNotNull(shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(id.toInt()))
        val next = repository.get(id)!!.reminderAt
        assertTrue(next > now)

        // Adiar toca de novo em 10 minutos sem deslocar o de amanhã.
        repository.snooze(id, 10)
        val snoozed = repository.get(id)!!
        assertEquals(next, snoozed.reminderAt)
        assertTrue(snoozed.snoozeAt in now + 600_000 until next)
        repository.save(snoozed.copy(snoozeAt = now - 1))
        app.reminders.sync()
        assertEquals(0L, repository.get(id)!!.snoozeAt)
        assertEquals(next, repository.get(id)!!.reminderAt)

        // Da lixeira, um diário vencido volta com a próxima vez, não sem lembrete.
        repository.save(snoozed.copy(reminderAt = now - 1_000, deletedAt = now, snoozeAt = 0))
        repository.restore(repository.trash.first().single())
        assertTrue(repository.get(id)!!.reminderAt > now)
    }

    // ---- fotos

    @Test
    fun fotoEReduzidaELimpaQuandoSobra() = runBlocking {
        val name = photo(picture(3000, 1500))
        val size = BitmapFactory.decodeFile(app.photos.file(name).path)
        assertEquals(2048 to 1024, size.width to size.height)
        // Foto em pé: gravada deitada, com a rotação anotada e a localização junto.
        val camera = app.photos.newCameraFile()
        File(picture(800, 600).path!!).copyTo(camera)
        ExifInterface(camera.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, "6")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "23/1,33/1,0/1")
            setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "S")
            saveAttributes()
        }
        val upright = app.photos.file(photo(Uri.fromFile(camera)))
        assertEquals(600 to 800, BitmapFactory.decodeFile(upright.path).let { it.width to it.height })
        assertNull(ExifInterface(upright.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertFalse("temporário apagado", camera.exists())
        val text = File(app.cacheDir, "x.jpg").apply { writeText("não sou foto") }
        assertNull(app.photos.add(Uri.fromFile(text)))
        assertNull(app.photos.add(Uri.fromFile(File(app.cacheDir, "sumiu.jpg"))))

        val used = photo()
        save(Note(title = "Com foto", photos = used, deletedAt = now))
        app.photos.cleanUp(repository.usedPhotos())
        assertTrue("recente fica", app.photos.file(name).exists())
        listOf(name, used).forEach { app.photos.file(it).setLastModified(now - 48 * 3_600_000L) }
        app.photos.cleanUp(repository.usedPhotos())
        assertFalse(app.photos.file(name).exists())
        assertTrue("em uso na lixeira fica", app.photos.file(used).exists())
    }

    @Test
    fun backupLevaAsFotos() = runBlocking {
        val names = listOf(photo(), photo())
        val bytes = app.photos.file(names[0]).readBytes()
        val note = Note(title = "Praia", photos = names.joinToString("\n"), updatedAt = 9, reminderAt = now + 9_000_000, repeatMode = 3, repeatDay = 31)
        val id = save(note)
        val file = File(app.cacheDir, "b.zip")
        assertEquals("1 nota exportada.", app.exportTo(Uri.fromFile(file)))
        assertEquals("0 nota importada. 1 já existia.", app.importFrom(Uri.fromFile(file)))

        repository.deleteForever(id)
        names.forEach { app.photos.file(it).delete() }
        assertEquals("1 nota importada.", app.importFrom(Uri.fromFile(file)))
        assertEquals(note, repository.notes.first().single().copy(id = 0))
        assertTrue(bytes.contentEquals(app.photos.file(names[0]).readBytes()))
    }

    @Test
    fun backupAlteradoNaoGravaForaDaPasta() {
        val zip = ByteArrayOutputStream().also { out ->
            ZipOutputStream(out).use {
                it.putNextEntry(ZipEntry("notas.json"))
                it.write("""{"formato":"bloco-de-notas","versao":1,"notas":[{"titulo":"a","texto":"","fotos":["../../x.jpg","/etc/hosts"]}]}""".toByteArray())
                it.putNextEntry(ZipEntry("fotos/../../x.jpg"))
                it.write(1)
            }
        }.toByteArray()
        val notes = BackupFile.read(zip.inputStream(), app.photos::file)
        assertEquals("", notes.single().photos)
        assertFalse(File(app.filesDir.parentFile, "x.jpg").exists())
        val other = ByteArrayOutputStream().also { out -> ZipOutputStream(out).use { it.putNextEntry(ZipEntry("a.txt")) } }
        assertThrows(InvalidBackupException::class.java) { BackupFile.read(other.toByteArray().inputStream(), app.photos::file) }
    }

    @Test
    fun documentosLevamAsFotos() {
        val notes = listOf(
            Note(title = "Praia", body = "Sol e mar.", photos = listOf(photo(), photo(picture(900, 1600))).joinToString("\n"), updatedAt = now),
            Note(body = "Depois", diaryDay = 20_000, mood = 1, photos = photo()),
        )
        val sections = notes.map { it.toSection(app) }
        val folder = File("build/documentos").apply { mkdirs() }
        (DocFormat.entries - DocFormat.PDF).forEach { format ->
            File(folder, "fotos.${format.extension}").outputStream().use { format.write(app, sections, it) }
        }
        assertTrue("[2 fotos]" in File(folder, "fotos.txt").readText())
        assertEquals(3, File(folder, "fotos.html").readText().split("data:image/jpeg;base64,").size - 1)
        val pages = mutableListOf<Bitmap>()
        drawSections(
            app,
            sections,
            object : Sheets {
                override fun open(number: Int): Canvas {
                    pages += Bitmap.createBitmap(PAGE_WIDTH, PAGE_HEIGHT, Bitmap.Config.ARGB_8888)
                    return Canvas(pages.last()).apply { drawColor(Color.WHITE) }
                }
                override fun close() = Unit
            },
        )
        pages.forEachIndexed { i, page ->
            File(folder, "fotos-pagina-${i + 1}.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertEquals(2, pages.size)
    }

    // ---- cópia automática

    private class FakeFolder : BackupFolder {
        val files = sortedMapOf<String, ByteArray>()
        var broken = false
        override fun create(name: String, write: (OutputStream) -> Unit) {
            if (broken) throw IOException()
            files[name] = ByteArrayOutputStream().also(write).toByteArray()
        }
        override fun names() = files.keys.toList()
        override fun delete(name: String) { files.remove(name) }
    }

    @Test
    fun copiaAutomatica() = runBlocking {
        val folder = FakeFolder().apply { files["meu-arquivo.zip"] = ByteArray(1) }
        val backup = AutoBackup(app) { folder }
        backup.enable(Uri.parse("content://pasta/tree/primary%3ANotas"))
        assertEquals("sem notas, nada a copiar", 1, folder.files.size)
        assertNotNull(app.getSystemService(JobScheduler::class.java).allPendingJobs.single())

        repeat(7) { folder.files[AutoBackup.PREFIX + "2020-01-0${it + 1}-000000.zip"] = ByteArray(1) }
        save(Note(title = "Um", body = "x", photos = photo()))
        backup.run()
        val mine = folder.files.keys.filter { it.startsWith(AutoBackup.PREFIX) }
        assertEquals(AutoBackup.KEEP, mine.size)
        assertTrue("meu-arquivo.zip" in folder.files)
        assertEquals("Um", BackupFile.read(folder.files[mine.last()]!!.inputStream(), app.photos::file).single().title)
        assertTrue(backup.state.value.lastAt >= now)

        folder.files.clear()
        backup.run()
        assertTrue("nada mudou", folder.files.isEmpty())
        backup.run(force = true)
        assertEquals(1, folder.files.size)

        folder.broken = true
        save(Note(title = "Dois"))
        backup.run()
        assertTrue(backup.state.value.failed)
        val shown = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue(shown.any { it.extras.getString("android.title") == "Cópia de segurança não foi feita" })
        folder.broken = false
        backup.run()
        assertFalse(backup.state.value.failed)

        backup.disable()
        assertTrue(app.getSystemService(JobScheduler::class.java).allPendingJobs.isEmpty())
    }

    @Test
    fun pastaInacessivelNaoDerrubaOApp() = runBlocking {
        save(Note(title = "Um"))
        app.autoBackup.enable(Uri.parse("content://nao.existe/tree/primary%3ANotas"))
        assertTrue(app.autoBackup.state.value.failed)
    }

    // ---- telas

    @Test
    fun telasClaras() = screens("claro")

    @Test
    @Config(qualifiers = "+night")
    fun telasEscuras() = screens("escuro")

    private fun screens(theme: String) {
        val photos = listOf(photo(), photo(picture(900, 1200, Color.rgb(250, 170, 120))), photo(picture(sky = Color.rgb(180, 170, 230))))
        save(Note(title = "Viagem para a praia", body = "Levar protetor, toalha e a caixa térmica.", color = 3, photos = photos.joinToString("\n"), updatedAt = now, reminderAt = now + 86_400_000, repeatMode = 2, alarm = true))
        save(Note(photos = photos[1], updatedAt = now - 1))
        save(Note(title = "Mercado", body = "Pão\nCafé", updatedAt = now - 2))
        val today = LocalDate.now()
        save(Note(body = "Praia com os amigos.", diaryDay = today.toEpochDay(), mood = Mood.entries[0].id, color = Mood.entries[0].color, photos = photos[0], updatedAt = now))
        save(Note(body = "Primeiro dia de PRAIA do ano.", diaryDay = today.minusMonths(3).toEpochDay(), mood = Mood.entries[1].id, color = Mood.entries[1].color, updatedAt = now))
        save(Note(body = "Reunião longa.", diaryDay = today.minusDays(1).toEpochDay(), updatedAt = now))

        ActivityScenario.launch(MainActivity::class.java).use {
            waitText("Viagem")
            Thread.sleep(600); idle()
            screenshot("fotos-lista-$theme")
            rule.onNodeWithText("Viagem para a praia").performClick()
            rule.waitUntilAtLeastOneExists(hasContentDescription("Foto 1"), 5_000)
            Thread.sleep(600); idle()
            screenshot("fotos-nota-$theme")

            rule.onNodeWithContentDescription("Lembrete").performClick()
            waitText("Repetir")
            screenshot("repetir-$theme")
            rule.onNodeWithText("Repetir").performClick()
            waitText("Todo mês")
            rule.onNodeWithText("Todo mês").performClick()
            rule.onNodeWithText("Notificação").performClick()
            rule.onNodeWithText("Amanhã de manhã").performClick()
            rule.waitUntil(5_000) { idle(); runBlocking { repository.notes.first() }.any { it.repeatMode == 3 && it.repeatDay == today.plusDays(1).dayOfMonth } }

            rule.onNodeWithContentDescription("Foto 1").performClick()
            rule.waitUntilAtLeastOneExists(hasContentDescription("Remover foto"), 5_000)
            Thread.sleep(600); idle()
            screenshot("foto-aberta-$theme")
            rule.onNodeWithContentDescription("Remover foto").performClick()
            waitText("Remover a foto?")
            rule.onNodeWithText("Remover").performClick()
            rule.onNodeWithContentDescription("Voltar").performClick()
            rule.waitUntil(5_000) { idle(); runBlocking { repository.notes.first() }.any { it.title.startsWith("Viagem") && it.photoNames == photos.drop(1) } }

            waitText("Diário")
            rule.onNodeWithText("Diário").performClick()
            waitText("Praia com os amigos.")
            Thread.sleep(600); idle()
            screenshot("fotos-diario-$theme")
            rule.onNode(hasSetTextAction()).performTextReplacement("praia")
            waitText("Primeiro dia de PRAIA")
            rule.onNodeWithText("Reunião longa.").assertDoesNotExist()
            screenshot("pesquisa-diario-$theme")
            rule.onNode(hasSetTextAction()).performTextReplacement("zebra")
            waitText("Nada encontrado para")
            rule.onNode(hasSetTextAction()).performTextReplacement("")

            runBlocking { app.autoBackup.enable(Uri.parse("content://nao.existe/tree/primary%3ADocuments%2FNotas")) }
            rule.onNodeWithContentDescription("Mais opções").performClick()
            waitText("Configurações")
            rule.onNodeWithText("Configurações").performClick()
            waitText("Documents/Notas")
            rule.onNodeWithText("Copiar agora").performScrollTo()
            screenshot("copia-automatica-$theme")
        }
    }
}
