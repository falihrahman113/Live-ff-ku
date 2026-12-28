package com.liveffku.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import com.pedro.common.ConnectChecker
import com.pedro.encoder.input.sources.audio.MicrophoneSource
import com.pedro.encoder.input.sources.video.ScreenSource
import com.pedro.library.generic.GenericStream

class StreamService : Service(), ConnectChecker {

    companion object {
        const val ACTION_START = "com.liveffku.app.ACTION_START"
        const val ACTION_STOP = "com.liveffku.app.ACTION_STOP"
        const val EXTRA_URL = "extra_url"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_data"
        private const val CHANNEL_ID = "live_ff_channel"
        private const val NOTIF_ID = 101
    }

    private var genericStream: GenericStream? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                startForeground(NOTIF_ID, createNotification())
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
        }
        return START_NOT_STICKY
    }

    private fun startScreenStream(url: String, resultCode: Int, data: Intent) {
        stopScreenStream()
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        val mediaProjection = projectionManager.getMediaProjection(resultCode, data) ?: return
        val stream = GenericStream(
            baseContext,
            this,
            ScreenSource(baseContext, mediaProjection),
            MicrophoneSource()
        )
                val audioReady = stream.prepareAudio(44100, true, 128 * 1024)

        val videoReady = stream.prepareVideo(1280, 720, 2500 * 1024, 30, 0)
        if (audioReady && videoReady) {
            stream.startStream(url)
            genericStream = stream
        }
    }

    private fun stopScreenStream() {
        genericStream?.let {
            if (it.isStreaming) it.stopStream()
            it.release()
        }
        genericStream = null
    }

    private fun createNotification(): Notification {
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
            .setContentText("Siaran layar sedang berjalan")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
    }

    override fun onDestroy() {
        stopScreenStream()
        super.onDestroy()
    }

    override fun onConnectionStarted(url: String) {}
    override fun onConnectionSuccess() {}
    override fun onConnectionFailed(reason: String) {
        stopScreenStream()
    }
    override fun onNewBitrate(bitrate: Long) {}
    override fun onDisconnect() {}
    override fun onAuthError() {
        stopScreenStream()
    }
    override fun onAuthSuccess() {}
}
