package com.khader.mawjachat.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.ColorStateList
import android.media.MediaPlayer
import android.os.Bundle
import android.os.Environment
import android.view.MotionEvent
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.khader.mawjachat.R
import com.khader.mawjachat.audio.AcousticWaveTranslator
import com.khader.mawjachat.audio.AudioRecorderManager
import com.khader.mawjachat.data.Prefs
import com.khader.mawjachat.databinding.ActivityChatBinding
import com.khader.mawjachat.model.WaveMessagePacket
import com.khader.mawjachat.network.ChatSession
import com.khader.mawjachat.network.PeerState
import com.khader.mawjachat.service.ConnectionService
import com.khader.mawjachat.service.NotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ChatActivity : BaseActivity(), ChatSession.UiListener {

    private lateinit var binding: ActivityChatBinding
    private lateinit var adapter: MessageAdapter
    private lateinit var recorderManager: AudioRecorderManager

    private var senderName = ""
    private var receiverName = ""
    private var sharedCode = ""

    private var mediaPlayer: MediaPlayer? = null
    private var playingId: String? = null
    private val autoQueue = ArrayDeque<WaveMessagePacket>()

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        senderName = intent.getStringExtra("SENDER_NAME") ?: "المرسل"
        receiverName = intent.getStringExtra("RECEIVER_NAME") ?: "المستقبل"
        sharedCode = intent.getStringExtra("SHARED_CODE") ?: "0000"

        binding.tvRoomTitle.text = "$senderName ⇄ $receiverName"

        ChatSession.start(applicationContext, senderName, receiverName, sharedCode)
        if (Prefs.background(this)) startConnectionService()

        adapter = MessageAdapter(
            currentUser = senderName,
            onPlayReconstructedAudio = { packet -> playPacket(packet) },
            onSaveWavFile = { packet -> exportWaveToWav(packet) },
            onDelete = { packet -> confirmDelete(packet) }
        )
        binding.rvMessages.layoutManager = LinearLayoutManager(this)
        binding.rvMessages.adapter = adapter
        adapter.setItems(ChatSession.messages)
        binding.rvMessages.scrollToPosition(maxOf(adapter.itemCount - 1, 0))

        binding.swAutoPlay.isChecked = Prefs.autoPlay(this)
        binding.swAutoPlay.setOnCheckedChangeListener { _, v -> Prefs.setAutoPlay(this, v) }
        binding.swAutoDelete.isChecked = Prefs.autoDelete(this)
        binding.swAutoDelete.setOnCheckedChangeListener { _, v -> Prefs.setAutoDelete(this, v) }

        ChatSession.attach(this)

        recorderManager = AudioRecorderManager { amp ->
            runOnUiThread { binding.liveWaveformView.addLiveAmplitude(amp) }
        }

        binding.btnChatSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnRecordHold.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    binding.tvRecordingHint.text = "جاري التقاط الصوت وتحليل الموجات..."
                    binding.btnRecordHold.recording = true
                    recorderManager.startRecording()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    binding.tvRecordingHint.text = "اضغط مطولاً للتحدث وتحويل الصوت لموجات"
                    binding.btnRecordHold.recording = false
                    val pcmBytes = recorderManager.stopRecording()
                    binding.liveWaveformView.clearLive()
                    if (pcmBytes.size > 1600) {
                        processAndSendVoice(pcmBytes)
                    } else {
                        Toast.makeText(this, "الرسالة قصيرة جداً", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
                else -> false
            }
        }
    }

    override fun onStart() {
        super.onStart()
        ChatSession.uiVisible = true
        NotificationHelper.cancelFor(this, receiverName)
    }

    override fun onStop() {
        ChatSession.uiVisible = false
        super.onStop()
    }

    private fun startConnectionService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, ConnectionService::class.java))
        } catch (_: Exception) {
        }
    }

    // ---- ChatSession.UiListener (always on the main thread) ----

    override fun onStatus(text: String, connected: Boolean) {
        binding.tvConnectionStatus.text = text
    }

    override fun onPeerState(state: PeerState) {
        val (color, label) = when (state) {
            PeerState.ONLINE -> ContextCompat.getColor(this, R.color.presence_online) to "$receiverName • متصل الآن"
            PeerState.OFFLINE -> ContextCompat.getColor(this, R.color.presence_offline) to "$receiverName • غير متصل"
            PeerState.UNKNOWN -> ContextCompat.getColor(this, R.color.presence_unknown) to "$receiverName • الحالة غير معروفة"
        }
        binding.viewPresence.backgroundTintList = ColorStateList.valueOf(color)
        binding.tvPresence.setTextColor(color)
        binding.tvPresence.text = label
    }

    override fun onMessageAdded(packet: WaveMessagePacket, incoming: Boolean) {
        adapter.addMessage(packet)
        binding.rvMessages.scrollToPosition(adapter.itemCount - 1)
        if (!incoming) return
        if (!ChatSession.uiVisible) return
        if (Prefs.autoPlay(this)) {
            autoQueue.addLast(packet)
            if (playingId == null) playNextAuto()
        } else {
            Toast.makeText(this, "رسالة موجية جديدة من ${packet.senderName}", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onMessageRemoved(messageId: String) {
        adapter.removeById(messageId)
        autoQueue.removeAll { it.messageId == messageId }
        if (playingId == messageId) {
            mediaPlayer?.release()
            mediaPlayer = null
            playingId = null
            playNextAuto()
        }
    }

    override fun onNameTaken() {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("الاسم محجوز")
            .setMessage("الاسم \"$senderName\" مستخدم من شخص آخر. اختر اسماً مختلفاً.")
            .setCancelable(false)
            .setPositiveButton("حسناً") { _, _ -> finish() }
            .show()
    }

    // ---- sending ----

    private fun processAndSendVoice(pcmBytes: ByteArray) {
        binding.tvRecordingHint.text = "جاري ترجمة الموجات (حروف، كلمات، سكون، فراغ)..."
        lifecycleScope.launch(Dispatchers.Default) {
            val packet = AcousticWaveTranslator.translatePcmToWavePacket(
                pcmBytes = pcmBytes,
                roomId = com.khader.mawjachat.network.PrivateChannelManager.generatePrivateRoomId(senderName, receiverName, sharedCode),
                senderName = senderName,
                receiverName = receiverName
            )
            withContext(Dispatchers.Main) {
                val sent = ChatSession.sendPacket(packet)
                if (!sent) {
                    Toast.makeText(this@ChatActivity, "لم تُرسل الرسالة: لا يوجد اتصال بالخادم حالياً", Toast.LENGTH_LONG).show()
                }
                binding.tvRecordingHint.text = "اضغط مطولاً للتحدث وتحويل الصوت لموجات"
            }
        }
    }

    // ---- playback / delete ----

    private fun isMine(p: WaveMessagePacket) = p.senderName.equals(senderName, ignoreCase = true)

    private fun playNextAuto() {
        val next = autoQueue.removeFirstOrNull() ?: return
        playPacket(next)
    }

    private fun playPacket(packet: WaveMessagePacket) {
        lifecycleScope.launch(Dispatchers.IO) {
            val wavFile = AcousticWaveTranslator.reconstructAudioFile(packet, cacheDir)
            withContext(Dispatchers.Main) {
                try {
                    mediaPlayer?.release()
                    playingId = packet.messageId
                    mediaPlayer = MediaPlayer().apply {
                        setDataSource(wavFile.absolutePath)
                        setOnCompletionListener { onPlaybackDone(packet) }
                        setOnErrorListener { _, _, _ ->
                            playingId = null
                            false
                        }
                        prepare()
                        start()
                    }
                } catch (e: Exception) {
                    playingId = null
                    Toast.makeText(this@ChatActivity, "خطأ في تشغيل الصوت: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun onPlaybackDone(packet: WaveMessagePacket) {
        playingId = null
        if (Prefs.autoDelete(this) && !isMine(packet)) {
            ChatSession.deleteMessage(packet.messageId)
        }
        playNextAuto()
    }

    private fun confirmDelete(packet: WaveMessagePacket) {
        AlertDialog.Builder(this)
            .setMessage("حذف هذه الرسالة نهائياً؟")
            .setPositiveButton("حذف") { _, _ -> ChatSession.deleteMessage(packet.messageId) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun exportWaveToWav(packet: WaveMessagePacket) {
        lifecycleScope.launch(Dispatchers.IO) {
            val outDir = getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: filesDir
            val wavFile = AcousticWaveTranslator.reconstructAudioFile(packet, outDir)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@ChatActivity, "تم حفظ الملف الصوتي: ${wavFile.name}", Toast.LENGTH_LONG).show()
            }
        }
    }

    override fun onDestroy() {
        ChatSession.detach(this)
        mediaPlayer?.release()
        mediaPlayer = null
        if (!Prefs.background(this) && isFinishing) ChatSession.shutdown(this)
        super.onDestroy()
    }
}
