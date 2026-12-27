package com.systemcontrol.mobile

enum class RootCapability {
    PRIVILEGED_SHELL,
    SELINUX_STATUS,
    SYSTEM_PROPERTY_READ,
    PROCESS_LIST_READ,
    PROCESS_MEMORY_READ
}

enum class RootCapabilityState {
    AVAILABLE,
    UNAVAILABLE,
    NOT_CHECKED
}

data class RootCapabilityStatus(
    val capability: RootCapability,
    val state: RootCapabilityState,
    val detail: String
)

data class RootCapabilityReport(
    val items: List<RootCapabilityStatus>
) {
    fun stateOf(capability: RootCapability): RootCapabilityState =
        items.firstOrNull { it.capability == capability }?.state
            ?: RootCapabilityState.NOT_CHECKED
}

fun rootCapabilityLabel(capability: RootCapability): String = when (capability) {
    RootCapability.PRIVILEGED_SHELL -> "Привилегированная оболочка"
    RootCapability.SELINUX_STATUS -> "Чтение статуса SELinux"
    RootCapability.SYSTEM_PROPERTY_READ -> "Чтение системных свойств"
    RootCapability.PROCESS_LIST_READ -> "Чтение списка процессов"
    RootCapability.PROCESS_MEMORY_READ -> "Анализ памяти процессов"
}

fun rootCapabilityStateLabel(state: RootCapabilityState): String = when (state) {
    RootCapabilityState.AVAILABLE -> "Доступно"
    RootCapabilityState.UNAVAILABLE -> "Недоступно"
    RootCapabilityState.NOT_CHECKED -> "Не проверено"
}

/**
 * Builds a conservative capability list from observed command results.
 * This list describes read-only checks only; it does not imply write access
 * to protected Android areas or bypass platform restrictions.
 */
fun buildRootCapabilityReport(
    rootState: RootAccessState,
    selinuxMode: SelinuxMode,
    propertyOutput: String?,
    propertyExitCode: Int?,
    processOutput: String? = null,
    processExitCode: Int? = null
): RootCapabilityReport {
    val rootCapabilityState = when (rootState) {
        RootAccessState.GRANTED -> RootCapabilityState.AVAILABLE
        RootAccessState.NOT_GRANTED -> RootCapabilityState.UNAVAILABLE
        RootAccessState.UNKNOWN, RootAccessState.CHECK_FAILED -> RootCapabilityState.NOT_CHECKED
    }
    val selinuxCapabilityState = if (selinuxMode == SelinuxMode.UNKNOWN) {
        RootCapabilityState.NOT_CHECKED
    } else {
        RootCapabilityState.AVAILABLE
    }
    val propertyCapabilityState = when {
        rootState == RootAccessState.NOT_GRANTED -> RootCapabilityState.UNAVAILABLE
        rootState != RootAccessState.GRANTED -> RootCapabilityState.NOT_CHECKED
        propertyExitCode == 0 && !propertyOutput.isNullOrBlank() -> RootCapabilityState.AVAILABLE
        else -> RootCapabilityState.UNAVAILABLE
    }
    val processCapabilityState = when {
        rootState == RootAccessState.NOT_GRANTED -> RootCapabilityState.UNAVAILABLE
        rootState != RootAccessState.GRANTED -> RootCapabilityState.NOT_CHECKED
        parseProcessListCount(processOutput.orEmpty(), processExitCode ?: -1) != null ->
            RootCapabilityState.AVAILABLE
        else -> RootCapabilityState.UNAVAILABLE
    }

    return RootCapabilityReport(
        items = listOf(
            RootCapabilityStatus(
                RootCapability.PRIVILEGED_SHELL,
                rootCapabilityState,
                when (rootCapabilityState) {
                    RootCapabilityState.AVAILABLE -> "Команда su подтвердила uid=0."
                    RootCapabilityState.UNAVAILABLE -> "Команда su не предоставила привилегии root."
                    RootCapabilityState.NOT_CHECKED -> "Проверка root не завершилась подтверждённым результатом."
                }
            ),
            RootCapabilityStatus(
                RootCapability.SELINUX_STATUS,
                selinuxCapabilityState,
                if (selinuxCapabilityState == RootCapabilityState.AVAILABLE) {
                    "Режим SELinux успешно прочитан."
                } else {
                    "Статус SELinux не удалось достоверно прочитать."
                }
            ),
            RootCapabilityStatus(
                RootCapability.SYSTEM_PROPERTY_READ,
                propertyCapabilityState,
                when (propertyCapabilityState) {
                    RootCapabilityState.AVAILABLE -> "Получено системное свойство через подтверждённый root-сеанс."
                    RootCapabilityState.UNAVAILABLE -> "Чтение свойства не подтверждено."
                    RootCapabilityState.NOT_CHECKED -> "Проверка свойства не выполнялась без подтверждённого root."
                }
            ),
            RootCapabilityStatus(
                RootCapability.PROCESS_LIST_READ,
                processCapabilityState,
                when (processCapabilityState) {
                    RootCapabilityState.AVAILABLE -> "Список процессов получен через подтверждённый root-сеанс."
                    RootCapabilityState.UNAVAILABLE -> "Список процессов получить не удалось."
                    RootCapabilityState.NOT_CHECKED -> "Проверка не выполнялась без подтверждённого root."
                }
            ),
            RootCapabilityStatus(
                RootCapability.PROCESS_MEMORY_READ,
                when {
                    rootState == RootAccessState.NOT_GRANTED -> RootCapabilityState.UNAVAILABLE
                    rootState != RootAccessState.GRANTED -> RootCapabilityState.NOT_CHECKED
                    parseProcessMemorySnapshot(processOutput.orEmpty(), processExitCode ?: -1) != null ->
                        RootCapabilityState.AVAILABLE
                    else -> RootCapabilityState.UNAVAILABLE
                },
                when {
                    rootState != RootAccessState.GRANTED -> "Анализ не выполнялся без подтверждённого root."
                    parseProcessMemorySnapshot(processOutput.orEmpty(), processExitCode ?: -1) != null ->
                        "RSS прочитан по заголовку ps; значения показаны в KiB."
                    else -> "В выводе ps нет достоверных столбцов PID, RSS и NAME."
                }
            )
        )
    )
}

/**
 * Counts process rows from the fixed read-only "ps -A" command.
 * The parser accepts common Android USER/PID and PID-first layouts.
 */
fun parseProcessListCount(output: String, exitCode: Int): Int? {
    if (exitCode != 0) return null
    val lines = output.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
    if (lines.isEmpty()) return null
    val headerIndex = lines.indexOfFirst { line ->
        val columns = line.split(Regex("\\s+"))
        columns.any { it.equals("PID", ignoreCase = true) } &&
            (columns.any { it.equals("USER", ignoreCase = true) } ||
                columns.any { it.equals("PPID", ignoreCase = true) })
    }
    val rows = if (headerIndex >= 0) lines.drop(headerIndex + 1) else lines
    val count = rows.count { line ->
        val columns = line.split(Regex("\\s+"))
        columns.size >= 2 && (
            columns[1].toIntOrNull() != null ||
                columns[0].toIntOrNull() != null
            )
    }
    return count.takeIf { headerIndex >= 0 || it > 0 }
}
