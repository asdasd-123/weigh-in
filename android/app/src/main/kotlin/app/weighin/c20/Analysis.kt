package app.weighin.c20

import java.time.*
import java.time.temporal.ChronoUnit

data class Profile(val height: Int, val birth: LocalDate, val male: Boolean, val athlete: Boolean) {
    fun ageAt(day: LocalDate): Int {
        val years = day.year - birth.year
        return years - if (day < birth.plusYears(years.toLong())) 1 else 0
    }

    // See docs/estimates.md. The P3 comparison adapts Skriipt's MIT-licensed v3 model.
    fun estimate(r: Reading, day: LocalDate): Estimate? {
        val age = ageAt(day)
        val z = (r.ohm10 ?: return null) / 10.0
        if (age !in 18..99 || height !in 90..220 || z !in 200.0..1200.0 || r.rawKg !in 1000..20000) return null
        val kg = r.rawKg / 100.0
        val ffm = 13.055 + 0.204 * kg + 0.394 * height * height / z - 0.136 * age + (if (male) 8.125 else 0.0)
        val fat = if (age <= 75 && ffm > 0 && ffm < kg) 100 * (kg - ffm) / kg else null

        val w = r.rawKg / 10
        val metres = height / 100.0
        val raw = metres * metres * 9.058 + 12.226 + w * 0.032 - z * 0.0068 - age * 0.0542
        var lean = raw - when { male -> 0.8; age < 50 -> 9.25; else -> 7.25 }
        if (male) {
            if (w < 610) lean *= 0.98
        } else {
            if (w < 500) lean *= 1.02
            if (w > 600) lean *= 0.96
            if (height > 160) lean *= 1.03
        }
        var mass = w / 10.0 - lean
        if (athlete) mass = if (male) mass * 0.778 - 0.93 else mass * 0.992 - 1.5
        val rate = (mass * 10000 / w).coerceIn(50.0, 750.0).toInt()
        var bone = (raw * 0.5158 - if (male) 1.802 else 2.4569).toInt()
        bone += if (bone < 23) -1 else 1
        if (athlete) bone += when { bone < 20 -> 1; bone < 30 -> 2; else -> 3 }
        val muscle = w - w * rate / 1000 - bone
        if (muscle !in 1 until w) return null
        return Estimate(fat, rate / 10.0, muscle / 10.0)
    }
}

data class Estimate(val fat: Double?, val comparison: Double, val muscle: Double)

enum class Measure(val label: String, val unit: String, val digits: Int) {
    WEIGHT("Weight","kg",2), FAT("Body fat","%",1), MUSCLE("Muscle","kg",1),
    COMPARISON("P3 fat","%",1), IMPEDANCE("Impedance","Ω",1), HEART("Heart rate","bpm",0);

    val needsProfile get() = this == FAT || this == MUSCLE || this == COMPARISON
    fun format(value: Double) = "%.${digits}f".format(value) + if (unit == "%") unit else " $unit"
    fun value(row: Reading, date: LocalDate, profile: Profile?) = when (this) {
        WEIGHT -> row.rawKg / 100.0
        FAT -> profile?.estimate(row, date)?.fat
        COMPARISON -> profile?.estimate(row, date)?.comparison
        MUSCLE -> profile?.estimate(row, date)?.muscle
        IMPEDANCE -> row.ohm10?.div(10.0)
        HEART -> row.bpm?.toDouble()
    }
}

data class Point(val day: LocalDate, val value: Double)
val trendRanges = mapOf(7 to "7 days", 30 to "30 days", 90 to "90 days", 0 to "All")

fun trendPeriod(saved: Int, externalWeights: Boolean): Int =
    saved.takeIf { it in trendRanges } ?: if (externalWeights) 0 else 30

// Daily points are sorted by date. Missing days still contribute to the elapsed time.
fun List<Point>.elapsedDays(): Long =
    if (isEmpty()) 0L else ChronoUnit.DAYS.between(first().day,last().day)

fun Reading.at(zone: ZoneId = ZoneId.systemDefault()) = Instant.ofEpochMilli(time).atZone(zone)

// Use actual calendar days on the x-axis. Each day contributes once, even with repeat weigh-ins.
fun daily(rows: List<Reading>, metric: Measure, profile: Profile?, window: Schedule,
          today: LocalDate, days: Int, zone: ZoneId = ZoneId.systemDefault()): List<Point> =
    rows.mapNotNull { row ->
        val at = row.at(zone)
        val day = at.toLocalDate()
        if (!window.active(at.toLocalTime()) || day > today ||
            (days > 0 && ChronoUnit.DAYS.between(day, today) >= days)) return@mapNotNull null
        metric.value(row, day, profile)?.let { Point(day, it) }
    }.groupBy { it.day }.toSortedMap().map { (day, samples) -> Point(day, samples.map { it.value }.average()) }

data class Week(val monday: LocalDate, val days: Int, val mean: Double)

fun weekly(points: List<Point>) = points.groupBy { it.day.with(DayOfWeek.MONDAY) }
    .map { (monday, days) -> Week(monday, days.size, days.map { it.value }.average()) }
    .sortedByDescending { it.monday }

fun List<Reading>.withoutEntry(time: Long) = filterNot { it.time == time }
