package app.weighin.c20

import java.time.*

data class SampleDay(val mean: Double, val count: Long)
data class SourceHistory(val source: String, val days: Map<LocalDate, SampleDay>, val total: Long) {
    fun points() = days.map { (date,summary) -> Point(date,summary.mean) }.sortedBy { it.day }
}

// Bound memory by days and sources. A watch can provide millions of pulse samples.
class HistorySeries(private val metric: Measure, private val window: Schedule,
                    private val start: Instant, private val end: Instant,
                    private val ownPackage: String, private val zone: ZoneId) {
    private class Sum(var total: Double = 0.0, var count: Long = 0)
    private val totals = mutableMapOf<String,Long>()
    private val groups = mutableMapOf<String,MutableMap<LocalDate,Sum>>()

    init { require(metric == Measure.HEART || metric == Measure.FAT) }

    fun add(source: String, instant: Instant, value: Double) {
        if (source == ownPackage || instant < start || instant >= end || !value.isFinite()) return
        if (metric == Measure.FAT && value !in 0.0..100.0) return
        if (metric == Measure.HEART && value !in 1.0..300.0) return
        totals[source] = (totals[source] ?: 0L) + 1
        val local = instant.atZone(zone)
        if (!window.active(local.toLocalTime())) return
        val days = groups.getOrPut(source) { mutableMapOf() }
        val bucket = days.getOrPut(local.toLocalDate()) { Sum() }
        bucket.total += value
        bucket.count++
    }

    fun finish() = totals.map { (source,n) ->
        val days = groups[source].orEmpty().mapValues { (_,sum) -> SampleDay(sum.total/sum.count,sum.count) }
        SourceHistory(source,days,n)
    }.sortedWith(compareByDescending<SourceHistory> { it.days.size }.thenBy { it.source })
}

// Optional continuity without averaging measurements made by different devices on the same day.
fun fillMissingDays(local: List<Point>, other: List<Point>): List<Point> =
    (local + other).distinctBy { it.day }.sortedBy { it.day }

fun chartSeries(local: List<Point>, external: List<Point>?, enabled: Boolean, fill: Boolean): List<Point> =
    when {
        !enabled -> local
        fill -> fillMissingDays(local,external.orEmpty())
        else -> external.orEmpty()
    }
