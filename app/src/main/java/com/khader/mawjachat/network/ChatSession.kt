package com.khader.mawjachat.network

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import com.khader.mawjachat.data.MessageStore
import com.khader.mawjachat.data.Prefs
import com.khader.mawjachat.model.WaveMessagePacket
import com.khader.mawjachat.model.isValid
import com.khader.mawjachat.service.ConnectionService
import com.khader.mawjachat.service.NotificationHelper
import java.io.File
import java.util.concurrent.Executors

/**
 * Lives as long as the process, so the connection and the messages survive when the chat
 * screen is closed. The foreground service keeps the process (and the socket) alive.
 * All state is touched on the main thread only.
 */
object ChatSession : PrivateChannelManager.Listener {

    interface UiListener {
        fun onStatus(text: String, connected: Boolean)
        fun onPeerState(state: PeerState)
        fun onMessageAdded(packet: WaveMessagePacket, incoming: Boolean)
        fun onMessageRemoved(messageId: String)
        fun onNameTaken()
    }

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()

    private var appContext: Context? = null
    private var manager: PrivateChannelManager? = null
    private var store: MessageStore? = null

    var sender = ""
        private set
    var receiver = ""
        private set
    var code = ""
        private set

    var uiVisible = false
    private var ui: UiListener? = null
    private var lastStatus = "جاري الاتصال..."
    private var lastConnected = false
    private var lastPeer = PeerState.UNKNOWN

    val messages = mutableListOf<WaveMessagePacket>()
    val isActive: Boolean get() = manager != null

    private var netCallbackRegistered = false
    private val netCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            main.post { manager?.reconnectNow() }
        }
    }

    private fun watchNetwork(app: Context) {
        if (netCallbackRegistered) return
        try {
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.registerDefaultNetworkCallback(netCallback)
            netCallbackRegistered = true
        } catch (_: Exception) {
        }
    }

    fun attach(listener: UiListener) {
        ui = listener
        listener.onStatus(lastStatus, lastConnected)
        listener.onPeerState(lastPeer)
    }

    fun detach(listener: UiListener) {
        if (ui === listener) ui = null
    }

    fun start(ctx: Context, s: String, r: String, c: String) {
        appContext = ctx.applicationContext
        val app = ctx.applicationContext
        if (manager != null && sender.equals(s, true) && receiver.equals(r, true) && code == c) return
        stop()
        sender = s
        receiver = r
        code = c
        lastStatus = "جاري الاتصال..."
        lastConnected = false
        lastPeer = PeerState.UNKNOWN

        val m = PrivateChannelManager(s, r, c, Prefs.relayUrl(app), Prefs.deviceId(app), this)
        manager = m
        val st = MessageStore(app, m.roomId)
        store = st
        messages.clear()
        messages.addAll(st.loadAll().filter { it.isValid() })
        Prefs.saveSession(app, s, r, c)
        m.connect()
        watchNetwork(app)
    }

    fun restart(ctx: Context) {
        val s = sender
        val r = receiver
        val c = code
        if (manager == null) return
        stop()
        start(ctx, s, r, c)
    }

    private fun stop() {
        manager?.disconnect()
        manager = null
        store = null
        messages.clear()
        appContext?.let { Prefs.clearSession(it) }
    }

    fun shutdown(ctx: Context) {
        stop()
        val app = ctx.applicationContext
        app.stopService(Intent(app, ConnectionService::class.java))
    }

    // ---- sending / deleting ----

    fun sendPacket(packet: WaveMessagePacket): Boolean {
        val ok = manager?.sendWavePacket(packet) ?: false
        addMessage(packet, incoming = false)
        return ok
    }

    private fun addMessage(p: WaveMessagePacket, incoming: Boolean) {
        if (messages.any { it.messageId == p.messageId }) return
        messages.add(p)
        val st = store
        io.execute { st?.save(p) }
        ui?.onMessageAdded(p, incoming)
    }

    fun deleteMessage(id: String) {
        messages.removeAll { it.messageId == id }
        val st = store
        val cache = appContext?.cacheDir
        io.execute {
            st?.delete(id)
            if (cache != null) File(cache, "mawja_$id.wav").delete()
        }
        ui?.onMessageRemoved(id)
    }

    // ---- PrivateChannelManager.Listener (called from network threads) ----

    override fun onStatus(text: String, connected: Boolean) {
        main.post {
            lastStatus = text
            lastConnected = connected
            ui?.onStatus(text, connected)
        }
    }

    override fun onPeerState(state: PeerState) {
        main.post {
            lastPeer = state
            ui?.onPeerState(state)
        }
    }

    override fun onPacket(packet: WaveMessagePacket) {
        main.post {
            if (manager == null) return@post
            addMessage(packet, incoming = true)
            val app = appContext
            if (!uiVisible && app != null) {
                NotificationHelper.notifyIncoming(app, packet, sender, receiver, code)
            }
        }
    }

    override fun onNameTaken() {
        main.post {
            val app = appContext
            manager?.disconnect()
            manager = null
            store = null
            if (app != null) {
                Prefs.setNameTaken(app, true)
                Prefs.clearSession(app)
                app.stopService(Intent(app, ConnectionService::class.java))
            }
            ui?.onNameTaken()
        }
    }
}
