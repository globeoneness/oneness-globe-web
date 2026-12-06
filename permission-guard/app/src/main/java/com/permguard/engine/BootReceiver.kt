package com.permguard.engine

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.permguard.data.Prefs

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Prefs.init(context)
        if (Prefs.autoLock) runCatching { GuardService.start(context) }
    }
}
