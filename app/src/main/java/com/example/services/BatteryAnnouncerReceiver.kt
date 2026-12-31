package com.example.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager

class BatteryAnnouncerReceiver(
    private val onEvent: (BatteryEvent) -> Unit
) : BroadcastReceiver() {

    private var lastLowAlerted = false
    private var lastFullAlerted = false

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        val bm = context?.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        var level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        var scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        if (level < 0 && context != null) {
            val sticky = runCatching {
                context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            }.getOrNull()
            level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        }
        val pct = if (level >= 0) {
            ((level * 100) / scale).coerceIn(0, 100)
        } else {
            (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1).coerceIn(-1, 100)
        }
        if (pct < 0) return

        when (action) {
            Intent.ACTION_POWER_CONNECTED -> {
                lastLowAlerted = false
                onEvent(BatteryEvent.Plugged(pct))
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                lastFullAlerted = false
                onEvent(BatteryEvent.Unplugged(pct))
            }
            Intent.ACTION_BATTERY_CHANGED -> {
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                onEvent(BatteryEvent.LevelChanged(pct, isCharging, lastLowAlerted, lastFullAlerted))
            }
        }
    }

    fun markLowAlerted(value: Boolean) {
        lastLowAlerted = value
    }

    fun markFullAlerted(value: Boolean) {
        lastFullAlerted = value
    }

    companion object {
        fun intentFilter(): IntentFilter = IntentFilter().apply {
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
    }
}

sealed interface BatteryEvent {
    data class Plugged(val percent: Int) : BatteryEvent
    data class Unplugged(val percent: Int) : BatteryEvent
    data class LevelChanged(
        val percent: Int,
        val isCharging: Boolean,
        val lowAlreadyAlerted: Boolean,
        val fullAlreadyAlerted: Boolean
    ) : BatteryEvent
}
