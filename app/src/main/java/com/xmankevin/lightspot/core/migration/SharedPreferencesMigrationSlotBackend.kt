package com.xmankevin.lightspot.core.migration

import android.content.Context
import android.content.SharedPreferences

class SharedPreferencesMigrationSlotBackend(
    private val prefs: SharedPreferences,
) : MigrationSlotBackend {
    override fun readActiveSlotName(): String? = prefs.getString(KEY_ACTIVE, null)

    override fun readSlot(slot: String): String? = prefs.getString(slotKey(slot), null)

    override fun writeSlot(slot: String, encoded: String): Boolean =
        prefs.edit().putString(slotKey(slot), encoded).commit()

    override fun writeActiveSlotName(slot: String): Boolean =
        prefs.edit().putString(KEY_ACTIVE, slot).commit()

    companion object {
        internal const val KEY_ACTIVE = "active_slot"
        internal const val KEY_SLOT_A = "slot_a"
        internal const val KEY_SLOT_B = "slot_b"

        private fun slotKey(slot: String) = "slot_$slot"

        fun from(context: Context): SharedPreferencesMigrationSlotBackend {
            return SharedPreferencesMigrationSlotBackend(
                context.getSharedPreferences(MigrationStateBootstrap.PREFS_NAME, Context.MODE_PRIVATE),
            )
        }
    }
}
