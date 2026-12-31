package com.jarvis.assistant.platform.voice

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.jarvis.assistant.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Shared live voice capture telemetry exposed by VoiceForegroundService
 * so the HUD radial core can react to real microphone RMS amplitude.
 */
object VoiceCaptureState {
    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    internal fun updateCapturing(capturing: Boolean) {
        _isCapturing.value = capturing
        if (!capturing) _rmsLevel.value = 0f
    }

    internal fun updateRms(level: Float) {
        _rmsLevel.value = level.coerceIn(0f, 1f)
    }

    internal fun updateError(message: String?) {
        _lastError.value = message
    }
}

/**
 * Active microphone foreground service respecting Android 14+ while-in-use policies.
 * Captures 16kHz mono 16-bit PCM frames with AudioRecord and emits normalized RMS level.
 * Note: Offline Persian STT inference (e.g., sherpa-onnx) remains isolated in spikes/voice-eval/.
 */
class VoiceForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var captureJob: Job? = null
    private var audioRecord: AudioRecord? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopCaptureAndSelf()
            return START_NOT_STICKY
        }

        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            VoiceCaptureState.updateError("RECORD_AUDIO permission not granted.")
            stopCaptureAndSelf()
            return START_NOT_STICKY
        }

        ensureChannel()
        val notification = NotificationCompat.Builder(this, VOICE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.hud_listening))
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                VOICE_NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                },
            )
        } else {
            startForeground(VOICE_NOTIFICATION_ID, notification)
        }

        startPcmCapture()
        return START_NOT_STICKY
    }

    private fun startPcmCapture() {
        if (captureJob?.isActive == true) return
        VoiceCaptureState.updateError(null)

        val minBuffer = AudioRecord.getMinBufferSize(
            SAMPLE_RATE_HZ,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        if (minBuffer == AudioRecord.ERROR || minBuffer == AudioRecord.ERROR_BAD_VALUE) {
            VoiceCaptureState.updateError("AudioRecord buffer initialization failed.")
            stopCaptureAndSelf()
            return
        }

        val bufferSize = (minBuffer * 2).coerceAtLeast(FRAME_SAMPLES * 2)
        val recorder = try {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                SAMPLE_RATE_HZ,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize,
            )
        } catch (e: SecurityException) {
            VoiceCaptureState.updateError(e.message ?: "Microphone permission denied.")
            stopCaptureAndSelf()
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            VoiceCaptureState.updateError("AudioRecord failed to initialize on this device.")
            stopCaptureAndSelf()
            return
        }

        audioRecord = recorder
        recorder.startRecording()
        VoiceCaptureState.updateCapturing(true)

        captureJob = serviceScope.launch {
            val buffer = ShortArray(FRAME_SAMPLES)
            try {
                while (isActive && recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val normalized = buffer[i] / Short.MAX_VALUE.toDouble()
                            sumSquares += normalized * normalized
                        }
                        val rms = sqrt(sumSquares / read).toFloat()
                        // Scale quiet speech gently for visual HUD feedback.
                        VoiceCaptureState.updateRms(rms * 3.5f)
                    } else if (read < 0) {
                        VoiceCaptureState.updateError("AudioRecord read error: $read")
                        break
                    }
                }
            } finally {
                releaseRecorder()
                VoiceCaptureState.updateCapturing(false)
            }
        }
    }

    private fun stopCaptureAndSelf() {
        captureJob?.cancel()
        captureJob = null
        releaseRecorder()
        VoiceCaptureState.updateCapturing(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } else {
            @Suppress("DEPRECATION")
            stopForeground(true)
        }
        stopSelf()
    }

    private fun releaseRecorder() {
        val recorder = audioRecord ?: return
        audioRecord = null
        runCatching {
            if (recorder.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                recorder.stop()
            }
        }
        runCatching { recorder.release() }
    }

    override fun onDestroy() {
        captureJob?.cancel()
        captureJob = null
        releaseRecorder()
        VoiceCaptureState.updateCapturing(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(
                NotificationChannel(
                    VOICE_CHANNEL_ID,
                    getString(R.string.voice_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
        }
    }

    companion object {
        const val VOICE_CHANNEL_ID = "jarvis_voice_active"
        const val VOICE_NOTIFICATION_ID = 1042
        const val ACTION_START = "com.jarvis.assistant.voice.START"
        const val ACTION_STOP = "com.jarvis.assistant.voice.STOP"
        private const val SAMPLE_RATE_HZ = 16_000
        private const val FRAME_SAMPLES = 1_024
    }
}
