package com.xmankevin.lightspot.core.migration

class InMemoryLedgerWatermarkBackend : LedgerWatermarkBackend {
    var value: LedgerWatermark? = null
        private set

    override fun read(): LedgerWatermark? = value

    override fun write(watermark: LedgerWatermark): Boolean {
        value = watermark
        return true
    }
}

class InMemoryMigrationSlotBackend : MigrationSlotBackend {
    var slotA: String = ""
    var slotB: String = ""
    var activeSlot: String? = null
    var truncateNextWrite: Boolean = false
    var failNextCommit: Boolean = false

    override fun readActiveSlotName(): String? = activeSlot

    override fun readSlot(slot: String): String? {
        val raw = if (slot == "a") slotA else slotB
        return raw.takeIf { it.isNotBlank() }
    }

    override fun writeSlot(slot: String, encoded: String): Boolean {
        if (failNextCommit) {
            failNextCommit = false
            return false
        }
        val value = if (truncateNextWrite) {
            truncateNextWrite = false
            encoded.take(12)
        } else {
            encoded
        }
        if (slot == "a") slotA = value else slotB = value
        return true
    }

    override fun writeActiveSlotName(slot: String): Boolean {
        if (failNextCommit) {
            failNextCommit = false
            return false
        }
        activeSlot = slot
        return true
    }

    fun corruptActiveSlot() {
        when (activeSlot) {
            "a" -> slotA = "truncated-or-corrupt"
            "b" -> slotB = "truncated-or-corrupt"
        }
    }
}
