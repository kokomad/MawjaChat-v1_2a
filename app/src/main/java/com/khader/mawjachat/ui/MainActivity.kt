package com.khader.mawjachat.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.khader.mawjachat.R
import com.khader.mawjachat.data.Prefs
import com.khader.mawjachat.databinding.ActivityMainBinding

class MainActivity : BaseActivity() {

    private lateinit var binding: ActivityMainBinding
    private val REQ_PERMISSIONS = 101

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        checkAndRequestPermissions()

        // saved usernames
        binding.etSenderName.setText(Prefs.lastSender(this))
        binding.etReceiverName.setText(Prefs.lastReceiver(this))
        binding.etSharedCode.setText(Prefs.lastCode(this))

        binding.etReceiverName.threshold = 0
        binding.etReceiverName.setDropDownBackgroundResource(R.drawable.bg_dropdown)
        binding.etReceiverName.setOnClickListener { binding.etReceiverName.showDropDown() }
        binding.etReceiverName.setOnFocusChangeListener { _, focused ->
            if (focused && Prefs.contacts(this).isNotEmpty()) binding.etReceiverName.showDropDown()
        }

        binding.btnSettings.setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }

        binding.btnConnectRoom.setOnClickListener {
            val sender = binding.etSenderName.text.toString().trim()
            val receiver = binding.etReceiverName.text.toString().trim()
            val code = binding.etSharedCode.text.toString().trim()

            if (sender.isEmpty() || receiver.isEmpty() || code.isEmpty()) {
                Toast.makeText(this, "يرجى إدخال اسم المرسل واسم المستقبل والكود المشترك", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (sender.equals(receiver, ignoreCase = true)) {
                Toast.makeText(this, "اسمك واسم المستقبل يجب أن يكونا مختلفين", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                checkAndRequestPermissions()
                Toast.makeText(this, "يرجى منح صلاحية الميكروفون أولاً", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            Prefs.saveLast(this, sender, receiver, code)

            startActivity(Intent(this, ChatActivity::class.java).apply {
                putExtra("SENDER_NAME", sender)
                putExtra("RECEIVER_NAME", receiver)
                putExtra("SHARED_CODE", code)
            })
        }
    }

    override fun onResume() {
        super.onResume()
        binding.etReceiverName.setAdapter(
            ArrayAdapter(this, android.R.layout.simple_dropdown_item_1line, Prefs.contacts(this))
        )
        if (Prefs.consumeNameTaken(this)) {
            binding.etSenderName.error = "هذا الاسم مستخدم من شخص آخر، اختر اسماً مختلفاً"
            binding.etSenderName.requestFocus()
        }
    }

    private fun checkAndRequestPermissions() {
        val needed = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.MODIFY_AUDIO_SETTINGS
        )
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, missing.toTypedArray(), REQ_PERMISSIONS)
        }
    }
}
