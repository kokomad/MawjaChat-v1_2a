package com.khader.mawjachat.network

import android.os.Handler
import android.os.Looper
import com.google.gson.Gson
import com.google.gson.JsonParser
import com.khader.mawjachat.model.WaveMessagePacket
import com.khader.mawjachat.model.isValid
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

enum class PeerState { ONLINE, OFFLINE, UNKNOWN }

class PrivateChannelManager(
    private val senderName: String,
    private val receiverName: String,
    sharedCode: String,
    private val relayUrl: String,
    private val deviceId: String,
    private val listener: Listener
) {
    interface Listener {
        fun onStatus(text: String, connected: Boolean)
        fun onPeerState(state: PeerState)
        fun onPacket(packet: WaveMessagePacket)
        fun onNameTaken()
    }

    private val gson = Gson()
    private val client = OkHttpClient.Builder()
        .pingInterval(20, TimeUnit.SECONDS)
        .build()
    private val handler = Handler(Looper.getMainLooper())

    private var socket: WebSocket? = null
    private var running = false
    private var attempt = 0
    private var gotWelcome = false
    private var generation = 0

    val roomId: String = generatePrivateRoomId(senderName, receiverName, sharedCode)

    companion object {
        fun generatePrivateRoomId(userA: String, userB: String, code: String): String {
            val cleanA = userA.trim().lowercase()
            val cleanB = userB.trim().lowercase()
            val cleanCode = code.trim()
            val sortedPair = listOf(cleanA, cleanB).sorted().joinToString(":")
            val rawKey = "MAWJA_PRIVATE|$sortedPair|$cleanCode"
            val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) }.take(24)
        }
    }

    // If the server never says "welcome" it is a plain echo server: no presence / no name check.
    private val welcomeCheck = Runnable {
        if (running && socket != null && !gotWelcome) {
            listener.onPeerState(PeerState.UNKNOWN)
            listener.onStatus("متصل (هذا الخادم لا يدعم الحضور ومنع تكرار الأسماء)", true)
        }
    }
    private val reconnectRunnable = Runnable { open() }

    fun connect() {
        running = true
        attempt = 0
        open()
    }

    private fun open() {
        if (!running) return
        gotWelcome = false
        val myGen = ++generation
        listener.onStatus("جاري تأمين القناة الخاصة...", false)

        val base = relayUrl.trim().replaceFirst("ws", "http", ignoreCase = true).toHttpUrlOrNull()
        if (base == null) {
            listener.onStatus("رابط الخادم غير صالح، عدّله من الإعدادات", false)
            return
        }
        val url = base.newBuilder()
            .addQueryParameter("room", roomId)
            .addQueryParameter("user", senderName.trim())
            .addQueryParameter("device", deviceId)
            .build()

        socket = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {

            private fun stale(@Suppress("UNUSED_PARAMETER") ws: WebSocket) = myGen != generation

            override fun onOpen(webSocket: WebSocket, response: Response) {
                if (stale(webSocket)) return
                attempt = 0
                listener.onStatus("متصل بقناة خاصة مشفّرة (#${roomId.take(6)})", true)
                handler.postDelayed(welcomeCheck, 4000)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                if (stale(webSocket)) return
                val obj = try {
                    JsonParser.parseString(text).asJsonObject
                } catch (e: Exception) {
                    return
                }
                val type = obj.get("type")?.takeIf { !it.isJsonNull }?.asString
                try {
                    when (type) {
                        "welcome" -> {
                            gotWelcome = true
                            handler.removeCallbacks(welcomeCheck)
                            val online = obj.getAsJsonArray("online")?.map { it.asString }.orEmpty()
                            val here = online.any { it.equals(receiverName.trim(), ignoreCase = true) }
                            listener.onPeerState(if (here) PeerState.ONLINE else PeerState.OFFLINE)
                        }
                        "presence" -> {
                            val user = obj.get("user")?.asString ?: return
                            val online = obj.get("online")?.asBoolean ?: return
                            if (user.equals(receiverName.trim(), ignoreCase = true)) {
                                listener.onPeerState(if (online) PeerState.ONLINE else PeerState.OFFLINE)
                            }
                        }
                        "error" -> { /* the close code carries the meaning */ }
                        null -> {
                            val packet = gson.fromJson(obj, WaveMessagePacket::class.java)
                            if (packet != null && packet.isValid() &&
                                packet.roomId == roomId &&
                                !packet.senderName.equals(senderName, ignoreCase = true)
                            ) {
                                listener.onPacket(packet)
                            }
                        }
                    }
                } catch (_: Exception) {
                }
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                if (stale(webSocket)) return
                webSocket.close(1000, null)
                when (code) {
                    4001 -> {
                        running = false
                        listener.onNameTaken()
                    }
                    4002 -> {
                        running = false
                        listener.onStatus("فُتحت الجلسة من جهاز آخر بنفس الاسم", false)
                    }
                }
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (stale(webSocket)) return
                connectionDown("انقطع الاتصال، جاري إعادة المحاولة...")
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (stale(webSocket)) return
                val why = when {
                    response != null -> "رمز ${response.code}" + if (response.code == 404 || response.code >= 502) " - الخادم متوقف أو الرابط منتهي" else ""
                    t is java.net.UnknownHostException -> "عنوان الخادم غير موجود"
                    t is javax.net.ssl.SSLException -> "خطأ شهادة/تشفير"
                    t is java.net.SocketTimeoutException -> "انتهت المهلة"
                    else -> "لا يوجد اتصال بالخادم"
                }
                connectionDown("تعذّر الاتصال ($why)، جاري إعادة المحاولة...")
            }
        })
    }

    private fun connectionDown(message: String) {
        handler.removeCallbacks(welcomeCheck)
        socket = null
        if (!running) return
        listener.onPeerState(PeerState.UNKNOWN)
        listener.onStatus(message, false)
        attempt++
        val delay = minOf(30000L, 1000L shl minOf(attempt, 5))
        handler.removeCallbacks(reconnectRunnable)
        handler.postDelayed(reconnectRunnable, delay)
    }

    /** Called when the network comes back: skip the backoff wait and reconnect right away. */
    fun reconnectNow() {
        if (!running || socket != null) return
        attempt = 0
        handler.removeCallbacks(reconnectRunnable)
        handler.post(reconnectRunnable)
    }

    fun sendWavePacket(packet: WaveMessagePacket): Boolean {
        return socket?.send(gson.toJson(packet)) ?: false
    }

    fun disconnect() {
        running = false
        generation++
        handler.removeCallbacks(welcomeCheck)
        handler.removeCallbacks(reconnectRunnable)
        socket?.close(1000, "User left private room")
        socket = null
    }
}
