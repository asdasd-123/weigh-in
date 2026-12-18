package app.weighin.c20

import java.io.InputStream
import java.security.MessageDigest

// A full snapshot with a checksum so a partial cloud write is never accepted as a restore.
object BackupFile {
    private const val HEADER = "Weigh In v1,time_ms,weight_centikg,impedance_deciohm,heart_bpm"
    private const val LIMIT = 4 * 1024 * 1024

    private fun digest(body: ByteArray) = MessageDigest.getInstance("SHA-256").digest(body)
        .joinToString("") { "%02x".format(it) }

    fun encode(rows: List<Reading>): ByteArray {
        val body = buildString {
            appendLine(HEADER)
            rows.sortedBy { it.time }.forEach { appendLine("row,${it.time},${it.stored()}") }
        }.toByteArray()
        val data = body + "sha256,${digest(body)}\n".toByteArray()
        require(data.size <= LIMIT)
        return data
    }

    fun decode(input: InputStream, now: Long = System.currentTimeMillis()): List<Reading> {
        val buffer = ByteArray(8192)
        val bytes = java.io.ByteArrayOutputStream()
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            require(n > 0 && bytes.size() + n <= LIMIT)
            bytes.write(buffer,0,n)
        }
        val data = bytes.toByteArray()
        val lines = data.decodeToString().trimEnd().lines()
        require(lines.size >= 2 && lines.first() == HEADER)
        val body = lines.dropLast(1).joinToString("\n",postfix="\n").toByteArray()
        require(lines.last() == "sha256,${digest(body)}")
        val times = hashSetOf<Long>()
        return lines.drop(1).dropLast(1).map {
            val v = it.split(',')
            require(v.size == 5 && v[0] == "row")
            val time = v[1].toLong()
            val weight = v[2].toInt()
            val ohms = v[3].takeIf(String::isNotEmpty)?.toInt()
            val pulse = v[4].takeIf(String::isNotEmpty)?.toInt()
            require(time in 1..now && times.add(time))
            require(weight in 1..20000 && (ohms == null || ohms in 1..65534))
            require(pulse == null || pulse in 1..254)
            Reading(time,weight,ohms,pulse)
        }
    }

    fun additions(local: List<Reading>, imported: List<Reading>): List<Reading> {
        val existing = local.mapTo(hashSetOf()) { it.time }
        return imported.filter { it.time !in existing }
    }
}
