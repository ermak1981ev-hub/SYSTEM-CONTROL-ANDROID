package com.systemcontrol.mobile

/**
 * Read-only snapshot of Android developer settings.
 * A null wireless debugging value means the setting is not exposed by this OS build.
 */
data class DeveloperAccessSnapshot(
    val developerOptionsEnabled: Boolean,
    val usbDebuggingEnabled: Boolean,
    val wirelessDebuggingEnabled: Boolean?
)

fun developerOptionsLabel(enabled: Boolean): String =
    if (enabled) "Включён" else "Выключен"

fun debuggingLabel(enabled: Boolean): String =
    if (enabled) "Включена" else "Выключена"

fun wirelessDebuggingLabel(enabled: Boolean?): String = when (enabled) {
    true -> "Включена"
    false -> "Выключена"
    null -> "Недоступно"
}

/** Developer options and USB debugging never prove that root access exists. */
fun rootStatusLabel(rootConfirmed: Boolean): String =
    if (rootConfirmed) "ROOT подтверждён" else "ROOT не подтверждён"
