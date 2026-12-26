package com.systemcontrol.mobile

import android.content.Context

/**
 * Stores the recent battery history on-device.
 * The data remains private to this application and never leaves the phone.
 */
class BatteryHistoryStore(context: Context) {
    private val preferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    fun load(): List<BatteryHistorySample> =
        decodeBatteryHistory(preferences.getString(KEY_HISTORY, "").orEmpty())

    fun save(samples: List<BatteryHistorySample>) {
        preferences.edit()
            .putString(KEY_HISTORY, encodeBatteryHistory(samples))
            .apply()
    }

    private companion object {
        const val PREFERENCES_NAME = "system_control_battery_history"
        const val KEY_HISTORY = "samples_v1"
    }
}
