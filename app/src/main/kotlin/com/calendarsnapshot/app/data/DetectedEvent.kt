package com.calendarsnapshot.app.data

import java.util.Calendar
import java.util.UUID

data class DetectedEvent(
    val id: UUID = UUID.randomUUID(),
    val title: String,
    val date: Calendar,
    val endDate: Calendar? = null,
    val isAllDay: Boolean = false,
    val rawText: String = "",
    var selected: Boolean = true
) {
    fun toDisplayDate(): String {
        val start = "%04d-%02d-%02d".format(
            date.get(Calendar.YEAR),
            date.get(Calendar.MONTH) + 1,
            date.get(Calendar.DAY_OF_MONTH)
        )
        val end = endDate?.let {
            "%04d-%02d-%02d".format(it.get(Calendar.YEAR), it.get(Calendar.MONTH) + 1, it.get(Calendar.DAY_OF_MONTH))
        }
        return if (end != null && end != start) "$start – $end" else start
    }

    fun toDisplayTime(): String {
        if (isAllDay) return "All-day"
        val h = date.get(Calendar.HOUR_OF_DAY)
        val m = date.get(Calendar.MINUTE)
        return "%02d:%02d".format(h, m)
    }
}
