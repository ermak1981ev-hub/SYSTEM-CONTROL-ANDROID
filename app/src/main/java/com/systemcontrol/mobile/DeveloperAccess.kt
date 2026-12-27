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
    return if (Regex("""(?:^|\s)uid=0(?:\(|\s|$)""").containsMatchIn(output)) {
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

enum class SelinuxMode { ENFORCING, PERMISSIVE, DISABLED, UNKNOWN }

data class RootDiagnosticReport(
    val rootState: RootAccessState,
    val selinuxMode: SelinuxMode,
    val buildTags: String?,
    val capabilities: RootCapabilityReport = RootCapabilityReport(emptyList()),
    val systemAndroidVersion: String? = null,
    val processCount: Int? = null,
    val topMemoryProcesses: List<ProcessMemoryEntry> = emptyList(),
    val totalProcessRssKb: Long? = null
)

fun parseSelinuxMode(output: String, exitCode: Int): SelinuxMode {
    if (exitCode != 0) return SelinuxMode.UNKNOWN
    return when (output.trim().lowercase()) {
        "enforcing" -> SelinuxMode.ENFORCING
        "permissive" -> SelinuxMode.PERMISSIVE
        "disabled" -> SelinuxMode.DISABLED
        else -> SelinuxMode.UNKNOWN
    }
}

fun selinuxModeLabel(mode: SelinuxMode): String = when (mode) {
    SelinuxMode.ENFORCING -> "Enforcing · защита активна"
    SelinuxMode.PERMISSIVE -> "Permissive · нарушения регистрируются без блокировки"
    SelinuxMode.DISABLED -> "Disabled · SELinux отключён"
    SelinuxMode.UNKNOWN -> "Недоступно"
}

fun buildTagsLabel(buildTags: String?): String = when {
    buildTags.isNullOrBlank() -> "Недоступны"
    "test-keys" in buildTags -> "test-keys · тестовая сборка"
    "dev-keys" in buildTags -> "dev-keys · сборка разработчика"
    "release-keys" in buildTags -> "release-keys · релизная сборка"
    else -> buildTags
}

fun buildRootDiagnosticReport(
    identityOutput: String,
    identityExitCode: Int,
    selinuxOutput: String?,
    selinuxExitCode: Int?,
    buildTags: String?,
    propertyOutput: String? = null,
    propertyExitCode: Int? = null,
    processOutput: String? = null,
    processExitCode: Int? = null
): RootDiagnosticReport {
    val rootState = parseRootIdentity(identityOutput, identityExitCode)
    val selinuxMode = if (selinuxOutput != null && selinuxExitCode != null) {
        parseSelinuxMode(selinuxOutput, selinuxExitCode)
    } else {
        SelinuxMode.UNKNOWN
    }
    return RootDiagnosticReport(
        rootState = rootState,
        selinuxMode = selinuxMode,
        buildTags = buildTags?.takeIf { it.isNotBlank() },
        capabilities = buildRootCapabilityReport(
            rootState, selinuxMode, propertyOutput, propertyExitCode, processOutput, processExitCode
        ),
        systemAndroidVersion = propertyOutput?.trim()?.takeIf {
            rootState == RootAccessState.GRANTED && propertyExitCode == 0 && it.isNotEmpty()
        },
        processCount = if (rootState == RootAccessState.GRANTED) {
            parseProcessListCount(processOutput.orEmpty(), processExitCode ?: -1)
        } else null
        ,
        topMemoryProcesses = if (rootState == RootAccessState.GRANTED) {
            parseProcessMemorySnapshot(processOutput.orEmpty(), processExitCode ?: -1)
                ?.sortedByDescending { it.residentMemoryKb }
                ?.take(5)
                .orEmpty()
        } else emptyList(),
        totalProcessRssKb = if (rootState == RootAccessState.GRANTED) {
            parseProcessMemorySnapshot(processOutput.orEmpty(), processExitCode ?: -1)
                ?.let(::totalProcessRssKb)
        } else null
    )
}
