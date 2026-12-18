package app.weighin.c20

import java.time.*

enum class Mode(val title: String) { SCHEDULED("Scheduled"), ALWAYS("Always"), MANUAL("Manual") }
enum class ScanMode { OFF, VISIBLE_ONLY, BACKGROUND }

data class Schedule(val mode: Mode = Mode.SCHEDULED, val start: LocalTime = LocalTime.of(5,0),
                    val end: LocalTime = LocalTime.of(8,0)) {
    init { require(start != end) }
    // Time windows also drive trend filters and alarms, independently of app visibility.
    fun active(at: LocalTime): Boolean = when (mode) {
        Mode.ALWAYS -> true
        Mode.MANUAL -> false
        Mode.SCHEDULED -> if(start < end) at >= start && at < end else at >= start || at < end
    }

    fun scanAt(at: LocalTime, visible: Boolean): ScanMode = when {
        active(at) -> ScanMode.BACKGROUND
        visible -> ScanMode.VISIBLE_ONLY
        else -> ScanMode.OFF
    }

    // Consider both occurrences of a repeated local time and the instant the clocks change.
    fun next(now: ZonedDateTime): Instant? {
        if(mode != Mode.SCHEDULED) return null
        val rules=now.zone.rules
        val edges=mutableListOf<Instant>()
        for(day in 0L..2L) for(time in listOf(start,end)) {
            val local=now.toLocalDate().plusDays(day).atTime(time)
            for(offset in rules.getValidOffsets(local)) edges.add(local.toInstant(offset))
        }
        rules.nextTransition(now.toInstant())?.let { edges.add(it.instant) }
        return edges.filter { it > now.toInstant() }.sorted().first { t ->
            active(t.minusNanos(1).atZone(now.zone).toLocalTime()) != active(t.atZone(now.zone).toLocalTime())
        }
    }
}
