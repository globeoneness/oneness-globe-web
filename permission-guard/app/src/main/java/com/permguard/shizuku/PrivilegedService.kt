package com.permguard.shizuku

import com.permguard.IPrivilegedService
import kotlin.system.exitProcess

/**
 * Started by Shizuku in a separate process that runs as the shell user (uid 2000),
 * the same privilege level as `adb shell`. That is what allows granting/revoking
 * runtime permissions of other apps without root.
 */
class PrivilegedService : IPrivilegedService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun run(args: Array<String>): String {
        return try {
            val process = ProcessBuilder(*args).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            "$code\n$output"
        } catch (t: Throwable) {
            "-1\n${t.message}"
        }
    }

    override fun uid(): Int = android.os.Process.myUid()
}
