package com.systemcontrol.mobile

/**
 * Read-only snapshot of Android developer settings.
 * A null wireless debugging value means the setting is not exposed by this OS build.
 */
data class DeveloperAccessSnapshot(
    val developerOptionsEnabled: Boolean?,
    val usbDebuggingEnabled: Boolean?,
    val wirelessDebuggingEnabled: Boolean?
)

fun developerOptionsLabel(enabled: Boolean?): String = when (enabled) {
    true -> "Включён"
    false -> "Выключен"
    null -> "Недоступно"
}

fun debuggingLabel(enabled: Boolean?): String = when (enabled) {
    true -> "Включена"
    false -> "Выключена"
    null -> "Недоступно"
}

fun wirelessDebuggingLabel(enabled: Boolean?): String = when (enabled) {
    true -> "Включена"
    false -> "Выключена"
    null -> "Недоступно"
}

/** Developer options and USB debugging never prove that root access exists. */
fun rootStatusLabel(rootConfirmed: Boolean): String =
    if (rootConfirmed) "ROOT подтверждён" else "ROOT не подтверждён"

enum class RootAccessState { UNKNOWN, GRANTED, NOT_GRANTED, CHECK_FAILED }

/** Only a successful command that explicitly reports uid=0 confirms root. */
fun parseRootIdentity(output: String, exitCode: Int): RootAccessState {
    if (exitCode != 0) return RootAccessState.CHECK_FAILED
    return if (Regex("""(?:^|\\s)uid=0(?:\\(|\\s|$)""").containsMatchIn(output)) {
        RootAccessState.GRANTED
    } else {
        RootAccessState.NOT_GRANTED
    }
}

fun rootStatusLabel(state: RootAccessState): String = when (state) {
    RootAccessState.UNKNOWN -> "ROOT не проверен"
    RootAccessState.GRANTED -> "ROOT подтверждён"
    RootAccessState.NOT_GRANTED -> "ROOT не предоставлен"
    RootAccessState.CHECK_FAILED -> "Проверка не выполнена"
}
