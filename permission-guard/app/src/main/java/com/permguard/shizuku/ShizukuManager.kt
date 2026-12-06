package com.permguard.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.permguard.BuildConfig
import com.permguard.IPrivilegedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku

object ShizukuManager {
    enum class Status { NOT_INSTALLED, NOT_RUNNING, NO_PERMISSION, CONNECTING, READY }

    const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val REQUEST_CODE = 4242
    private const val TAG = "ShizukuManager"

    private lateinit var app: Context
    private val main = Handler(Looper.getMainLooper())
    private val _status = MutableStateFlow(Status.NOT_RUNNING)
    val status: StateFlow<Status> = _status

    @Volatile
    private var service: IPrivilegedService? = null
    private var bound = false

    val isReady: Boolean get() = service != null

    private val serviceArgs by lazy {
        Shizuku.UserServiceArgs(ComponentName(app.packageName, PrivilegedService::class.java.name))
            .daemon(false)
            .processNameSuffix("privileged")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                service = IPrivilegedService.Stub.asInterface(binder)
                _status.value = Status.READY
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            bound = false
            refresh()
        }
    }

    fun init(context: Context) {
        app = context.applicationContext
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener {
            service = null
            bound = false
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        refresh()
    }

    fun refresh() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post { refresh() }
            return
        }
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        _status.value = when {
            !running && !isInstalled() -> Status.NOT_INSTALLED
            !running -> Status.NOT_RUNNING
            Shizuku.isPreV11() -> Status.NOT_RUNNING
            Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> Status.NO_PERMISSION
            service != null -> Status.READY
            else -> {
                bind()
                Status.CONNECTING
            }
        }
    }

    private fun bind() {
        if (bound) return
        try {
            Shizuku.bindUserService(serviceArgs, connection)
            bound = true
        } catch (t: Throwable) {
            Log.w(TAG, "bindUserService failed", t)
        }
    }

    fun requestPermission() {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            Shizuku.requestPermission(REQUEST_CODE)
        }
    }

    fun isInstalled(): Boolean = try {
        app.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    data class Result(val code: Int, val output: String) {
        val ok: Boolean get() = code == 0
    }

    /** Runs a command with shell privileges. Blocking: call from a background thread. */
    fun exec(vararg args: String): Result {
        val s = service ?: return Result(-1, "Shizuku is not connected")
        return try {
            val raw = s.run(arrayOf(*args))
            val nl = raw.indexOf('\n')
            Result(raw.substring(0, nl).trim().toInt(), raw.substring(nl + 1))
        } catch (t: Throwable) {
            Result(-1, t.message ?: t.toString())
        }
    }
}
