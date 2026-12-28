package com.khader.mawjachat.data

import android.content.Context
import com.google.gson.Gson
import com.khader.mawjachat.model.WaveMessagePacket
import java.io.File

/** Keeps messages on the device (one JSON file per message) until they are deleted. */
class MessageStore(context: Context, roomId: String) {
    private val gson = Gson()
    private val dir = File(context.filesDir, "messages/$roomId").apply { mkdirs() }

    private fun fileFor(id: String) =
        File(dir, id.filter { it.isLetterOrDigit() || it == '-' } + ".json")

    fun loadAll(): List<WaveMessagePacket> {
        val files = dir.listFiles { f -> f.extension == "json" } ?: return emptyList()
        return files.mapNotNull {
            try {
                gson.fromJson(it.readText(), WaveMessagePacket::class.java)
            } catch (e: Exception) {
                null
            }
        }.sortedBy { it.timestamp }
    }

    fun save(p: WaveMessagePacket) {
        try {
            fileFor(p.messageId).writeText(gson.toJson(p))
        } catch (_: Exception) {
        }
    }

    fun delete(id: String) {
        fileFor(id).delete()
    }
}
