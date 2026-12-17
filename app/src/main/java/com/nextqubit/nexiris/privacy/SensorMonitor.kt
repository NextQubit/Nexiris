package com.nextqubit.nexiris.privacy

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.hardware.camera2.CameraManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.media.AudioRecordingConfiguration
import android.os.Handler
import android.os.PowerManager
import com.nextqubit.nexiris.data.SensorDao
import com.nextqubit.nexiris.data.SensorEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * Logs when the microphone or any camera is in use, using the public callbacks every app may
 * register. Android hides which app is recording, so each event records the app on screen
 * at that moment (from usage stats) and whether the screen was on. Nexiris itself never
 * records, so every event belongs to another app.
 */
class SensorMonitor(
    context: Context,
    private val dao: SensorDao,
    private val scope: CoroutineScope,
    private val handler: Handler,
) {
    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val cameras = appContext.getSystemService(CameraManager::class.java)
    private val power = appContext.getSystemService(PowerManager::class.java)
    private val usage = appContext.getSystemService(UsageStatsManager::class.java)

    private var micEvent: SensorEvent? = null
    private var cameraEvent: SensorEvent? = null
    private val camerasInUse = mutableSetOf<String>()
    private var started = false

    private val recordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            onRecordings(configs.orEmpty())
        }
    }

    /** What Android tells every app about a capture: its source, input device, and whether it was muted. */
    private data class AudioDetail(val source: Int?, val device: Int?, val silenced: Boolean) {
        val realMic: Boolean get() = !silenced && device in REAL_MIC_DEVICES
    }

    private fun detailOf(c: AudioRecordingConfiguration) = AudioDetail(
        source = c.clientAudioSource,
        device = c.audioDevice?.type,
        silenced = c.isClientSilenced,
    )

    private fun onRecordings(configs: List<AudioRecordingConfiguration>) {
        if (configs.isEmpty()) {
            setMicActive(false)
            return
        }
        // Prefer the capture that really uses a microphone, if several are active.
        val best = configs.map(::detailOf).maxBy { if (it.realMic) 1 else 0 }
        val open = micEvent
        if (open == null) {
            micEvent = transition(null, true, SensorEvent.MICROPHONE)?.copy(
                audioSource = best.source,
                deviceType = best.device,
                silenced = best.silenced,
            )?.also { e -> scope.launch { dao.upsert(e) } }
        } else if (best.realMic && (open.silenced || open.deviceType !in REAL_MIC_DEVICES)) {
            // An ongoing capture turned into real microphone use: upgrade the record.
            micEvent = open.copy(audioSource = best.source, deviceType = best.device, silenced = false)
                .also { e -> scope.launch { dao.upsert(e) } }
        }
    }

    private val cameraCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            camerasInUse += cameraId
            setCameraActive(true)
        }

        override fun onCameraAvailable(cameraId: String) {
            camerasInUse -= cameraId
            setCameraActive(camerasInUse.isNotEmpty())
        }
    }

    fun start() {
        if (started) return
        started = true
        scope.launch { dao.closeOpen(System.currentTimeMillis()) }
        audio.registerAudioRecordingCallback(recordingCallback, handler)
        cameras.registerAvailabilityCallback(cameraCallback, handler)
        onRecordings(audio.activeRecordingConfigurations)
    }

    fun stop() {
        if (!started) return
        started = false
        audio.unregisterAudioRecordingCallback(recordingCallback)
        cameras.unregisterAvailabilityCallback(cameraCallback)
        setMicActive(false)
        camerasInUse.clear()
        setCameraActive(false)
    }

    private fun setMicActive(active: Boolean) {
        micEvent = transition(micEvent, active, SensorEvent.MICROPHONE)
    }

    private fun setCameraActive(active: Boolean) {
        cameraEvent = transition(cameraEvent, active, SensorEvent.CAMERA)
    }

    /** Opens an event when a sensor turns on, closes it when it turns off. */
    private fun transition(open: SensorEvent?, active: Boolean, sensor: String): SensorEvent? {
        val now = System.currentTimeMillis()
        return when {
            active && open == null -> SensorEvent(
                id = UUID.randomUUID().toString(),
                sensor = sensor,
                startedAt = now,
                endedAt = null,
                foregroundPackage = foregroundPackage(now),
                screenOn = power.isInteractive,
            ).also { e -> if (sensor == SensorEvent.CAMERA) scope.launch { dao.upsert(e) } }

            !active && open != null -> {
                val closed = open.copy(endedAt = now)
                scope.launch { dao.upsert(closed) }
                null
            }

            else -> open
        }
    }

    companion object {
        /** Input devices that are an actual microphone (built-in, wired/USB/Bluetooth headsets). */
        val REAL_MIC_DEVICES = setOf(
            AudioDeviceInfo.TYPE_BUILTIN_MIC,
            AudioDeviceInfo.TYPE_WIRED_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_USB_HEADSET,
            AudioDeviceInfo.TYPE_BLE_HEADSET,
        )
    }

    /** The app most recently brought to the foreground, from usage events of the last 10 minutes. */
    private fun foregroundPackage(now: Long): String? = runCatching {
        val events = usage.queryEvents(now - 10 * 60_000L, now)
        val e = UsageEvents.Event()
        var last: String? = null
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
        }
        last
    }.getOrNull()
}
