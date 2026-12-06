package com.permguard.data

data class PermGroup(val id: String, val label: String, val perms: List<String>)

/** Runtime ("dangerous") permissions this app can turn off. Notifications are left alone on purpose. */
object SensitivePermissions {
    private const val P = "android.permission."

    val groups = listOf(
        PermGroup("camera", "Camera", listOf("${P}CAMERA")),
        PermGroup("mic", "Microphone", listOf("${P}RECORD_AUDIO")),
        PermGroup(
            "location", "Location", listOf(
                "${P}ACCESS_BACKGROUND_LOCATION", "${P}ACCESS_FINE_LOCATION", "${P}ACCESS_COARSE_LOCATION"
            )
        ),
        PermGroup("contacts", "Contacts", listOf("${P}READ_CONTACTS", "${P}WRITE_CONTACTS", "${P}GET_ACCOUNTS")),
        PermGroup("calendar", "Calendar", listOf("${P}READ_CALENDAR", "${P}WRITE_CALENDAR")),
        PermGroup(
            "phone", "Phone", listOf(
                "${P}READ_PHONE_STATE", "${P}READ_PHONE_NUMBERS", "${P}CALL_PHONE",
                "${P}ANSWER_PHONE_CALLS", "${P}ADD_VOICEMAIL", "${P}USE_SIP"
            )
        ),
        PermGroup(
            "calllog", "Call logs", listOf(
                "${P}READ_CALL_LOG", "${P}WRITE_CALL_LOG", "${P}PROCESS_OUTGOING_CALLS"
            )
        ),
        PermGroup(
            "sms", "SMS", listOf(
                "${P}READ_SMS", "${P}SEND_SMS", "${P}RECEIVE_SMS", "${P}RECEIVE_MMS", "${P}RECEIVE_WAP_PUSH"
            )
        ),
        PermGroup(
            "storage", "Files, photos & media", listOf(
                "${P}READ_EXTERNAL_STORAGE", "${P}WRITE_EXTERNAL_STORAGE",
                "${P}READ_MEDIA_IMAGES", "${P}READ_MEDIA_VIDEO", "${P}READ_MEDIA_AUDIO",
                "${P}READ_MEDIA_VISUAL_USER_SELECTED", "${P}ACCESS_MEDIA_LOCATION"
            )
        ),
        PermGroup("sensors", "Body sensors", listOf("${P}BODY_SENSORS_BACKGROUND", "${P}BODY_SENSORS")),
        PermGroup("activity", "Physical activity", listOf("${P}ACTIVITY_RECOGNITION")),
        PermGroup(
            "nearby", "Nearby devices", listOf(
                "${P}BLUETOOTH_SCAN", "${P}BLUETOOTH_CONNECT", "${P}BLUETOOTH_ADVERTISE",
                "${P}NEARBY_WIFI_DEVICES", "${P}UWB_RANGING"
            )
        ),
    )

    private val byPerm: Map<String, PermGroup> = groups.flatMap { g -> g.perms.map { it to g } }.toMap()
    val all: Set<String> = byPerm.keys

    fun groupOf(perm: String): PermGroup? = byPerm[perm]

    /** True if this permission belongs to a group that auto-lock is allowed to turn off. */
    fun autoLockable(perm: String): Boolean =
        groupOf(perm)?.let { it.id !in Prefs.disabledGroups } ?: false

    fun isBackground(perm: String) = perm.contains("BACKGROUND")

    fun shortName(perm: String): String =
        perm.substringAfterLast('.').lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
