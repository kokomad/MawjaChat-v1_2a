package com.khader.mawjachat.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.khader.mawjachat.data.Prefs
import com.khader.mawjachat.databinding.ActivitySettingsBinding
import com.khader.mawjachat.network.ChatSession
import com.khader.mawjachat.service.ConnectionService

class SettingsActivity : BaseActivity() {

    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.etRelayUrl.setText(Prefs.relayUrl(this))

        binding.tvDeveloperName.text = "khader abo salha"
        binding.tvDeveloperEmail.text = "mank.hader@gmail.com"
        binding.tvDeveloperEmail.setOnClickListener {
            val emailIntent = Intent(Intent.ACTION_SENDTO).apply {
                data = Uri.parse("mailto:mank.hader@gmail.com")
                putExtra(Intent.EXTRA_SUBJECT, "تطبيق موجة شات - MawjaChat")
            }
            try {
                startActivity(emailIntent)
            } catch (_: Exception) {
                Toast.makeText(this, "mank.hader@gmail.com", Toast.LENGTH_SHORT).show()
            }
        }

        // themes
        binding.btnThemeCyan.setOnClickListener { changeTheme(0) }
        binding.btnThemeRed.setOnClickListener { changeTheme(1) }
        binding.btnThemeCrimson.setOnClickListener { changeTheme(2) }

        // background connection (needed for notifications while the app is closed)
        binding.swBackground.isChecked = Prefs.background(this)
        binding.swBackground.setOnCheckedChangeListener { _, checked ->
            Prefs.setBackground(this, checked)
            if (checked) {
                if (ChatSession.isActive) {
                    try {
                        ContextCompat.startForegroundService(this, Intent(this, ConnectionService::class.java))
                    } catch (_: Exception) {
                    }
                }
            } else {
                stopService(Intent(this, ConnectionService::class.java))
            }
        }

        binding.btnSaveSettings.setOnClickListener {
            val url = binding.etRelayUrl.text.toString().trim()
            if (!url.startsWith("ws://") && !url.startsWith("wss://")) {
                Toast.makeText(this, "الرابط يجب أن يبدأ بـ ws:// أو wss://", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val changed = url != Prefs.relayUrl(this)
            Prefs.setRelayUrl(this, url)
            if (changed && ChatSession.isActive) ChatSession.restart(applicationContext)
            Toast.makeText(this, "تم حفظ الإعدادات بنجاح", Toast.LENGTH_SHORT).show()
            finish()
        }

        binding.btnBack.setOnClickListener { finish() }
    }

    private fun changeTheme(index: Int) {
        if (ThemeManager.index(this) == index) return
        ThemeManager.setIndex(this, index)
        recreate()
    }
}
