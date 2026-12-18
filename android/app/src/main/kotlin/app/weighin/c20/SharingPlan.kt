package app.weighin.c20

enum class Export(val title: String) {
    WEIGHT("Weight"), PULSE("Heart rate"), FAT("Body fat · Wu estimate");

    fun sample(row: Reading, profile: Profile?): Double? = when (this) {
        WEIGHT -> row.rawKg / 100.0
        PULSE -> row.bpm?.takeIf { it in 1..254 }?.toDouble()
        FAT -> profile?.estimate(row, row.at().toLocalDate())?.fat
    }

    fun id(time: Long) = "c20-$name-$time"
}

data class HealthSample(val time: Long, val value: Double)
data class Changes(val write: List<HealthSample>, val remove: List<String>)

// The journal only covers this app's exports. Never infer a deletion from a
// disabled metric, a missing profile or the user's trend filter.
fun planChanges(rows: List<Reading>, kind: Export, since: Long, profile: Profile?,
                journal: Map<String, *>): Changes {
    val present = rows.mapTo(hashSetOf()) { kind.id(it.time) }
    val remove = journal.keys.filter { it.startsWith("c20-${kind.name}-") && it !in present }
    val write = rows.mapNotNull { r ->
        if (r.time < since) return@mapNotNull null
        val value = kind.sample(r,profile) ?: return@mapNotNull null
        if (journal[kind.id(r.time)] == value.toString()) null else HealthSample(r.time,value)
    }
    return Changes(write,remove)
}

fun Reading.stored() = listOf(rawKg,ohm10,bpm).joinToString(",") { it?.toString().orEmpty() }

fun storedRows(values: Map<String, *>) = values.mapNotNull { (key, value) ->
    val time = key.toLongOrNull() ?: return@mapNotNull null
    val v = value.toString().split(",")
    Reading(time,v[0].toInt(),v[1].toIntOrNull(),v[2].toIntOrNull())
}.sortedByDescending { it.time }
