package dev.ebc.voice

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager

/** Which route the earbud microphone will travel over, and what it costs. */
enum class RouteKind { LE_AUDIO, CLASSIC_SCO, OTHER }

data class RouteInfo(val kind: RouteKind, val device: AudioDeviceInfo?, val label: String) {

    val degradesMusic: Boolean get() = kind == RouteKind.CLASSIC_SCO

    companion object {

        fun typeName(type: Int): String = when (type) {
            AudioDeviceInfo.TYPE_BLE_HEADSET -> "BLE_HEADSET"
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> "BLUETOOTH_SCO"
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP -> "BLUETOOTH_A2DP"
            AudioDeviceInfo.TYPE_BUILTIN_MIC -> "BUILTIN_MIC"
            AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> "BUILTIN_SPEAKER"
            AudioDeviceInfo.TYPE_USB_HEADSET -> "USB_HEADSET"
            AudioDeviceInfo.TYPE_WIRED_HEADSET -> "WIRED_HEADSET"
            else -> "type$type"
        }

        fun describe(device: AudioDeviceInfo?): String {
            if (device == null) return "none"
            val rates = device.sampleRates.take(4).joinToString("/")
            val channels = device.channelCounts.take(4).joinToString("/")
            return "${typeName(device.type)} '${device.productName}' rates[$rates] ch[$channels]"
        }

        /**
         * LE Audio keeps stereo music while the mic is open; Classic SCO drops everything to the
         * call profile. That difference decides whether the earbud mic is usable all day.
         */
        fun probe(context: Context): RouteInfo {
            val audio = context.getSystemService(AudioManager::class.java)
            val candidates = audio.availableCommunicationDevices
            val le = candidates.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
            val sco = candidates.firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO }
            return when {
                le != null -> RouteInfo(RouteKind.LE_AUDIO, le, describe(le))
                sco != null -> RouteInfo(RouteKind.CLASSIC_SCO, sco, describe(sco))
                audio.communicationDevice != null ->
                    RouteInfo(RouteKind.OTHER, audio.communicationDevice, describe(audio.communicationDevice))
                else -> RouteInfo(RouteKind.OTHER, null, "no earbud mic route (pair the buds first)")
            }
        }

        private val HEADSET_TYPES = setOf(
            AudioDeviceInfo.TYPE_BLE_HEADSET,
            AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
            AudioDeviceInfo.TYPE_BLUETOOTH_A2DP
        )

        /**
         * The earbuds' own name, for the home screen. Prefers the communication route, since that is
         * the device the microphone will actually come from, then any connected Bluetooth output.
         */
        fun deviceName(context: Context): String? {
            val audio = context.getSystemService(AudioManager::class.java) ?: return null
            val communication = audio.availableCommunicationDevices.firstOrNull {
                it.type in HEADSET_TYPES && it.productName.isNotBlank()
            }
            if (communication != null) return communication.productName.toString()
            return audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
                .firstOrNull { it.type in HEADSET_TYPES && it.productName.isNotBlank() }
                ?.productName
                ?.toString()
        }

        /** Latches the route and waits for the callback-ish state to actually change. */
        fun open(context: Context, info: RouteInfo): Boolean {
            val device = info.device ?: return false
            val audio = context.getSystemService(AudioManager::class.java)
            val accepted = runCatching { audio.setCommunicationDevice(device) }.getOrDefault(false)
            if (!accepted) return false
            val deadline = System.currentTimeMillis() + 3000
            while (System.currentTimeMillis() < deadline) {
                if (audio.communicationDevice?.type == device.type) return true
                Thread.sleep(50)
            }
            return audio.communicationDevice?.type == device.type
        }

        fun close(context: Context) {
            runCatching { context.getSystemService(AudioManager::class.java).clearCommunicationDevice() }
        }
    }
}
