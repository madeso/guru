package com.madeso.guru.domain

object Timeline {
    /** Index of the item whose time is closest to [time], among [size] items sorted by [timeAt]; -1 when empty. */
    fun nearest(size: Int, time: Long, timeAt: (Int) -> Long): Int {
        if (size == 0) return -1
        var lo = 0
        var hi = size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (timeAt(mid) < time) lo = mid + 1 else hi = mid
        }
        return if (lo > 0 && time - timeAt(lo - 1) < timeAt(lo) - time) lo - 1 else lo
    }
}
