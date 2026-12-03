package com.example.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.util.Log
import com.example.BuildConfig
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.RoutingApplyResult
import com.example.domain.ShizukuRoutingBackend
import com.example.domain.ShizukuStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class ShizukuRoutingManager(
    private val context: Context,
) : ShizukuRoutingBackend {

    private val _status = MutableStateFlow(ShizukuStatus.NOT_INSTALLED)
    override val status: StateFlow<ShizukuStatus> = _status.asStateFlow()

    @Volatile
    private var userService: IPhoneMicRoutingService? = null

    private var initialized = false
    private var isBound = false

    private val userServiceArgs: Shizuku.UserServiceArgs by lazy {
        Shizuku.UserServiceArgs(
            ComponentName(context.packageName, PhoneMicUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("miclock_shizuku")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            if (service != null && service.pingBinder()) {
                userService = IPhoneMicRoutingService.Stub.asInterface(service)
                isBound = true
                _status.value = ShizukuStatus.READY
            } else {
                userService = null
                isBound = false
                _status.value = ShizukuStatus.BINDER_DEAD
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            userService = null
            isBound = false
            _status.value = ShizukuStatus.BINDER_DEAD
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        evaluateStatusAndBind()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        userService = null
        isBound = false
        _status.value = ShizukuStatus.BINDER_DEAD
    }

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == SHIZUKU_PERMISSION_REQUEST_CODE) {
                if (grantResult == PackageManager.PERMISSION_GRANTED) {
                    bindUserService()
                } else {
                    _status.value = ShizukuStatus.PERMISSION_REQUIRED
                }
            }
        }

    override fun initialize() {
        if (initialized) return
        initialized = true
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionResultListener)
        }.onFailure {
            Log.d(TAG, "Shizuku listeners unavailable in current environment: ${it.message}")
        }
        evaluateStatusAndBind()
    }

    override fun requestPermission() {
        runCatching {
            if (!Shizuku.pingBinder()) {
                _status.value = detectStoppedOrMissingStatus()
                return
            }
            if (Shizuku.isPreV11()) {
                _status.value = ShizukuStatus.NOT_RUNNING
                return
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                bindUserService()
            } else {
                Shizuku.requestPermission(SHIZUKU_PERMISSION_REQUEST_CODE)
            }
        }.onFailure {
            _status.value = detectStoppedOrMissingStatus()
        }
    }

    override fun retryBind() {
        evaluateStatusAndBind()
    }

    override suspend fun enforceBuiltInMic(output: AudioOutputDevice): RoutingApplyResult =
        withContext(Dispatchers.IO) {
            val service = userService
            if (service == null) {
                _status.value = ShizukuStatus.BINDER_DEAD
                return@withContext RoutingApplyResult(
                    success = false,
                    errorMessage = "Shizuku service not bound",
                )
            }
            runCatching {
                val applied = service.enforceBuiltInMic(
                    output.type.toWireCode(),
                    output.address,
                    output.isMisdetectedHeadset,
                )
                val hfpOff = runCatching { service.isHfpSuppressed() }.getOrDefault(output.isBluetooth)
                RoutingApplyResult(
                    success = applied,
                    hfpSuppressed = hfpOff && output.isBluetooth,
                    iemOverrideApplied = applied && output.isMisdetectedHeadset,
                    errorMessage = if (applied) null else "Shizuku routing rejected",
                )
            }.getOrElse { error ->
                Log.w(TAG, "Shizuku enforceBuiltInMic failed", error)
                userService = null
                isBound = false
                _status.value = ShizukuStatus.BINDER_DEAD
                RoutingApplyResult(
                    success = false,
                    errorMessage = error.message ?: "Shizuku IPC error",
                )
            }
        }

    override suspend fun restoreDefaults(): Boolean = withContext(Dispatchers.IO) {
        val service = userService ?: return@withContext true
        runCatching { service.restoreDefaultRouting() }.getOrDefault(false)
    }

    override fun release() {
        if (!initialized) return
        initialized = false
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceivedListener)
            Shizuku.removeBinderDeadListener(binderDeadListener)
            Shizuku.removeRequestPermissionResultListener(permissionResultListener)
            if (isBound) {
                Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
            }
        }
        userService = null
        isBound = false
    }

    private fun evaluateStatusAndBind() {
        val binderAlive = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!binderAlive) {
            userService = null
            isBound = false
            _status.value = detectStoppedOrMissingStatus()
            return
        }

        val granted = runCatching {
            !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)

        if (!granted) {
            _status.value = ShizukuStatus.PERMISSION_REQUIRED
            return
        }

        if (userService != null && isBound) {
            _status.value = ShizukuStatus.READY
            return
        }

        bindUserService()
    }

    private fun bindUserService() {
        _status.value = ShizukuStatus.BINDING
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            Log.w(TAG, "Failed to bind Shizuku UserService", it)
            _status.value = ShizukuStatus.BINDER_DEAD
        }
    }

    private fun detectStoppedOrMissingStatus(): ShizukuStatus {
        val installed = runCatching {
            context.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
            true
        }.getOrDefault(false)
        return if (installed) ShizukuStatus.NOT_RUNNING else ShizukuStatus.NOT_INSTALLED
    }

    private fun AudioOutputType.toWireCode(): Int = when (this) {
        AudioOutputType.WIRED_IEM -> PhoneMicUserService.OUTPUT_WIRED_IEM
        AudioOutputType.USB_AUDIO -> PhoneMicUserService.OUTPUT_USB_AUDIO
        AudioOutputType.BLUETOOTH_A2DP -> PhoneMicUserService.OUTPUT_BLUETOOTH_A2DP
        AudioOutputType.BLUETOOTH_LE -> PhoneMicUserService.OUTPUT_BLUETOOTH_LE
        AudioOutputType.SPEAKER -> PhoneMicUserService.OUTPUT_SPEAKER
        AudioOutputType.EARPIECE -> PhoneMicUserService.OUTPUT_EARPIECE
    }

    companion object {
        private const val TAG = "ShizukuRoutingManager"
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SHIZUKU_PERMISSION_REQUEST_CODE = 10042
    }
}
