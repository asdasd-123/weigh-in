package app.weighin.c20

import kotlin.math.roundToInt

data class ExternalWeight(val time: Long, val kg: Double, val source: String, val id: String)
data class ChartWeight(val reading: Reading, val source: String, val id: String)

fun List<ChartWeight>.visibleWeights(hidden: Set<String>) =
    filterNot { it.id in hidden }.map { it.reading }

// Only Trends sees this merged list. Keep the local measurement when multiple
// writers reported the same weigh-in, including copies rounded to a minute.
fun extraWeights(local: List<Reading>, external: List<ExternalWeight>, ownPackage: String,
                 now: Long): List<ChartWeight> {
    val seen = local.mapTo(hashSetOf()) { it.time }
    val localByWeight = local.groupBy { it.rawKg }.mapValues { (_,rows) -> rows.map { it.time }.sorted() }
    val last = mutableMapOf<Int,Long>()
    val result = mutableListOf<ChartWeight>()
    for (r in external.sortedBy { it.time }) {
        if (r.source == ownPackage || r.time !in 1..now || !r.kg.isFinite() || r.kg !in 0.01..1000.0) continue
        val kg = (100 * r.kg).roundToInt()
        if (r.time in seen || r.time - (last[kg] ?: -60001L) <= 60000L) continue
        val times = localByWeight[kg]
        if (times != null) {
            val i = times.binarySearch(r.time - 60000L).let { if (it < 0) -it - 1 else it }
            if (i < times.size && times[i] <= r.time + 60000L) continue
        }
        seen.add(r.time)
        last[kg] = r.time
        result.add(ChartWeight(Reading(r.time,kg),r.source,r.id))
    }
    return result
}
