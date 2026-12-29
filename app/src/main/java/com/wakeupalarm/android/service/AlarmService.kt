package com.wakeupalarm.android.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.net.toUri
import com.wakeupalarm.android.AlarmActivity
import com.wakeupalarm.android.R
import com.wakeupalarm.android.data.Alarm
import com.wakeupalarm.android.data.AlarmDatabase
import com.wakeupalarm.android.data.Settings
import com.wakeupalarm.android.receiver.AlarmReceiver
import com.wakeupalarm.android.util.AlarmScheduler
import com.wakeupalarm.android.util.AlarmTimeCalculator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.time.Duration.Companion.milliseconds

class AlarmService : Service() {
    private val mediaLock = Any()
    private var mediaPlayer: MediaPlayer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var vibrator: Vibrator? = null
    private var volumeRampJob: Job? = null
    private var alarmJob: Job? = null

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val channelId = "alarm_channel"
    private val notificationId = 1001

    private val autoDismissHandler = Handler(Looper.getMainLooper())
    private var currentAlarmId: Int = -1
    private var previousStreamVolume: Int = -1

    private val autoDismissRunnable = Runnable {
        if (currentAlarmId != -1) {
            val dismissIntent = Intent(applicationContext, AlarmReceiver::class.java).apply {
                action = AlarmReceiver.ACTION_DISMISS
                putExtra(AlarmScheduler.EXTRA_ALARM_ID, currentAlarmId)
            }
            sendBroadcast(dismissIntent)
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val alarmId = intent?.getIntExtra(AlarmScheduler.EXTRA_ALARM_ID, -1) ?: -1
        currentAlarmId = alarmId

        val initialNotification = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .build()

        ServiceCompat.startForeground(
            this,
            notificationId,
            initialNotification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )

        if (alarmId != -1) {
            _activeAlarmId.value = alarmId
            startAlarm(alarmId)
        } else {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        val notificationManager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            channelId,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = getString(R.string.notification_channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(null, null)
            enableVibration(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    private fun startAlarm(alarmId: Int) {
        alarmJob?.cancel()
        stopPlaybackAndVibration()

        alarmJob = serviceScope.launch {
            val db = AlarmDatabase.getInstance(applicationContext)
            val alarm = db.alarmDao().getAlarmById(alarmId)
            if (alarm == null) {
                stopSelf()
                return@launch
            }

            var settings = db.alarmDao().getSettings().firstOrNull() ?: Settings()

            if (AlarmTimeCalculator.isDateInVacation(LocalDate.now(), settings)) {
                if (alarm.repeatDays.isNotEmpty()) {
                    AlarmScheduler(applicationContext).schedule(alarm, settings)
                } else {
                    db.alarmDao().updateAlarm(alarm.copy(isEnabled = false, currentSnoozeCount = 0))
                }
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return@launch
            }

            val isSnoozeRing = alarm.currentSnoozeCount > 0
            if (!isSnoozeRing && settings.snoozeMusicPlaybackPosition != 0) {
                settings = settings.copy(snoozeMusicPlaybackPosition = 0)
                db.alarmDao().updateSettings(settings)
            }

            autoDismissHandler.removeCallbacks(autoDismissRunnable)
            autoDismissHandler.postDelayed(autoDismissRunnable, AUTO_DISMISS_TIMEOUT_MS)

            showNotificationAndLaunchActivity(alarm, settings)
            playMusic(settings, isSnoozeRing)
            if (settings.globalVibrate) startVibration()
        }
    }

    @SuppressLint("UseFullScreenIntent")
    private fun showNotificationAndLaunchActivity(alarm: Alarm, settings: Settings) {
        val fullScreenIntent = Intent(this, AlarmActivity::class.java).apply {
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            alarm.id,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val dismissIntent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_DISMISS
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        val dismissPendingIntent = PendingIntent.getBroadcast(
            this,
            alarm.id * 10 + 1,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val snoozeIntent = Intent(this, AlarmReceiver::class.java).apply {
            action = AlarmReceiver.ACTION_SNOOZE
            putExtra(AlarmScheduler.EXTRA_ALARM_ID, alarm.id)
        }
        val snoozePendingIntent = PendingIntent.getBroadcast(
            this,
            alarm.id * 10 + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val canSnooze = alarm.currentSnoozeCount < settings.defaultMaxSnoozes

        val builder = NotificationCompat.Builder(this, channelId)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(getString(R.string.notification_text))
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(fullScreenPendingIntent)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setOngoing(true)
            .addAction(0, getString(R.string.btn_dismiss), dismissPendingIntent)

        if (canSnooze) {
            builder.addAction(0, getString(R.string.btn_snooze), snoozePendingIntent)
        }

        val notificationManager = getSystemService(NotificationManager::class.java)
        notificationManager?.notify(notificationId, builder.build())

        try {
            startActivity(fullScreenIntent)
        } catch (_: Exception) {
            // Background activity launch may be blocked on Android 14+; the full-screen intent
            // notification and contentIntent handle launching AlarmActivity.
        }
    }

    private fun playMusic(settings: Settings, isSnoozeRing: Boolean) {
        val alarmAudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()

        val audioManager = getSystemService(AudioManager::class.java)
        if (audioManager != null) {
            try {
                val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                    .setAudioAttributes(alarmAudioAttributes)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
                audioManager.requestAudioFocus(focusRequest)
                synchronized(mediaLock) {
                    audioFocusRequest = focusRequest
                }

                val currentVol = audioManager.getStreamVolume(AudioManager.STREAM_ALARM)
                if (previousStreamVolume == -1) {
                    previousStreamVolume = currentVol
                }
                val maxStreamVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_ALARM)
                audioManager.setStreamVolume(AudioManager.STREAM_ALARM, maxStreamVol, 0)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        val startVolFraction = (settings.startVolume / 100f).coerceIn(0.0f, 1.0f)
        val targetVolFraction = (settings.globalVolume / 100f).coerceIn(startVolFraction, 1.0f)
        val durationMs = settings.gradualIncreaseSeconds * 1000L
        val intervalMs = 500L
        val steps = if (durationMs > 0) (durationMs / intervalMs).toInt() else 0
        val initialVolFraction = if (steps > 0) startVolFraction else targetVolFraction

        val defaultUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)

        val customUri = settings.globalMusicUri?.toUri()
        val seekPosition = if (isSnoozeRing) settings.snoozeMusicPlaybackPosition else 0

        try {
            val player = MediaPlayer().apply {
                setAudioAttributes(alarmAudioAttributes)
                setWakeMode(applicationContext, PowerManager.PARTIAL_WAKE_LOCK)

                var setSuccess = false
                if (customUri != null) {
                    try {
                        setDataSource(applicationContext, customUri)
                        setSuccess = true
                    } catch (e: Exception) {
                        e.printStackTrace()
                    }
                }

                if (!setSuccess && defaultUri != null) {
                    reset()
                    setDataSource(applicationContext, defaultUri)
                }

                isLooping = true
                setVolume(initialVolFraction, initialVolFraction)
                prepare()

                if (isSnoozeRing && seekPosition > 0 && seekPosition < (duration - 2000)) {
                    seekTo(seekPosition)
                }

                start()
            }

            synchronized(mediaLock) {
                mediaPlayer = player
            }

            if (steps > 0) {
                volumeRampJob = serviceScope.launch {
                    for (i in 1..steps) {
                        delay(intervalMs.milliseconds)
                        val progress = i.toFloat() / steps
                        val currentVol = startVolFraction + progress * (targetVolFraction - startVolFraction)
                        synchronized(mediaLock) {
                            try {
                                mediaPlayer?.setVolume(currentVol, currentVol)
                            } catch (_: IllegalStateException) {
                                // MediaPlayer was released while ramping.
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun startVibration() {
        val vibratorManager = getSystemService(VibratorManager::class.java)
        val activeVibrator = vibratorManager?.defaultVibrator ?: return
        vibrator = activeVibrator
        val pattern = longArrayOf(0, 500, 500)
        val waveform = VibrationEffect.createWaveform(pattern, 0)
        val attributes = VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_ALARM)
            .build()
        activeVibrator.vibrate(waveform, attributes)
    }

    private fun getPlaybackPositionInternal(): Int {
        synchronized(mediaLock) {
            return try {
                val mp = mediaPlayer
                if (mp != null && mp.isPlaying) {
                    val currentPos = mp.currentPosition
                    val trackDuration = mp.duration
                    if (trackDuration > 0 && (trackDuration - currentPos > 2000)) currentPos else 0
                } else {
                    0
                }
            } catch (_: Exception) {
                0
            }
        }
    }

    private fun stopPlaybackAndVibration() {
        volumeRampJob?.cancel()
        volumeRampJob = null

        val focusToAbandon: AudioFocusRequest?
        synchronized(mediaLock) {
            try {
                if (mediaPlayer?.isPlaying == true) {
                    mediaPlayer?.stop()
                }
                mediaPlayer?.release()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            mediaPlayer = null
            focusToAbandon = audioFocusRequest
            audioFocusRequest = null
        }

        if (focusToAbandon != null) {
            val audioManager = getSystemService(AudioManager::class.java)
            try {
                audioManager?.abandonAudioFocusRequest(focusToAbandon)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        try {
            vibrator?.cancel()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        vibrator = null
    }

    override fun onDestroy() {
        super.onDestroy()
        if (activeInstance === this) {
            activeInstance = null
        }
        _activeAlarmId.value = null
        _dismissUiEvent.tryEmit(Unit)

        autoDismissHandler.removeCallbacks(autoDismissRunnable)
        alarmJob?.cancel()
        stopPlaybackAndVibration()

        if (previousStreamVolume != -1) {
            val audioManager = getSystemService(AudioManager::class.java)
            try {
                audioManager?.setStreamVolume(AudioManager.STREAM_ALARM, previousStreamVolume, 0)
            } catch (e: Exception) {
                e.printStackTrace()
            }
            previousStreamVolume = -1
        }

        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val AUTO_DISMISS_TIMEOUT_MS = 10 * 60 * 1000L

        @Volatile
        private var activeInstance: AlarmService? = null

        private val _activeAlarmId = MutableStateFlow<Int?>(null)
        val activeAlarmId: StateFlow<Int?> = _activeAlarmId.asStateFlow()

        private val _dismissUiEvent = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val dismissUiEvent: SharedFlow<Unit> = _dismissUiEvent.asSharedFlow()

        /**
         * Safely reads the current media playback position from the active [AlarmService]
         * before stopping it on snooze, avoiding async races with [onDestroy].
         */
        fun capturePlaybackPosition(): Int {
            return activeInstance?.getPlaybackPositionInternal() ?: 0
        }
    }
}
