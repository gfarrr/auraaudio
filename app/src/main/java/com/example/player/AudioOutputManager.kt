package com.example.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceInfo
import android.media.AudioDeviceCallback
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AudioOutputDeviceModel(
    val id: String,
    val name: String,
    val typeName: String,
    val icon: ImageVector,
    val isExternal: Boolean,
    val deviceInfo: AudioDeviceInfo? = null
)

class AudioOutputManager(private val context: Context) {

    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _connectedDevices = MutableStateFlow<List<AudioOutputDeviceModel>>(emptyList())
    val connectedDevices: StateFlow<List<AudioOutputDeviceModel>> = _connectedDevices.asStateFlow()

    private val _hasExternalDevice = MutableStateFlow(false)
    val hasExternalDevice: StateFlow<Boolean> = _hasExternalDevice.asStateFlow()

    private val _selectedDevice = MutableStateFlow<AudioOutputDeviceModel?>(null)
    val selectedDevice: StateFlow<AudioOutputDeviceModel?> = _selectedDevice.asStateFlow()

    private var deviceCallback: AudioDeviceCallback? = null
    private var headsetReceiver: BroadcastReceiver? = null

    init {
        refreshConnectedDevices()
        registerListeners()
    }

    fun refreshConnectedDevices() {
        val list = mutableListOf<AudioOutputDeviceModel>()

        // Always include default Phone Speaker
        val speaker = AudioOutputDeviceModel(
            id = "speaker_internal",
            name = "Speaker HP",
            typeName = "Internal Speaker",
            icon = Icons.Rounded.PhoneAndroid,
            isExternal = false
        )
        list.add(speaker)

        var foundExternal = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val outputs = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            for (dev in outputs) {
                when (dev.type) {
                    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                    26 /* TYPE_BLUETOOTH_LE */,
                    AudioDeviceInfo.TYPE_HEARING_AID -> {
                        val devName = dev.productName?.toString()?.ifBlank { "Bluetooth Audio" } ?: "Bluetooth Audio"
                        list.add(
                            AudioOutputDeviceModel(
                                id = "bt_${dev.id}",
                                name = devName,
                                typeName = "Bluetooth Headset",
                                icon = Icons.Rounded.Headphones,
                                isExternal = true,
                                deviceInfo = dev
                            )
                        )
                        foundExternal = true
                    }
                    AudioDeviceInfo.TYPE_WIRED_HEADSET,
                    AudioDeviceInfo.TYPE_WIRED_HEADPHONES -> {
                        val devName = dev.productName?.toString()?.ifBlank { "Headset / Earphone" } ?: "Headset / Earphone"
                        list.add(
                            AudioOutputDeviceModel(
                                id = "wired_${dev.id}",
                                name = devName,
                                typeName = "Kabel Earphone",
                                icon = Icons.Rounded.Headphones,
                                isExternal = true,
                                deviceInfo = dev
                            )
                        )
                        foundExternal = true
                    }
                    AudioDeviceInfo.TYPE_USB_HEADSET,
                    AudioDeviceInfo.TYPE_USB_DEVICE -> {
                        val devName = dev.productName?.toString()?.ifBlank { "USB Audio DAC" } ?: "USB Audio DAC"
                        list.add(
                            AudioOutputDeviceModel(
                                id = "usb_${dev.id}",
                                name = devName,
                                typeName = "USB Audio",
                                icon = Icons.Rounded.Usb,
                                isExternal = true,
                                deviceInfo = dev
                            )
                        )
                        foundExternal = true
                    }
                }
            }
        } else {
            @Suppress("DEPRECATION")
            if (audioManager.isWiredHeadsetOn) {
                list.add(
                    AudioOutputDeviceModel(
                        id = "wired_legacy",
                        name = "Earphone / Headset",
                        typeName = "Kabel Earphone",
                        icon = Icons.Rounded.Headphones,
                        isExternal = true
                    )
                )
                foundExternal = true
            }
        }

        _connectedDevices.value = list
        _hasExternalDevice.value = foundExternal

        if (_selectedDevice.value == null || list.none { it.id == _selectedDevice.value?.id }) {
            // Default to external if available, otherwise speaker
            _selectedDevice.value = list.firstOrNull { it.isExternal } ?: speaker
        }
    }

    private fun registerListeners() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            deviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                    refreshConnectedDevices()
                }

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                    refreshConnectedDevices()
                }
            }
            audioManager.registerAudioDeviceCallback(deviceCallback, null)
        }

        headsetReceiver = object : BroadcastReceiver() {
            override fun onReceive(cntx: Context?, intent: Intent?) {
                refreshConnectedDevices()
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction("android.bluetooth.adapter.action.STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
        }
        try {
            context.registerReceiver(headsetReceiver, filter)
        } catch (e: Exception) {
            Log.e("AudioOutputManager", "Error registering receiver", e)
        }
    }

    fun selectDevice(device: AudioOutputDeviceModel) {
        _selectedDevice.value = device
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                if (!device.isExternal) {
                    audioManager.isSpeakerphoneOn = true
                } else {
                    audioManager.isSpeakerphoneOn = false
                }
            }
        } catch (e: Exception) {
            Log.e("AudioOutputManager", "Error setting audio device", e)
        }
    }

    fun unregister() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && deviceCallback != null) {
                audioManager.unregisterAudioDeviceCallback(deviceCallback)
            }
            if (headsetReceiver != null) {
                context.unregisterReceiver(headsetReceiver)
            }
        } catch (e: Exception) {
            Log.e("AudioOutputManager", "Error unregistering audio device listener", e)
        }
    }
}
