package com.blocodenotas.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeParseException

class InvalidBackupException(cause: Throwable? = null) : Exception(cause)

/** Arquivo de backup: um JSON legível com todas as notas. */
object Backup {
    private const val FORMAT = "bloco-de-notas"
    private const val VERSION = 1

    fun write(notes: List<Note>): String = JSONObject()
        .put("formato", FORMAT)
        .put("versao", VERSION)
        .put(
            "notas",
            JSONArray().apply {
                notes.forEach { note ->
                    put(
                        JSONObject()
                            .put("titulo", note.title)
                            .put("texto", note.body)
                            .put("lista", note.checklist)
                            .put("cor", note.color)
                            .put("fixada", note.pinned)
                            .put("editadaEm", note.updatedAt)
                            .put("lembreteEm", note.reminderAt)
                            .put("alarme", note.alarm)
                            .put("repeticao", note.repeatMode)
                            .put("diaDoMes", note.repeatDay)
                            .put("fotos", JSONArray(note.photoNames))
                            // Ausentes nas notas comuns: put() com null não grava a chave.
                            .put("diario", if (note.isDiary) LocalDate.ofEpochDay(note.diaryDay).toString() else null)
                            .put("humor", if (note.isDiary) note.mood else null),
                    )
                }
            },
        )
        .toString(2)

    /** @throws InvalidBackupException se o texto não for um backup deste app. */
    fun read(json: String): List<Note> = try {
        val root = JSONObject(json)
        if (root.getString("formato") != FORMAT || root.getInt("versao") > VERSION) throw InvalidBackupException()
        val notes = root.getJSONArray("notas")
        List(notes.length()) { i ->
            val note = notes.getJSONObject(i)
            Note(
                title = note.getString("titulo"),
                body = note.getString("texto"),
                checklist = note.optBoolean("lista"),
                color = note.optInt("cor"),
                pinned = note.optBoolean("fixada"),
                updatedAt = note.optLong("editadaEm"),
                reminderAt = note.optLong("lembreteEm"),
                alarm = note.optBoolean("alarme"),
                repeatMode = Repeat.of(note.optInt("repeticao")).id,
                repeatDay = note.optInt("diaDoMes"),
                photos = note.optJSONArray("fotos")?.let { names ->
                    List(names.length()) { n -> names.getString(n) }.joinToString("\n")
                }.orEmpty(),
                diaryDay = if (note.has("diario")) LocalDate.parse(note.getString("diario")).toEpochDay() else 0,
                mood = note.optInt("humor"),
            )
        }
    } catch (e: JSONException) {
        throw InvalidBackupException(e)
    } catch (e: DateTimeParseException) {
        throw InvalidBackupException(e)
    }
}
