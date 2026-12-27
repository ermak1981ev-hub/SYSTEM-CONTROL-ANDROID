package com.systemcontrol.mobile

enum class RootCapability {
    PRIVILEGED_SHELL,
    SELINUX_STATUS,
    SYSTEM_PROPERTY_READ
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
    propertyExitCode: Int?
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
            )
        )
    )
}
