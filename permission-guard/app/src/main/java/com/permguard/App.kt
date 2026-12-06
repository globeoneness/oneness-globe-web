package com.permguard

import android.app.Application
import com.permguard.data.EventLog
import com.permguard.data.Prefs
import com.permguard.engine.GuardService
import com.permguard.shizuku.ShizukuManager

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        EventLog.init(this)
        ShizukuManager.init(this)
        if (Prefs.autoLock) runCatching { GuardService.start(this) }
    }
}
