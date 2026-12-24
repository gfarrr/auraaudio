package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.core.app.NotificationCompat
import androidx.media.session.MediaButtonReceiver
import androidx.compose.ui.graphics.toArgb
import com.example.MainActivity

class MusicService : Service() {

    private val binder = MusicBinder()
    private var mediaSession: MediaSessionCompat? = null
    private var wakeLock: PowerManager.WakeLock? = null

    private fun acquireWakeLock() {
        if (wakeLock == null) {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            wakeLock = powerManager?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "AuraAudio::PlaybackWakeLock"
            )?.apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.let {
            if (!it.isHeld) {
                try {
                    it.acquire(24 * 60 * 60 * 1000L) // 24 hours lock while playing
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let {
            if (it.isHeld) {
                try {
                    it.release()
                } catch (e: Exception) {
                    // Ignore
                }
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "aura_music_playback"
        const val NOTIFICATION_ID = 1001

        const val ACTION_PLAY_PAUSE = "com.example.aura.ACTION_PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.aura.ACTION_NEXT"
        const val ACTION_PREVIOUS = "com.example.aura.ACTION_PREVIOUS"
        const val ACTION_STOP = "com.example.aura.ACTION_STOP"
        const val ACTION_SEEK_TO = "com.example.aura.ACTION_SEEK_TO"

        var onServiceAction: ((action: String, extraParam: Long?) -> Unit)? = null
    }

    inner class MusicBinder : Binder() {
        fun getService(): MusicService = this@MusicService
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        initMediaSession()
        startInitialForeground()
    }

    private var isForegroundServiceRunning = false

    private fun startInitialForeground() {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentPendingIntent = PendingIntent.getActivity(this, 0, openAppIntent, pendingIntentFlags)

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("AuraAudio")
            .setContentText("Siap memutar musik")
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            isForegroundServiceRunning = true
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun initMediaSession() {
        val mediaButtonReceiverIntent = Intent(Intent.ACTION_MEDIA_BUTTON, null, this, MediaButtonReceiver::class.java)
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val mediaButtonPendingIntent = PendingIntent.getBroadcast(this, 0, mediaButtonReceiverIntent, pendingIntentFlags)

        mediaSession = MediaSessionCompat(this, "AuraAudioMediaSession").apply {
            setMediaButtonReceiver(mediaButtonPendingIntent)
            setFlags(
                MediaSessionCompat.FLAG_HANDLES_MEDIA_BUTTONS or
                        MediaSessionCompat.FLAG_HANDLES_TRANSPORT_CONTROLS
            )

            setCallback(object : MediaSessionCompat.Callback() {
                override fun onPlay() {
                    onServiceAction?.invoke(ACTION_PLAY_PAUSE, null)
                }

                override fun onPause() {
                    onServiceAction?.invoke(ACTION_PLAY_PAUSE, null)
                }

                override fun onSkipToNext() {
                    onServiceAction?.invoke(ACTION_NEXT, null)
                }

                override fun onSkipToPrevious() {
                    onServiceAction?.invoke(ACTION_PREVIOUS, null)
                }

                override fun onSeekTo(pos: Long) {
                    onServiceAction?.invoke(ACTION_SEEK_TO, pos)
                }

                override fun onStop() {
                    onServiceAction?.invoke(ACTION_STOP, null)
                }

                override fun onMediaButtonEvent(mediaButtonEvent: Intent?): Boolean {
                    return super.onMediaButtonEvent(mediaButtonEvent)
                }
            })

            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startInitialForeground()
        try {
            MediaButtonReceiver.handleIntent(mediaSession, intent)
        } catch (e: Exception) {
            // Ignore
        }

        intent?.action?.let { action ->
            when (action) {
                ACTION_STOP -> {
                    stopForegroundService()
                    stopSelf()
                }
                ACTION_PLAY_PAUSE, ACTION_NEXT, ACTION_PREVIOUS -> {
                    onServiceAction?.invoke(action, null)
                }
                ACTION_SEEK_TO -> {
                    val pos = intent.getLongExtra("extra_pos", -1L)
                    if (pos >= 0) {
                        onServiceAction?.invoke(action, pos)
                    }
                }
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (mediaSession?.controller?.playbackState?.state != PlaybackStateCompat.STATE_PLAYING) {
            stopForegroundService()
            stopSelf()
        }
    }

    override fun onBind(intent: Intent?): IBinder = binder

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val name = "AuraAudio Pemutar Musik"
            val descriptionText = "Kontrol notifikasi & lockscreen pemutar musik"
            val importance = NotificationManager.IMPORTANCE_LOW
            val channel = NotificationChannel(CHANNEL_ID, name, importance).apply {
                description = descriptionText
                setShowBadge(false)
            }
            val notificationManager: NotificationManager =
                getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    fun updateNotification(
        title: String,
        artist: String,
        album: String = "AuraAudio Album",
        durationMs: Long = 0L,
        currentPosMs: Long = 0L,
        isPlaying: Boolean,
        artworkBitmap: Bitmap? = null
    ) {
        val session = mediaSession ?: return

        val validDuration = if (durationMs > 0) durationMs else -1L
        // 1. Update MediaMetadata for system & lockscreen
        val metadataBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, artist)
            .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, album)
            .putLong(MediaMetadataCompat.METADATA_KEY_DURATION, validDuration)

        if (artworkBitmap != null) {
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, artworkBitmap)
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_ART, artworkBitmap)
            metadataBuilder.putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, artworkBitmap)
        }

        session.setMetadata(metadataBuilder.build())

        // 2. Update PlaybackState
        val state = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val actions = PlaybackStateCompat.ACTION_PLAY or
                PlaybackStateCompat.ACTION_PAUSE or
                PlaybackStateCompat.ACTION_PLAY_PAUSE or
                PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
                PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
                PlaybackStateCompat.ACTION_SEEK_TO or
                PlaybackStateCompat.ACTION_STOP

        val safePosition = currentPosMs.coerceIn(0L, if (validDuration > 0) validDuration else Long.MAX_VALUE)
        val playbackState = PlaybackStateCompat.Builder()
            .setActions(actions)
            .setState(state, safePosition, if (isPlaying) 1.0f else 0.0f, SystemClock.elapsedRealtime())
            .build()

        session.setPlaybackState(playbackState)

        // 3. Pending Intents for notification controls
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val contentPendingIntent = PendingIntent.getActivity(this, 0, openAppIntent, pendingIntentFlags)

        val prevIntent = Intent(this, MusicService::class.java).apply { action = ACTION_PREVIOUS }
        val prevPending = PendingIntent.getService(this, 101, prevIntent, pendingIntentFlags)

        val playPauseIntent = Intent(this, MusicService::class.java).apply { action = ACTION_PLAY_PAUSE }
        val playPausePending = PendingIntent.getService(this, 102, playPauseIntent, pendingIntentFlags)

        val nextIntent = Intent(this, MusicService::class.java).apply { action = ACTION_NEXT }
        val nextPending = PendingIntent.getService(this, 103, nextIntent, pendingIntentFlags)

        val stopIntent = Intent(this, MusicService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(this, 104, stopIntent, pendingIntentFlags)

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val playPauseTitle = if (isPlaying) "Jeda" else "Putar"

        val monetBgColorInt = if (artworkBitmap != null) {
            com.example.util.MonetColorExtractor.extractPaletteFromBitmap(artworkBitmap).backgroundColor.toArgb()
        } else {
            com.example.util.MonetColorExtractor.DefaultPalette.backgroundColor.toArgb()
        }

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(artist)
            .setSubText("AuraAudio Lossless Player")
            .setContentIntent(contentPendingIntent)
            .setDeleteIntent(stopPending)
            .setOngoing(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setColor(monetBgColorInt)
            .setColorized(true)
            .addAction(android.R.drawable.ic_media_previous, "Sebelumnya", prevPending)
            .addAction(playPauseIcon, playPauseTitle, playPausePending)
            .addAction(android.R.drawable.ic_media_next, "Selanjutnya", nextPending)
            .setStyle(
                androidx.media.app.NotificationCompat.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
            .apply {
                if (artworkBitmap != null) {
                    setLargeIcon(artworkBitmap)
                }
            }
            .build()

        // Manage CPU wakelock for smooth background playback
        if (isPlaying) {
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (!isForegroundServiceRunning) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }
                isForegroundServiceRunning = true
            } catch (e: Exception) {
                notificationManager.notify(NOTIFICATION_ID, notification)
            }
        } else {
            // Already in foreground. Updating directly via notificationManager avoids teardown flicker
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    fun stopForegroundService() {
        releaseWakeLock()
        mediaSession?.isActive = false
        isForegroundServiceRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    override fun onDestroy() {
        releaseWakeLock()
        mediaSession?.apply {
            isActive = false
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
