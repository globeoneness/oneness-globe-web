package com.permguard.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.provider.Settings
import android.provider.Telephony
import android.telecom.TelecomManager
import com.permguard.shizuku.ShizukuManager

data class AppEntry(
    val pkg: String,
    val label: String,
    val isSystem: Boolean,
    val critical: Boolean,
    val guarded: Boolean,
    /** Sensitive permissions the app asks for in its manifest. */
    val requested: List<String>,
    /** Sensitive permissions currently granted. */
    val granted: Set<String>,
    /** Permissions Guard turned off and remembers. */
    val locked: Set<String>,
)

object AppRepository {
    @Volatile private var criticalCache: Set<String> = emptySet()
    @Volatile private var criticalAt = 0L

    /** Apps that would break the phone if their permissions were removed automatically. */
    fun criticalPackages(ctx: Context): Set<String> {
        val now = System.currentTimeMillis()
        if (now - criticalAt < 60_000 && criticalCache.isNotEmpty()) return criticalCache
        val pm = ctx.packageManager
        val set = mutableSetOf(ctx.packageName, ShizukuManager.SHIZUKU_PACKAGE)
        runCatching {
            pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                ?.activityInfo?.packageName?.let(set::add)
        }
        runCatching { ctx.getSystemService(TelecomManager::class.java)?.defaultDialerPackage?.let(set::add) }
        runCatching { Telephony.Sms.getDefaultSmsPackage(ctx)?.let(set::add) }
        runCatching {
            Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_INPUT_METHODS)
                ?.split(':')?.mapNotNull { it.substringBefore('/').takeIf(String::isNotBlank) }
                ?.let(set::addAll)
        }
        criticalCache = set
        criticalAt = now
        return set
    }

    fun isSystem(ai: ApplicationInfo) =
        (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0

    fun isGuarded(ctx: Context, pkg: String): Boolean {
        if (pkg == ctx.packageName || pkg == ShizukuManager.SHIZUKU_PACKAGE) return false
        if (pkg in Prefs.forceSkip) return false
        if (pkg in Prefs.forceGuard) return true
        val ai = runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return false
        return !isSystem(ai) && pkg !in criticalPackages(ctx)
    }

    fun defaultGuarded(ctx: Context, pkg: String, isSystem: Boolean) =
        !isSystem && pkg !in criticalPackages(ctx)

    fun setGuarded(ctx: Context, pkg: String, guarded: Boolean) {
        val ai = runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.getOrNull() ?: return
        val def = defaultGuarded(ctx, pkg, isSystem(ai))
        Prefs.forceGuard = Prefs.forceGuard - pkg + (if (guarded && !def) setOf(pkg) else emptySet())
        Prefs.forceSkip = Prefs.forceSkip - pkg + (if (!guarded && def) setOf(pkg) else emptySet())
    }

    @Suppress("DEPRECATION")
    private fun packageInfo(ctx: Context, pkg: String): PackageInfo? =
        runCatching { ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_PERMISSIONS) }.getOrNull()

    private fun requestedAndGranted(pi: PackageInfo): Pair<List<String>, Set<String>> {
        val names = pi.requestedPermissions ?: return emptyList<String>() to emptySet()
        val flags = pi.requestedPermissionsFlags
        val requested = mutableListOf<String>()
        val granted = mutableSetOf<String>()
        names.forEachIndexed { i, name ->
            if (name in SensitivePermissions.all) {
                requested += name
                if (flags != null && (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0) granted += name
            }
        }
        return requested to granted
    }

    fun grantedSensitive(ctx: Context, pkg: String): Set<String> =
        packageInfo(ctx, pkg)?.let { requestedAndGranted(it).second } ?: emptySet()

    fun requestedSensitive(ctx: Context, pkg: String): List<String> =
        packageInfo(ctx, pkg)?.let { requestedAndGranted(it).first } ?: emptyList()

    fun label(ctx: Context, pkg: String): String = runCatching {
        val pm = ctx.packageManager
        pm.getApplicationInfo(pkg, 0).loadLabel(pm).toString()
    }.getOrDefault(pkg)

    private fun toEntry(ctx: Context, pi: PackageInfo): AppEntry? {
        val ai = pi.applicationInfo ?: return null
        val (requested, granted) = requestedAndGranted(pi)
        if (requested.isEmpty()) return null
        val sys = isSystem(ai)
        return AppEntry(
            pkg = pi.packageName,
            label = ai.loadLabel(ctx.packageManager).toString(),
            isSystem = sys,
            critical = pi.packageName in criticalPackages(ctx),
            guarded = isGuarded(ctx, pi.packageName),
            requested = requested,
            granted = granted,
            locked = Prefs.revoked(pi.packageName),
        )
    }

    fun entry(ctx: Context, pkg: String): AppEntry? = packageInfo(ctx, pkg)?.let { toEntry(ctx, it) }

    /** All installed apps that ask for at least one sensitive permission. */
    @Suppress("DEPRECATION")
    fun load(ctx: Context): List<AppEntry> =
        ctx.packageManager.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            .filter { it.packageName != ctx.packageName }
            .mapNotNull { toEntry(ctx, it) }
            .sortedWith(compareBy<AppEntry> { it.isSystem }.thenBy { it.label.lowercase() })
}
