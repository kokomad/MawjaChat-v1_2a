package com.khader.mawjachat.data

import android.content.Context
import java.util.UUID

data class SavedSession(val sender: String, val receiver: String, val code: String)

object Prefs {
    const val DEFAULT_RELAY = "wss://echo.websocket.events"

    private fun p(c: Context) = c.getSharedPreferences("MawjaPrefs", Context.MODE_PRIVATE)

    fun relayUrl(c: Context): String =
        (p(c).getString("relay_url", DEFAULT_RELAY) ?: DEFAULT_RELAY).ifBlank { DEFAULT_RELAY }

    fun setRelayUrl(c: Context, url: String) = p(c).edit().putString("relay_url", url).apply()

    // options shown on the chat screen
    fun autoPlay(c: Context) = p(c).getBoolean("auto_play", true)
    fun setAutoPlay(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_play", v).apply()
    fun autoDelete(c: Context) = p(c).getBoolean("auto_delete", false)
    fun setAutoDelete(c: Context, v: Boolean) = p(c).edit().putBoolean("auto_delete", v).apply()

    // keep the connection alive in the background (needed for notifications)
    fun background(c: Context) = p(c).getBoolean("background", true)
    fun setBackground(c: Context, v: Boolean) = p(c).edit().putBoolean("background", v).apply()

    /** Anonymous per-install id. The server uses it to know which device owns a username. */
    fun deviceId(c: Context): String {
        var id = p(c).getString("device_id", null)
        if (id == null) {
            id = UUID.randomUUID().toString()
            p(c).edit().putString("device_id", id).apply()
        }
        return id
    }

    // saved usernames
    fun lastSender(c: Context) = p(c).getString("last_sender", "") ?: ""
    fun lastReceiver(c: Context) = p(c).getString("last_receiver", "") ?: ""
    fun lastCode(c: Context) = p(c).getString("last_code", "") ?: ""
    fun saveLast(c: Context, sender: String, receiver: String, code: String) {
        p(c).edit().putString("last_sender", sender).putString("last_receiver", receiver)
            .putString("last_code", code).apply()
        addContact(c, receiver)
    }

    fun contacts(c: Context): List<String> =
        (p(c).getStringSet("contacts", emptySet()) ?: emptySet()).sortedBy { it.lowercase() }

    fun addContact(c: Context, name: String) {
        val set = HashSet(p(c).getStringSet("contacts", emptySet()) ?: emptySet())
        if (set.none { it.equals(name, ignoreCase = true) }) {
            set.add(name)
            p(c).edit().putStringSet("contacts", set).apply()
        }
    }

    // active session (so the background service can restore it after being killed)
    fun saveSession(c: Context, s: String, r: String, code: String) =
        p(c).edit().putString("sess_s", s).putString("sess_r", r).putString("sess_c", code).apply()

    fun savedSession(c: Context): SavedSession? {
        val s = p(c).getString("sess_s", null) ?: return null
        val r = p(c).getString("sess_r", null) ?: return null
        val code = p(c).getString("sess_c", null) ?: return null
        return SavedSession(s, r, code)
    }

    fun clearSession(c: Context) =
        p(c).edit().remove("sess_s").remove("sess_r").remove("sess_c").apply()

    // set when the server rejected the username as already taken
    fun setNameTaken(c: Context, v: Boolean) = p(c).edit().putBoolean("name_taken", v).apply()
    fun consumeNameTaken(c: Context): Boolean {
        val v = p(c).getBoolean("name_taken", false)
        if (v) setNameTaken(c, false)
        return v
    }
}
