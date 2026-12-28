package com.liveffku.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Environment
import android.os.IBinder
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.InternalAudioSource
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.audio.MixAudioSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class StreamService : Service(), ConnectChecker {

    companion object {
        const val ACTION_START = "com.liveffku.app.ACTION_START"
        const val ACTION_STOP = "com.liveffku.app.ACTION_STOP"
        const val ACTION_AUDIO_MIC = "com.liveffku.app.ACTION_AUDIO_MIC"
        const val ACTION_AUDIO_INTERNAL = "com.liveffku.app.ACTION_AUDIO_INTERNAL"
        const val ACTION_AUDIO_MIX = "com.liveffku.app.ACTION_AUDIO_MIX"
        const val ACTION_TOGGLE_MUTE = "com.liveffku.app.ACTION_TOGGLE_MUTE"
        const val ACTION_TOGGLE_RECORD = "com.liveffku.app.ACTION_TOGGLE_RECORD"

        const val EXTRA_URL = "extra_url"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"

        private const val CHANNEL_ID = "live_ff_channel"
        private const val NOTIF_ID = 101

        @Volatile
        var currentStatus: String = "Siap"
    }

    private var genericStream: GenericStream? = null
    private var activeProjection: MediaProjection? = null
    private var isMicMuted: Boolean = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForeground(NOTIF_ID, createNotification("Memulai siaran layar..."))
                val url = intent.getStringExtra(EXTRA_URL).orEmpty()
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_DATA)
                }
                if (url.isNotEmpty() && data != null) {
                    startScreenStream(url, resultCode, data)
                }
            }
            ACTION_STOP -> {
                stopScreenStream()
                stopSelf()
            }
            ACTION_AUDIO_MIC -> {
                runCatching {
                    genericStream?.changeAudioSource(MicrophoneSource())
                    updateNotification("Audio: Mikrofon")
                }
            }
            ACTION_AUDIO_INTERNAL -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activeProjection?.let { projection ->
                        runCatching {
                            genericStream?.changeAudioSource(InternalAudioSource(projection))
                            updateNotification("Audio: Suara Game Internal")
                        }
                    }
                }
            }
            ACTION_AUDIO_MIX -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    activeProjection?.let { projection ->
                        runCatching {
                            genericStream?.changeAudioSource(MixAudioSource(projection))
                            updateNotification("Audio: Mic + Suara Game")
                        }
                    }
                }
            }
            ACTION_TOGGLE_MUTE -> {
                val audio = genericStream?.audioSource
                if (audio is MicrophoneSource) {
                    if (isMicMuted) audio.unMute() else audio.mute()
                    isMicMuted = !isMicMuted
                    updateNotification(if (isMicMuted) "Mikrofon dibisukan" else "Mikrofon aktif")
                } else if (audio is MixAudioSource) {
                    if (isMicMuted) audio.unMute() else audio.mute()
                    isMicMuted = !isMicMuted
                    updateNotification(if (isMicMuted) "Mikrofon dibisukan" else "Mikrofon aktif")
                }
            }
            ACTION_TOGGLE_RECORD -> {
                toggleRecord()
            }
        }
        return START_NOT_STICKY
    }

    private fun startScreenStream(url: String, resultCode: Int, data: Intent) {
        stopScreenStream()
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mediaProjection = projectionManager.getMediaProjection(resultCode, data) ?: return
        activeProjection = mediaProjection

        val audioSource = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MixAudioSource(mediaProjection)
        } else {
            MicrophoneSource()
        }

        val stream = GenericStream(
            baseContext,
            this,
            ScreenSource(baseContext, mediaProjection),
            audioSource
        )
        val audioReady = stream.prepareAudio(44100, true, 128 * 1024)
        val videoReady = stream.prepareVideo(1280, 720, 2500 * 1024, 30, 0)
        if (audioReady && videoReady) {
            stream.startStream(url)
            genericStream = stream
            isMicMuted = false
        }
    }

    private fun toggleRecord() {
        val stream = genericStream ?: return
        if (!stream.isRecording) {
            val baseDir = getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: filesDir
            if (!baseDir.exists()) baseDir.mkdirs()
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
            val outputFile = File(baseDir, "LiveFF_$timeStamp.mp4").absolutePath
            stream.startRecord(outputFile) { }
            updateNotification("Live + Rekam MP4 berjalan")
        } else {
            stream.stopRecord()
            updateNotification("Rekaman MP4 disimpan")
        }
    }

    private fun stopScreenStream() {
        genericStream?.let {
            if (it.isRecording) it.stopRecord()
            if (it.isStreaming) it.stopStream()
            it.release()
        }
        genericStream = null
        activeProjection = null
        currentStatus = "Siap"
    }

    private fun createNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live FF Ku",
                NotificationManager.IMPORTANCE_LOW
            )
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(channel)
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Live FF Ku")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
    }

    private fun updateNotification(text: String) {
        currentStatus = text
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIF_ID, createNotification(text))
    }

    override fun onDestroy() {
        stopScreenStream()
        super.onDestroy()
    }

    override fun onConnectionStarted(url: String) {
        updateNotification("Menghubungkan ke server...")
    }

    override fun onConnectionSuccess() {
        updateNotification("Live sedang berjalan")
    }

    override fun onConnectionFailed(reason: String) {
        updateNotification("Gagal terhubung: $reason")
        stopScreenStream()
    }

    override fun onNewBitrate(bitrate: Long) {}

    override fun onDisconnect() {
        updateNotification("Siaran terputus")
    }

    override fun onAuthError() {
        updateNotification("Stream key ditolak")
        stopScreenStream()
    }

    override fun onAuthSuccess() {}
}
