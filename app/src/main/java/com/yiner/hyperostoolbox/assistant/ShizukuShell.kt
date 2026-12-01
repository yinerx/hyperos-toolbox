package com.yiner.hyperostoolbox.assistant

import com.yiner.hyperostoolbox.BuildConfig

import android.content.ComponentName
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import rikka.shizuku.Shizuku
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

object ShizukuShell {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceRef = AtomicReference<IShellService?>()
    private val connectionLock = Any()
    @Volatile private var bound = false

    private val serviceArgs: Shizuku.UserServiceArgs
        get() = Shizuku.UserServiceArgs(
            ComponentName(BuildConfig.APPLICATION_ID, ShellUserService::class.java.name),
        )
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
            if (binder != null && binder.pingBinder()) {
                serviceRef.set(IShellService.Stub.asInterface(binder))
            } else {
                serviceRef.set(null)
            }
            synchronized(connectionLock) {
                bound = binder != null
                (connectionLock as Object).notifyAll()
            }
        }

        override fun onServiceDisconnected(name: ComponentName) {
            serviceRef.set(null)
            synchronized(connectionLock) {
                bound = false
                (connectionLock as Object).notifyAll()
            }
        }
    }

    fun isRunning(): Boolean = try {
        Shizuku.pingBinder()
    } catch (_: Throwable) {
        false
    }

    fun hasPermission(): Boolean = isRunning() &&
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED

    fun exec(command: String, timeoutMs: Long = 8_000): String {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            throw IllegalStateException("不能在主线程调用 Shizuku")
        }
        if (!isRunning()) throw IllegalStateException("Shizuku 未运行")
        if (!hasPermission()) throw IllegalStateException("尚未授权 Shizuku")
        val service = ensureService(timeoutMs) ?: throw IllegalStateException("无法连接 Shizuku 用户服务")
        val result = service.exec(command) ?: ""
        if (result.startsWith("ERROR:")) {
            throw IllegalStateException(result.removePrefix("ERROR:"))
        }
        return result
    }

    fun unbind() {
        try {
            if (isRunning()) {
                Shizuku.unbindUserService(serviceArgs, connection, true)
            }
        } catch (_: Throwable) {
        }
        serviceRef.set(null)
        synchronized(connectionLock) { bound = false }
    }

    private fun ensureService(timeoutMs: Long): IShellService? {
        val existing = serviceRef.get()
        if (existing != null && existing.asBinder().pingBinder()) return existing
        serviceRef.set(null)
        val latch = CountDownLatch(1)
        val listener = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, binder: IBinder?) {
                connection.onServiceConnected(name, binder)
                latch.countDown()
            }

            override fun onServiceDisconnected(name: ComponentName) {
                connection.onServiceDisconnected(name)
            }
        }
        val bind = {
            try {
                Shizuku.bindUserService(serviceArgs, listener)
            } catch (_: Throwable) {
                latch.countDown()
            }
        }
        if (Looper.myLooper() == Looper.getMainLooper()) {
            bind()
        } else {
            mainHandler.post { bind() }
        }
        latch.await(timeoutMs, TimeUnit.MILLISECONDS)
        return serviceRef.get()?.takeIf { it.asBinder().pingBinder() }
    }
}
