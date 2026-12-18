package com.findphone.whistle

import android.app.*
import android.content.*
import android.content.pm.ServiceInfo
import android.media.*
import android.os.*
import android.hardware.camera2.CameraManager
import kotlin.math.*

class WhistleService : Service() {

    private var recorder: AudioRecord? = null
    private var running = false
    private var alarm: ToneGenerator? = null
    private var alarmStarted = false
    private var torchOn = false
    private var lastFlash = 0L
    private var cameraId: String? = null

    private val sampleRate = 44100

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        createNotification()

        if (!running) {
            running = true
            Thread {
                listen()
            }.start()
        }

        return START_STICKY
    }

    private fun createNotification() {
        val channel = "whistle_channel"

        if (Build.VERSION.SDK_INT >= 26) {
            val notificationChannel = NotificationChannel(
                channel,
                "Поиск свиста",
                NotificationManager.IMPORTANCE_LOW
            )

            getSystemService(NotificationManager::class.java)
                .createNotificationChannel(notificationChannel)
        }

        val builder = if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, channel)
        } else {
            Notification.Builder(this)
        }

        val notification = builder
            .setContentTitle("Найди телефон по свисту")
            .setContentText("Микрофон слушает окружающие звуки")
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .build()

        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                1,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(1, notification)
        }
    }

    private fun listen() {
        val minBuffer = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )

        if (minBuffer <= 0) {
            stopSelf()
            return
        }

        val buffer = ShortArray(2048)

        try {
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuffer, buffer.size * 2)
            )

            val audio = recorder ?: return

            if (audio.state != AudioRecord.STATE_INITIALIZED) {
                stopSelf()
                return
            }

            audio.startRecording()

            var detections = 0

            while (running) {
                val count = audio.read(
                    buffer,
                    0,
                    buffer.size
                )

                if (count != buffer.size) {
                    continue
                }

                if (isWhistle(buffer)) {
                    detections++
                } else {
                    detections = 0
                }

                if (detections >= 3) {
                    startAlarm()
                    flashLight()
                }

                Thread.sleep(30)
            }

        } catch (e: Exception) {
            stopSelf()
        }
    }

    private fun isWhistle(samples: ShortArray): Boolean {
        var total = 0.0

        for (sample in samples) {
            total += sample.toDouble() * sample.toDouble()
        }

        val rms = sqrt(total / samples.size)

        if (rms < 700) {
            return false
        }

        var strongest = 0.0

        for (frequency in 1500..3500 step 50) {
            val omega = 2.0 * PI * frequency / sampleRate
            val coeff = 2.0 * cos(omega)

            var s1 = 0.0
            var s2 = 0.0

            for (sample in samples) {
                val s0 = sample.toDouble() + coeff * s1 - s2
                s2 = s1
                s1 = s0
            }

            val power =
                s1 * s1 + s2 * s2 - coeff * s1 * s2

            if (power > strongest) {
                strongest = power
            }
        }

        return strongest > total * samples.size * 0.12
    }

    private fun startAlarm() {
        if (alarmStarted) {
            return
        }

        alarmStarted = true

        try {
            alarm = ToneGenerator(
                AudioManager.STREAM_ALARM,
                100
            )

            alarm?.startTone(
                ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD,
                30000
            )
        } catch (_: Exception) {
        }

        try {
            val vibrator =
                getSystemService(Vibrator::class.java)

            if (Build.VERSION.SDK_INT >= 26) {
                vibrator?.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 500, 300),
                        0
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator?.vibrate(
                    longArrayOf(0, 500, 300),
                    0
                )
            }
        } catch (_: Exception) {
        }
    }

    private fun flashLight() {
        if (System.currentTimeMillis() - lastFlash < 500) {
            return
        }

        lastFlash = System.currentTimeMillis()

        try {
            val manager =
                getSystemService(CameraManager::class.java)

            if (cameraId == null) {
                cameraId = manager.cameraIdList.firstOrNull {
                    manager.getCameraCharacteristics(it)
                        .get(
                            android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE
                        ) == true
                }
            }

            cameraId?.let {
                torchOn = !torchOn
                manager.setTorchMode(it, torchOn)
            }

        } catch (_: Exception) {
        }
    }

    override fun onDestroy() {
        running = false

        try {
            recorder?.stop()
            recorder?.release()
        } catch (_: Exception) {
        }

        recorder = null

        try {
            alarm?.stopTone()
            alarm?.release()
        } catch (_: Exception) {
        }

        alarm = null

        try {
            getSystemService(Vibrator::class.java)?.cancel()
        } catch (_: Exception) {
        }

        try {
            cameraId?.let {
                getSystemService(CameraManager::class.java)
                    .setTorchMode(it, false)
            }
        } catch (_: Exception) {
        }

        stopForeground(true)

        super.onDestroy()
    }
}
