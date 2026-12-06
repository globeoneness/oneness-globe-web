package com.permguard.engine

import android.content.Context
import com.permguard.data.AppRepository
import com.permguard.data.EventLog
import com.permguard.data.Prefs
import com.permguard.data.SensitivePermissions
import com.permguard.shizuku.ShizukuManager
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Grants / revokes runtime permissions of other apps through Shizuku
 * (`cmd package grant|revoke`). All functions block: call them off the main thread.
 *
 * Note: Android kills an app's process when one of its permissions is revoked.
 * That is why we only lock apps that are in the background.
 */
object PermissionController {
    /** Bumped whenever something changes, so the UI can reload. */
    val changes = MutableStateFlow(0)

    private fun userId(): String = (android.os.Process.myUid() / 100_000).toString()

    private fun revoke(pkg: String, perm: String) =
        ShizukuManager.exec("cmd", "package", "revoke", "--user", userId(), pkg, perm).ok

    private fun grant(pkg: String, perm: String) =
        ShizukuManager.exec("cmd", "package", "grant", "--user", userId(), pkg, perm).ok

    /**
     * Clears "user-set" / "user-fixed" so Android shows the permission prompt again next time,
     * even if you tapped "Don't allow" before (Android stops asking after two denials otherwise).
     */
    private fun allowAskAgain(pkg: String, perm: String) =
        ShizukuManager.exec(
            "cmd", "package", "clear-permission-flags", "--user", userId(), pkg, perm, "user-set", "user-fixed"
        ).ok

    private fun names(perms: Collection<String>) =
        perms.mapNotNull { SensitivePermissions.groupOf(it)?.label }.distinct().joinToString(", ")

    /** Turns off the app's sensitive permissions and remembers them. Returns how many were turned off. */
    @Synchronized
    fun lock(ctx: Context, pkg: String, reason: String): Int {
        if (!ShizukuManager.isReady) return 0
        val targets = AppRepository.grantedSensitive(ctx, pkg)
            .filter(SensitivePermissions::autoLockable)
            .sortedBy { if (SensitivePermissions.isBackground(it)) 0 else 1 } // background first
        val done = targets.filter { revoke(pkg, it) }.toSet()
        // Make sure the app can ask again for everything that is now off.
        AppRepository.requestedSensitive(ctx, pkg)
            .filter { SensitivePermissions.autoLockable(it) && (it in done || it !in targets) }
            .forEach { allowAskAgain(pkg, it) }
        if (done.isNotEmpty()) {
            Prefs.setRevoked(pkg, Prefs.revoked(pkg) + done)
            EventLog.add("🔒 ${AppRepository.label(ctx, pkg)}: turned off ${names(done)} ($reason)")
            changes.value++
        }
        return done.size
    }

    /** Gives back exactly the permissions Guard took away. */
    @Synchronized
    fun restore(ctx: Context, pkg: String, reason: String): Int {
        if (!ShizukuManager.isReady) return 0
        val saved = Prefs.revoked(pkg)
        if (saved.isEmpty()) return 0
        val ordered = saved.sortedBy { if (SensitivePermissions.isBackground(it)) 1 else 0 } // background last
        val ok = ordered.filter { grant(pkg, it) }
        Prefs.setRevoked(pkg, emptySet())
        if (ok.isNotEmpty()) EventLog.add("🔓 ${AppRepository.label(ctx, pkg)}: gave back ${names(ok)} ($reason)")
        changes.value++
        return ok.size
    }

    /** Manual switch from the app details screen. */
    @Synchronized
    fun setPermission(ctx: Context, pkg: String, perm: String, on: Boolean): Boolean {
        val ok = if (on) grant(pkg, perm) else revoke(pkg, perm)
        if (ok) {
            Prefs.setRevoked(pkg, Prefs.revoked(pkg) - perm)
            EventLog.add(
                "${if (on) "✅" else "⛔"} ${AppRepository.label(ctx, pkg)}: " +
                    "${SensitivePermissions.shortName(perm)} ${if (on) "allowed" else "denied"} (manual)"
            )
            changes.value++
        }
        return ok
    }

    fun lockAll(ctx: Context): Int =
        AppRepository.load(ctx).filter { it.guarded }.sumOf { lock(ctx, it.pkg, "lock all") }

    fun restoreAll(ctx: Context): Int =
        Prefs.lockedPackages().sumOf { restore(ctx, it, "restore all") }
}
