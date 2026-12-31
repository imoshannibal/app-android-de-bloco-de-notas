package com.blocodenotas.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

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
                            .put("lembreteEm", note.reminderAt),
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
            )
        }
    } catch (e: JSONException) {
        throw InvalidBackupException(e)
    }
}
