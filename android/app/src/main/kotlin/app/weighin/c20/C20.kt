package app.weighin.c20

data class Frame(val rawKg: Int, val stable: Boolean, val final: Boolean, val ohm10: Int?, val bpm: Int?, val failed: Boolean) {
    companion object {
        fun decode(b: ByteArray): Frame? {
            if (b.size != 18 && b.size != 24) return null
            fun u(i: Int) = b[i].toInt() and 255
            fun le(i: Int) = u(i) or (u(i+1) shl 8)
            val f = u(10)
            val weight = le(12)
            if (f and 1 == 0 || weight > 20000) return null
            val failed = f and 48 == 48
            val z = if (f and 48 == 32 && b.size >= 19) le(17).takeIf { it in 1..65534 } else null
            val hr = if (f and 128 != 0 && !failed) u(15).takeIf { it in 1..254 } else null
            return Frame(weight, f and 4 != 0, u(11) and 128 != 0, z, hr, failed)
        }
    }
}

data class Reading(val time: Long, val rawKg: Int, val ohm10: Int? = null, val bpm: Int? = null)
class Session {
    var reading: Reading? = null
        private set
    var status = "Listening for C20"
        private set
    var last = -1L
        private set
    private var live = false
    private var locked = -60000L
    private var accepting = false
    private var device = ""

    private var pendingWeight = 0
    private var pendingSince = 0L
    private var pendingDevice = ""
    private var discardedWeight = 0

    fun discard(time: Long) {
        if (reading?.time != time) return
        discardedWeight = reading!!.rawKg
        expire()
        reading = null
        status = "Listening for C20"
    }

    fun expire() {
        pendingWeight = 0
        if (live) status = "No settled weight"
        if (accepting) status = "Saved"
        live = false
        accepting = false
    }

    // Only return a row for a new lock or additional information belonging to it.
    fun accept(id: String, f: Frame, ms: Long, wallTime: Long, background: Boolean = false, previous: Reading? = null): Reading? {
        if (ms < last) return null
        if (ms-last > (if (accepting) 21000 else 6000)) expire()
        if ((live || accepting) && device != id) return null
        last = ms
        if (f.rawKg == 0) { expire(); return null }
        if (!f.stable && !f.final) {
            if (ms-locked < 5000) return null
            pendingWeight = 0
            device = id
            live = true
            accepting = false
            status = "Settling"
            reading = null
            return null
        }
        if (!f.stable) return null
        // A low-duty scan can miss the entire live phase. Require two separate
        // matching, non-final lock broadcasts and reject a repeated result.
        if (!live && !accepting) {
            if (!background || f.final || ms-locked < 25000) return null
            // Ignore extras from the discarded lock for the full update interval.
            if (f.rawKg == discardedWeight && ms-locked <= 45000 && id == device) return null
            if (previous != null && wallTime - previous.time in 0L..25000L && f.rawKg == previous.rawKg) return null
            if (pendingWeight != f.rawKg || id != pendingDevice || ms-pendingSince > 6000) {
                pendingWeight = f.rawKg
                pendingSince = ms
                pendingDevice = id
                return null
            }
            if (ms-pendingSince < 70) return null
            pendingWeight = 0
            device = id
            live = true
        }
        val fresh = live
        if (live) {
            discardedWeight = 0
            live = false
            accepting = true
            locked = ms
            reading = Reading(wallTime, f.rawKg)
        } else if (ms-locked > 45000 || reading?.rawKg != f.rawKg) return null
        val before = reading ?: return null
        val next = before.copy(ohm10 = f.ohm10 ?: before.ohm10, bpm = f.bpm ?: before.bpm)
        status = when {
            f.failed || f.final || next.bpm != null -> "Saved"
            next.ohm10 != null -> "Impedance saved"
            else -> "Weight saved"
        }
        reading = next
        return next.takeIf { it != before || fresh }
    }
}
