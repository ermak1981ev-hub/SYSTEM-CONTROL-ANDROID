package com.systemcontrol.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class DeveloperAccessTest {
    @Test fun developerOptionsHaveClearRussianStatus() {
        assertEquals("Включён", developerOptionsLabel(true))
        assertEquals("Выключен", developerOptionsLabel(false))
    }

    @Test fun usbDebuggingIsReportedSeparately() {
        assertEquals("Включена", debuggingLabel(true))
        assertEquals("Выключена", debuggingLabel(false))
    }

    @Test fun unavailableWirelessDebuggingIsNotReportedAsDisabled() {
        assertEquals("Недоступно", wirelessDebuggingLabel(null))
        assertEquals("Включена", wirelessDebuggingLabel(true))
        assertEquals("Выключена", wirelessDebuggingLabel(false))
    }

    @Test fun developerModeDoesNotImplyRoot() {
        assertEquals("ROOT не подтверждён", rootStatusLabel(false))
    }
}
