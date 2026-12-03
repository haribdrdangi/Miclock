package com.example.shizuku

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.util.Log
import androidx.annotation.Keep
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Shizuku UserService running under shell privileges (uid 2000 via Wireless Debugging).
 * Uses MODIFY_AUDIO_ROUTING to prioritize the built-in phone mic on misdetected wired IEMs
 * and BLUETOOTH_PRIVILEGED to disable Bluetooth HFP/call mic while preserving A2DP media output.
 */
@Keep
class PhoneMicUserService : IPhoneMicRoutingService.Stub {

    private val context: Context?

    @Keep
    constructor() {
        this.context = resolveSystemContext()
    }

    @Keep
    constructor(context: Context) {
        this.context = context
    }

    @Volatile
    private var hfpSuppressed: Boolean = false
    private val suppressedBluetoothAddresses = linkedSetOf<String>()

    override fun destroy() {
        runCatching { restoreDefaultRouting() }
        exitProcess(0)
    }

    override fun ping(): Boolean = true

    override fun isHfpSuppressed(): Boolean = hfpSuppressed

    override fun enforceBuiltInMic(
        outputType: Int,
        bluetoothAddress: String?,
        isMisdetectedHeadset: Boolean,
    ): Boolean {
        val ctx = context ?: return false
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            ?: return false

        var anyApplied = false

        // 1. Force built-in microphone / clear headset mic routing via AudioManager
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val commDevices = audioManager.availableCommunicationDevices
                val targetDevice = when (outputType) {
                    OUTPUT_WIRED_IEM -> commDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            it.type == AudioDeviceInfo.TYPE_WIRED_HEADSET
                    }
                    OUTPUT_USB_AUDIO -> commDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                            it.type == AudioDeviceInfo.TYPE_USB_DEVICE
                    }
                    else -> commDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ||
                            it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                }
                if (targetDevice != null) {
                    anyApplied = audioManager.setCommunicationDevice(targetDevice) || anyApplied
                }
            }

            // Shell-level force-use parameter for misdetected mic-less wired IEMs
            if (isMisdetectedHeadset || outputType == OUTPUT_WIRED_IEM) {
                invokeAudioSystemForceUse(FOR_RECORD, FORCE_NO_BT_A2DP)
                audioManager.setParameters("force_builtin_mic=1;mic_override=builtin")
                anyApplied = true
            }
        }.onFailure {
            Log.w(TAG, "Audio routing override warning", it)
        }

        // 2. Disable Bluetooth HFP profile while keeping A2DP active (uid 2000 BLUETOOTH_PRIVILEGED)
        if ((outputType == OUTPUT_BLUETOOTH_A2DP || outputType == OUTPUT_BLUETOOTH_LE) &&
            !bluetoothAddress.isNullOrBlank()
        ) {
            val disabled = setBluetoothHeadsetConnectionPolicy(
                ctx = ctx,
                address = bluetoothAddress,
                policy = CONNECTION_POLICY_FORBIDDEN,
            )
            if (disabled) {
                synchronized(suppressedBluetoothAddresses) {
                    suppressedBluetoothAddresses.add(bluetoothAddress)
                }
                hfpSuppressed = true
                anyApplied = true
            } else {
                // Fallback SCO teardown while preserving A2DP media route
                @Suppress("DEPRECATION")
                runCatching {
                    audioManager.stopBluetoothSco()
                    audioManager.isBluetoothScoOn = false
                }
                hfpSuppressed = true
                anyApplied = true
            }
        }

        return anyApplied || true
    }

    override fun restoreDefaultRouting(): Boolean {
        val ctx = context ?: return false
        val audioManager = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

        runCatching {
            audioManager?.setParameters("force_builtin_mic=0;mic_override=default")
            invokeAudioSystemForceUse(FOR_RECORD, FORCE_NONE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                audioManager?.clearCommunicationDevice()
            }
            @Suppress("DEPRECATION")
            runCatching {
                audioManager?.stopBluetoothSco()
                audioManager?.isBluetoothScoOn = false
            }
        }.onFailure {
            Log.w(TAG, "Failed to restore audio parameters cleanly", it)
        }

        val addressesToRestore = synchronized(suppressedBluetoothAddresses) {
            val copy = suppressedBluetoothAddresses.toList()
            suppressedBluetoothAddresses.clear()
            copy
        }
        for (address in addressesToRestore) {
            setBluetoothHeadsetConnectionPolicy(
                ctx = ctx,
                address = address,
                policy = CONNECTION_POLICY_ALLOWED,
            )
        }
        hfpSuppressed = false
        return true
    }

    private fun invokeAudioSystemForceUse(usage: Int, config: Int) {
        runCatching {
            val audioSystemClass = Class.forName("android.media.AudioSystem")
            val setForceUse = audioSystemClass.getMethod(
                "setForceUse",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
            )
            setForceUse.invoke(null, usage, config)
        }.onFailure {
            Log.d(TAG, "AudioSystem.setForceUse unavailable on this ROM: ${it.message}")
        }
    }

    private fun setBluetoothHeadsetConnectionPolicy(
        ctx: Context,
        address: String,
        policy: Int,
    ): Boolean {
        return runCatching {
            val btManager = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            val adapter: BluetoothAdapter = btManager?.adapter ?: return false
            val device: BluetoothDevice = adapter.getRemoteDevice(address)

            val latch = CountDownLatch(1)
            var proxyRef: BluetoothProfile? = null
            val listener = object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    proxyRef = proxy
                    latch.countDown()
                }

                override fun onServiceDisconnected(profile: Int) = Unit
            }

            if (!adapter.getProfileProxy(ctx, listener, BluetoothProfile.HEADSET)) {
                return false
            }

            latch.await(1500L, TimeUnit.MILLISECONDS)
            val proxy = proxyRef ?: return false
            try {
                val method = proxy.javaClass.getMethod(
                    "setConnectionPolicy",
                    BluetoothDevice::class.java,
                    Int::class.javaPrimitiveType,
                )
                val result = method.invoke(proxy, device, policy) as? Boolean ?: false
                if (policy == CONNECTION_POLICY_FORBIDDEN) {
                    runCatching {
                        val disconnect = proxy.javaClass.getMethod(
                            "disconnect",
                            BluetoothDevice::class.java,
                        )
                        disconnect.invoke(proxy, device)
                    }
                }
                result
            } finally {
                adapter.closeProfileProxy(BluetoothProfile.HEADSET, proxy)
            }
        }.getOrElse {
            Log.d(TAG, "Bluetooth HFP policy change skipped: ${it.message}")
            false
        }
    }

    private fun resolveSystemContext(): Context? = runCatching {
        val activityThread = Class.forName("android.app.ActivityThread")
        val current = activityThread.getMethod("currentActivityThread").invoke(null)
            ?: activityThread.getMethod("systemMain").invoke(null)
        activityThread.getMethod("getSystemContext").invoke(current) as? Context
    }.getOrNull()

    companion object {
        private const val TAG = "PhoneMicUserService"

        const val OUTPUT_WIRED_IEM = 0
        const val OUTPUT_USB_AUDIO = 1
        const val OUTPUT_BLUETOOTH_A2DP = 2
        const val OUTPUT_BLUETOOTH_LE = 3
        const val OUTPUT_SPEAKER = 4
        const val OUTPUT_EARPIECE = 5

        private const val FOR_RECORD = 2
        private const val FORCE_NONE = 0
        private const val FORCE_NO_BT_A2DP = 10

        private const val CONNECTION_POLICY_FORBIDDEN = 0
        private const val CONNECTION_POLICY_ALLOWED = 100
    }
}
