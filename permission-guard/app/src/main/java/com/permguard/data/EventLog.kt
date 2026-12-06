package com.permguard.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Small on-device log of what Guard changed, shown in the app. Never leaves the phone. */
object EventLog {
    private const val MAX_LINES = 300
    private lateinit var file: File
    val version = MutableStateFlow(0)
    private val fmt = SimpleDateFormat("MMM d HH:mm:ss", Locale.getDefault())

    fun init(ctx: Context) {
        file = File(ctx.filesDir, "events.log")
    }

    @Synchronized
    fun add(message: String) {
        val lines = read().toMutableList()
        lines.add("${fmt.format(Date())}  $message")
        file.writeText(lines.takeLast(MAX_LINES).joinToString("\n"))
        version.value++
    }

    @Synchronized
    fun read(): List<String> =
        if (file.exists()) file.readLines().filter { it.isNotBlank() } else emptyList()

    @Synchronized
    fun clear() {
        file.delete()
        version.value++
    }
}
