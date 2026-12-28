package com.liveffku.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var urlInput: EditText
    private lateinit var statusText: TextView

    private val captureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val intent = Intent(this, StreamService::class.java).apply {
                action = StreamService.ACTION_START
                putExtra(StreamService.EXTRA_URL, urlInput.text.toString().trim())
                putExtra(StreamService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(StreamService.EXTRA_DATA, data)
            }
            ContextCompat.startForegroundService(this, intent)
            statusText.text = "Status: Siaran berjalan, silakan buka Free Fire"
        } else {
            Toast.makeText(this, "Izin rekam layar ditolak", Toast.LENGTH_SHORT).show()
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted[Manifest.permission.RECORD_AUDIO] == true) {
            requestScreenCapture()
        } else {
            Toast.makeText(this, "Izin mikrofon wajib diaktifkan", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 96, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Live FF Ku"
            textSize = 24f
        }

        urlInput = EditText(this).apply {
            hint = "rtmp://https://youtube.com"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        }

        val startBtn = Button(this).apply {
            text = "Mulai Live FF"
            setOnClickListener {
                val url = urlInput.text.toString().trim()
                if (!url.startsWith("rtmp://") && !url.startsWith("rtmps://")) {
                    Toast.makeText(
                        this@MainActivity,
                        "Isi URL diawali rtmp:// atau rtmps://",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@setOnClickListener
                }
                checkPermissionsAndStart()
            }
        }

        val stopBtn = Button(this).apply {
            text = "Stop Live"
            setOnClickListener {
                val intent = Intent(this@MainActivity, StreamService::class.java).apply {
                    action = StreamService.ACTION_STOP
                }
                startService(intent)
                statusText.text = "Status: Siaran dihentikan"
            }
        }

        statusText = TextView(this).apply {
            text = "Status: Siap"
            setPadding(0, 32, 0, 0)
        }

        layout.addView(title)
        layout.addView(urlInput)
        layout.addView(startBtn)
        layout.addView(stopBtn)
        layout.addView(statusText)
        setContentView(layout)
    }

    private fun checkPermissionsAndStart() {
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.POST_NOTIFICATIONS)
        }

        if (needed.isEmpty()) {
            requestScreenCapture()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun requestScreenCapture() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        captureLauncher.launch(manager.createScreenCaptureIntent())
    }
}
