package app.weighin.c20

import androidx.health.connect.client.records.*
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class TestSharing {
    private val a = Reading(1700000000000,7205,5123,73)
    private val b = Reading(a.time + 86400000,7205)
    private val rows = listOf(a,b)
    private val profile = Profile(180, LocalDate.of(1990,1,1),true,false)
    private val none = emptyMap<String,String>()

    @Test fun androidRecordsMatchSelectedMeasurementsAndManifest() {
        assertEquals("android.permission.health.WRITE_WEIGHT",Export.WEIGHT.permission)
        assertEquals("android.permission.health.WRITE_HEART_RATE",Export.PULSE.permission)
        assertEquals("android.permission.health.WRITE_BODY_FAT",Export.FAT.permission)
        val w = HealthSample(a.time,72.05).record(Export.WEIGHT,1) as WeightRecord
        val p = HealthSample(a.time,73.0).record(Export.PULSE,2) as HeartRateRecord
        val f = HealthSample(a.time,19.2).record(Export.FAT,3) as BodyFatRecord
        assertEquals(72.05,w.weight.inKilograms,0.0001)
        assertEquals(Export.WEIGHT.id(a.time),w.metadata.clientRecordId)
        assertEquals(a.time,w.time.toEpochMilli())
        assertEquals(73L,p.samples.single().beatsPerMinute)
        assertEquals(w.time,p.samples.single().time)
        assertEquals(19.2,f.percentage.value,0.001)
        assertEquals(3L,f.metadata.clientRecordVersion)
    }

    @Test fun backupRoundTripsOptionalFields() {
        val data = BackupFile.encode(rows.reversed())
        assertArrayEquals(data,BackupFile.encode(rows))
        assertEquals(rows,BackupFile.decode(data.inputStream()))
        assertEquals(emptyList<Reading>(), BackupFile.decode(BackupFile.encode(emptyList()).inputStream()))
        assertEquals(rows.reversed(),storedRows(mapOf(a.time.toString() to a.stored(),
            b.time.toString() to b.stored(),"background" to true)))
    }

    @Test fun brokenBackupNeverRestoresPartially() {
        val data = BackupFile.encode(rows)
        val invalid = listOf(data.copyOf(data.size/2),data.decodeToString().replace("7205","1300").toByteArray(),
            BackupFile.encode(listOf(a,a)), BackupFile.encode(listOf(a.copy(rawKg=0))),
            BackupFile.encode(listOf(b.copy(bpm=255))),BackupFile.encode(listOf(a.copy(ohm10=65535))),
            "unknown".toByteArray())
        invalid.forEach { bytes -> assertThrows(IllegalArgumentException::class.java) {
            BackupFile.decode(bytes.inputStream())
        } }
        assertThrows(IllegalArgumentException::class.java) { BackupFile.decode(data.inputStream(),a.time) }
    }

    @Test fun restoringSkipsExistingKeysAndKeepsSameWeightAtOtherTimes() {
        assertEquals(listOf(b),BackupFile.additions(listOf(a.copy(rawKg=7300)),rows))
        assertTrue(BackupFile.additions(rows,rows).isEmpty())
    }

    @Test fun newReadingsOnlyAndOptionalHistory() {
        val onlyNew = planChanges(rows,Export.WEIGHT,b.time,null,none)
        assertEquals(listOf(HealthSample(b.time,72.05)),onlyNew.write)
        assertEquals(2,planChanges(rows,Export.WEIGHT,0,null,none).write.size)
        assertEquals(listOf(HealthSample(a.time,73.0)),planChanges(rows,Export.PULSE,0,null,none).write)
    }

    @Test fun latePulseAndRetriesAreIdempotent() {
        val sent = mapOf(Export.WEIGHT.id(a.time) to "72.05")
        assertTrue(planChanges(listOf(a),Export.WEIGHT,0,null,sent).write.isEmpty())
        assertEquals(1,planChanges(listOf(a),Export.PULSE,0,null,sent).write.size)
        val pending = mapOf(Export.WEIGHT.id(a.time) to "pending")
        assertEquals(1,planChanges(listOf(a),Export.WEIGHT,0,null,pending).write.size)
    }

    @Test fun deletionOnlyTouchesMatchingExports() {
        val ledger = mapOf(Export.WEIGHT.id(a.time) to "72.05", Export.WEIGHT.id(b.time) to "72.05",
            Export.FAT.id(a.time) to "pending","version" to 4L)
        val plan = planChanges(listOf(b),Export.WEIGHT,b.time,null,ledger)
        assertEquals(listOf(Export.WEIGHT.id(a.time)),plan.remove)
        assertTrue(plan.write.isEmpty())
        assertTrue(planChanges(rows,Export.FAT,0,null,ledger).remove.isEmpty())
        assertEquals(listOf(Export.FAT.id(a.time)),planChanges(emptyList(),Export.FAT,0,null,ledger).remove)
    }

    @Test fun estimatesRequireBothImpedanceAndProfile() {
        assertTrue(planChanges(rows,Export.FAT,0,null,none).write.isEmpty())
        val sample = planChanges(rows,Export.FAT,0,profile,none).write.single()
        assertEquals(a.time,sample.time)
        assertEquals(profile.estimate(a,a.at().toLocalDate())!!.fat!!,sample.value,0.001)
        val ledger = mapOf(Export.FAT.id(a.time) to sample.value.toString())
        assertTrue(planChanges(rows,Export.FAT,0,profile,ledger).write.isEmpty())
        assertEquals(1,planChanges(rows,Export.FAT,0,profile.copy(height=183),ledger).write.size)
    }
}
