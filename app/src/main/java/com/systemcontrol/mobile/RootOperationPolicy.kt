package com.systemcontrol.mobile

enum class RootOperationRisk { LOW, MEDIUM, HIGH, CRITICAL }

enum class RootOperationDecision {
    ALLOWED_READ_ONLY,
    REQUIRES_ROOT,
    REQUIRES_CONFIRMATION,
    REQUIRES_REVIEW,
    BLOCKED_UNSUPPORTED
}

enum class RootOperation(
    val risk: RootOperationRisk,
    val requiresRoot: Boolean,
    val isReadOnly: Boolean,
    val isImplemented: Boolean,
    val description: String
) {
    READ_SYSTEM_DIAGNOSTICS(
        RootOperationRisk.LOW, false, true, true,
        "Чтение системных диагностических параметров без изменения настроек."
    ),
    READ_PRIVILEGED_PROCESS_DETAILS(
        RootOperationRisk.LOW, true, true, false,
        "Расширенное чтение сведений о процессах. Пока не реализовано."
    ),
    CLEAR_APPLICATION_CACHE(
        RootOperationRisk.MEDIUM, true, false, false,
        "Очистка кэша приложений может привести к повторной загрузке данных и потере временного состояния."
    ),
    DELETE_SYSTEM_FILE(
        RootOperationRisk.HIGH, true, false, false,
        "Удаление системных файлов может нарушить загрузку или работу Android."
    ),
    CHANGE_SELINUX_POLICY(
        RootOperationRisk.CRITICAL, true, false, false,
        "Изменение политики SELinux снижает или меняет системную защиту."
    )
}

/**
 * Central guard for future privileged operations. This only evaluates policy;
 * it never executes a shell command or changes the device.
 */
fun evaluateRootOperation(
    operation: RootOperation,
    rootState: RootAccessState,
    userConfirmed: Boolean
): RootOperationDecision {
    if (!operation.isImplemented) {
        return if (operation.isReadOnly && operation.requiresRoot &&
            rootState != RootAccessState.GRANTED
        ) RootOperationDecision.REQUIRES_ROOT else RootOperationDecision.BLOCKED_UNSUPPORTED
    }

    if (operation.requiresRoot && rootState != RootAccessState.GRANTED) {
        return RootOperationDecision.REQUIRES_ROOT
    }

    if (operation.isReadOnly) return RootOperationDecision.ALLOWED_READ_ONLY
    if (!userConfirmed) return RootOperationDecision.REQUIRES_CONFIRMATION
    return RootOperationDecision.REQUIRES_REVIEW
}

fun rootOperationRiskLabel(risk: RootOperationRisk): String = when (risk) {
    RootOperationRisk.LOW -> "Низкий"
    RootOperationRisk.MEDIUM -> "Средний"
    RootOperationRisk.HIGH -> "Высокий"
    RootOperationRisk.CRITICAL -> "Критический"
}

fun rootOperationDecisionLabel(decision: RootOperationDecision): String = when (decision) {
    RootOperationDecision.ALLOWED_READ_ONLY -> "Разрешена диагностика"
    RootOperationDecision.REQUIRES_ROOT -> "Нужен подтверждённый ROOT"
    RootOperationDecision.REQUIRES_CONFIRMATION -> "Требуется подтверждение"
    RootOperationDecision.REQUIRES_REVIEW -> "Требуется дополнительная проверка"
    RootOperationDecision.BLOCKED_UNSUPPORTED -> "Операция заблокирована"
}
