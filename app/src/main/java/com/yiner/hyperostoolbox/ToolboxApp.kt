package com.yiner.hyperostoolbox

import android.app.Application
import com.yiner.hyperostoolbox.signal.SignalController

class ToolboxApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // 进程崩溃前先把系统信号恢复，避免出错时状态栏没有信号。
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { SignalController.restoreDirectOnly(this) }
            previous?.uncaughtException(t, e)
        }
    }
}
