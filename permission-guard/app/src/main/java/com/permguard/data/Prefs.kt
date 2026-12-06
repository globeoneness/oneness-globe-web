package com.permguard.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

object Prefs {
    private lateinit var sp: SharedPreferences

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("guard", Context.MODE_PRIVATE)
    }

    /** Background service that locks apps when you leave them. */
    var autoLock: Boolean
        get() = sp.getBoolean("auto_lock", false)
        set(v) = sp.edit { putBoolean("auto_lock", v) }

    /** true = give permissions back when the app is opened; false = keep them off, app must ask again. */
    var restoreOnOpen: Boolean
        get() = sp.getBoolean("restore_on_open", false)
        set(v) = sp.edit { putBoolean("restore_on_open", v) }

    /** How long after leaving an app before its permissions are turned off. */
    var graceSeconds: Int
        get() = sp.getInt("grace_seconds", 30)
        set(v) = sp.edit { putInt("grace_seconds", v) }

    var lockOnScreenOff: Boolean
        get() = sp.getBoolean("lock_on_screen_off", false)
        set(v) = sp.edit { putBoolean("lock_on_screen_off", v) }

    var disabledGroups: Set<String>
        get() = sp.getStringSet("disabled_groups", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("disabled_groups", v.toSet()) }

    /** Apps the user explicitly chose to guard / not guard (overrides the default). */
    var forceGuard: Set<String>
        get() = sp.getStringSet("force_guard", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("force_guard", v.toSet()) }

    var forceSkip: Set<String>
        get() = sp.getStringSet("force_skip", emptySet())!!.toSet()
        set(v) = sp.edit { putStringSet("force_skip", v.toSet()) }

    /** Permissions that Guard turned off for a package (so they can be given back exactly). */
    fun revoked(pkg: String): Set<String> = sp.getStringSet("rv_$pkg", emptySet())!!.toSet()

    fun lockedPackages(): Set<String> = sp.getStringSet("rv_pkgs", emptySet())!!.toSet()

    @Synchronized
    fun setRevoked(pkg: String, perms: Set<String>) {
        val pkgs = lockedPackages().toMutableSet()
        sp.edit {
            if (perms.isEmpty()) {
                remove("rv_$pkg"); pkgs.remove(pkg)
            } else {
                putStringSet("rv_$pkg", perms.toSet()); pkgs.add(pkg)
            }
            putStringSet("rv_pkgs", pkgs)
        }
    }
}
