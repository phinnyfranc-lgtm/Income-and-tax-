package com.aurum.wealth

import android.os.SystemClock

object LockGuard {
    var graceUntil = 0L
    fun allowPicker() { graceUntil = SystemClock.elapsedRealtime() + 180_000 }
}
