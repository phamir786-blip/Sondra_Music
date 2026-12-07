package com.example.audio.output

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioMixerAttributes
import android.media.AudioTrack
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.RequiresApi
import com.example.data.model.AudioOutputPlugin
import com.example.data.model.HardwareOutputSnapshot
import com.example.data.model.OutputRoutingTarget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Probes real Android audio output hardware via [AudioManager] & [AudioDeviceCallback],
 * resolves preferred output routing & max DAC sample rates, negotiates Android 14+ (API 34)
 * [AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT] on USB DACs, and reads back real
 * negotiated hardware telemetry directly from active [AudioTrack] instances.
 */
class AudioHardwareManager(private val context: Context) {

    private val audioManager: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val _snapshot = MutableStateFlow(HardwareOutputSnapshot())
    val snapshot: StateFlow<HardwareOutputSnapshot> = _snapshot.asStateFlow()

    @Volatile
    private var lastAppliedMixerAttrs: AudioMixerAttributes? = null

    @Volatile
    private var lastAppliedMixerDevice: AudioDeviceInfo? = null

    @Volatile
    private var lastAppliedAudioAttrs: AudioAttributes? = null

    private val deviceCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
            refreshHardwareInventory(OutputRoutingTarget.SYSTEM_AUTO, requestedRateHz = _snapshot.value.requestedRateHz)
        }

        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
            clearBitPerfectIfNeeded()
            refreshHardwareInventory(OutputRoutingTarget.SYSTEM_AUTO, requestedRateHz = _snapshot.value.requestedRateHz)
        }
    }

    init {
        audioManager?.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        refreshHardwareInventory(OutputRoutingTarget.SYSTEM_AUTO, requestedRateHz = 0)
    }

    fun release() {
        clearBitPerfectIfNeeded()
        audioManager?.unregisterAudioDeviceCallback(deviceCallback)
    }

    fun getNativeHalSampleRateHz(): Int {
        val raw = audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)?.toIntOrNull()
        return raw?.takeIf { it in 8000..384_000 } ?: 48_000
    }

    fun resolvePreferredDevice(target: OutputRoutingTarget): AudioDeviceInfo? {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return null
        return when (target) {
            OutputRoutingTarget.SYSTEM_AUTO -> null
            OutputRoutingTarget.USB_DAC -> devices.firstOrNull { isUsbDac(it) }
            OutputRoutingTarget.WIRED_HEADSET -> devices.firstOrNull { isWiredAudio(it) }
            OutputRoutingTarget.BLUETOOTH -> devices.firstOrNull { isBluetoothAudio(it) }
            OutputRoutingTarget.SPEAKER -> devices.firstOrNull {
                it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
            }
        }
    }

    fun resolveBestConnectedExternalOrSpeaker(target: OutputRoutingTarget): AudioDeviceInfo? {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.toList().orEmpty()
        resolvePreferredDevice(target)?.let { return it }
        return devices.firstOrNull { isUsbDac(it) }
            ?: devices.firstOrNull { isWiredAudio(it) }
            ?: devices.firstOrNull { isBluetoothAudio(it) }
            ?: devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
            ?: devices.firstOrNull()
    }

    fun resolveMaxDeviceSampleRateHz(target: OutputRoutingTarget): Int {
        val device = resolveBestConnectedExternalOrSpeaker(target)
        val rates = device?.sampleRates?.filter { it in 8000..384_000 }.orEmpty()
        return rates.maxOrNull() ?: getNativeHalSampleRateHz()
    }

    fun refreshHardwareInventory(
        routingTarget: OutputRoutingTarget,
        requestedRateHz: Int,
        pipelineStatus: String? = null,
    ) {
        val device = resolveBestConnectedExternalOrSpeaker(routingTarget)
        val nativeRate = getNativeHalSampleRateHz()
        val supportedRates = device?.sampleRates?.filter { it in 8000..384_000 }?.distinct()?.sorted().orEmpty()
        val supportedEncodings = device?.encodings?.toList()?.mapNotNull { encodingLabelOrNull(it) }?.distinct().orEmpty()
        val usbDevice = findUsbOutputDevice()
        val bitPerfectCapable = usbDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            hasAnyBitPerfectAttributes(usbDevice)

        val current = _snapshot.value
        _snapshot.value = current.copy(
            activeDeviceName = device?.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: deviceTypeLabel(device?.type),
            activeDeviceType = deviceTypeLabel(device?.type),
            deviceSupportedRatesHz = supportedRates,
            deviceSupportedEncodings = supportedEncodings,
            bitPerfectSupported = bitPerfectCapable,
            nativeHalRateHz = nativeRate,
            requestedRateHz = requestedRateHz,
            pipelineStatus = pipelineStatus ?: current.pipelineStatus,
        )
    }

    fun findUsbOutputDevice(): AudioDeviceInfo? {
        val devices = audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS) ?: return null
        return devices.firstOrNull { isUsbDac(it) }
    }

    fun configureMixerForPlayback(
        plugin: AudioOutputPlugin,
        routingTarget: OutputRoutingTarget,
        audioAttributes: AudioAttributes,
        sampleRateHz: Int,
        encoding: Int,
        channelMask: Int,
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            return false
        }
        val shouldTryBitPerfect = plugin == AudioOutputPlugin.USB_BIT_PERFECT ||
            (plugin == AudioOutputPlugin.AUTO_SMART &&
                (routingTarget == OutputRoutingTarget.SYSTEM_AUTO || routingTarget == OutputRoutingTarget.USB_DAC))

        val usbDevice = resolvePreferredDevice(routingTarget)?.takeIf { isUsbDac(it) }
            ?: if (routingTarget == OutputRoutingTarget.SYSTEM_AUTO) findUsbOutputDevice() else null

        if (!shouldTryBitPerfect || usbDevice == null) {
            clearBitPerfectIfNeeded()
            return false
        }

        val matchingAttrs = findMatchingBitPerfectMixerAttributes(
            usbDevice = usbDevice,
            desiredSampleRateHz = sampleRateHz,
            desiredEncoding = encoding,
            desiredChannelMask = channelMask,
        ) ?: return false

        val applied = runCatching {
            audioManager?.setPreferredMixerAttributes(audioAttributes, usbDevice, matchingAttrs) == true
        }.getOrDefault(false)

        if (applied) {
            lastAppliedMixerAttrs = matchingAttrs
            lastAppliedMixerDevice = usbDevice
            lastAppliedAudioAttrs = audioAttributes
        }
        return applied
    }

    fun clearBitPerfectIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val prevDevice = lastAppliedMixerDevice
            val prevAudioAttrs = lastAppliedAudioAttrs
            if (prevDevice != null && prevAudioAttrs != null) {
                runCatching {
                    audioManager?.clearPreferredMixerAttributes(prevAudioAttrs, prevDevice)
                }
            }
        }
        lastAppliedMixerAttrs = null
        lastAppliedMixerDevice = null
        lastAppliedAudioAttrs = null
    }

    fun recordNegotiatedAudioTrack(
        audioTrack: AudioTrack,
        requestedRateHz: Int,
        plugin: AudioOutputPlugin,
        bitPerfectActive: Boolean,
    ) {
        val routed = audioTrack.routedDevice
        val negotiatedRate = audioTrack.sampleRate
        val negotiatedEnc = encodingLabel(audioTrack.audioFormat)
        val bufferFrames = runCatching { audioTrack.bufferSizeInFrames }.getOrDefault(0)
        val perfMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            when (audioTrack.performanceMode) {
                AudioTrack.PERFORMANCE_MODE_LOW_LATENCY -> "Low-Latency FastPath"
                AudioTrack.PERFORMANCE_MODE_POWER_SAVING -> "Power Saving"
                else -> "Deep Buffer / Studio"
            }
        } else {
            "Standard AudioTrack"
        }

        val rates = routed?.sampleRates?.filter { it in 8000..384_000 }?.distinct()?.sorted().orEmpty()
        val encs = routed?.encodings?.toList()?.mapNotNull { encodingLabelOrNull(it) }?.distinct().orEmpty()
        val usbDevice = findUsbOutputDevice()
        val bitPerfectSupported = usbDevice != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
            hasAnyBitPerfectAttributes(usbDevice)

        val status = buildString {
            append(plugin.displayName)
            if (bitPerfectActive) append(" · BIT-PERFECT")
            append(" · ")
            append(String.format(java.util.Locale.US, "%.1f kHz", negotiatedRate / 1000f))
            append(" · ")
            append(negotiatedEnc)
        }

        _snapshot.value = HardwareOutputSnapshot(
            activeDeviceName = routed?.productName?.toString()?.takeIf { it.isNotBlank() }
                ?: deviceTypeLabel(routed?.type),
            activeDeviceType = deviceTypeLabel(routed?.type),
            deviceSupportedRatesHz = rates.ifEmpty { _snapshot.value.deviceSupportedRatesHz },
            deviceSupportedEncodings = encs.ifEmpty { _snapshot.value.deviceSupportedEncodings },
            bitPerfectSupported = bitPerfectSupported,
            bitPerfectActive = bitPerfectActive,
            nativeHalRateHz = getNativeHalSampleRateHz(),
            requestedRateHz = requestedRateHz,
            negotiatedRateHz = negotiatedRate,
            negotiatedFormatLabel = negotiatedEnc,
            negotiatedBufferFrames = bufferFrames,
            negotiatedPerfMode = perfMode,
            pipelineStatus = status,
        )
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun hasAnyBitPerfectAttributes(device: AudioDeviceInfo): Boolean {
        return runCatching {
            audioManager?.getSupportedMixerAttributes(device)
                ?.any { it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT } == true
        }.getOrDefault(false)
    }

    @RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    private fun findMatchingBitPerfectMixerAttributes(
        usbDevice: AudioDeviceInfo,
        desiredSampleRateHz: Int,
        desiredEncoding: Int,
        desiredChannelMask: Int,
    ): AudioMixerAttributes? {
        val supported = runCatching { audioManager?.getSupportedMixerAttributes(usbDevice) }.getOrNull() ?: return null
        val bitPerfectList = supported.filter {
            it.mixerBehavior == AudioMixerAttributes.MIXER_BEHAVIOR_BIT_PERFECT
        }
        if (bitPerfectList.isEmpty()) return null

        return bitPerfectList.firstOrNull {
            it.format.sampleRate == desiredSampleRateHz &&
                it.format.encoding == desiredEncoding &&
                it.format.channelMask == desiredChannelMask
        } ?: bitPerfectList.firstOrNull {
            it.format.sampleRate == desiredSampleRateHz && it.format.encoding == desiredEncoding
        } ?: bitPerfectList.firstOrNull {
            it.format.sampleRate == desiredSampleRateHz
        }
    }

    private fun isUsbDac(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
            device.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_USB_ACCESSORY

    private fun isWiredAudio(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
            device.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
            device.type == AudioDeviceInfo.TYPE_LINE_ANALOG ||
            device.type == AudioDeviceInfo.TYPE_LINE_DIGITAL

    private fun isBluetoothAudio(device: AudioDeviceInfo): Boolean =
        device.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (device.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    device.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))

    private fun deviceTypeLabel(type: Int?): String = when (type) {
        AudioDeviceInfo.TYPE_USB_DEVICE, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_USB_ACCESSORY -> "USB-C DAC"
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> "Wired 3.5mm / Headset"
        AudioDeviceInfo.TYPE_LINE_ANALOG, AudioDeviceInfo.TYPE_LINE_DIGITAL -> "Line Out"
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "Bluetooth A2DP"
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "Device Speaker"
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> "Earpiece"
        AudioDeviceInfo.TYPE_HDMI, AudioDeviceInfo.TYPE_HDMI_ARC -> "HDMI Audio"
        else -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
            ) {
                "Bluetooth LE Audio"
            } else {
                "System Audio Output"
            }
        }
    }

    companion object {
        fun encodingLabel(encoding: Int): String = encodingLabelOrNull(encoding) ?: "PCM ($encoding)"

        fun encodingLabelOrNull(encoding: Int): String? = when (encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> "16-bit PCM"
            AudioFormat.ENCODING_PCM_FLOAT -> "32-bit Float"
            AudioFormat.ENCODING_PCM_24BIT_PACKED -> "24-bit Packed"
            AudioFormat.ENCODING_PCM_32BIT -> "32-bit Int"
            else -> null
        }
    }
}
