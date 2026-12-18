package app.weighin.c20

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class TestExternalWeights {
    private val day = LocalDate.of(2025,1,6)
    private val t = day.atTime(6,30).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val original = ExternalWeight(t,72.049999,"other","first")
    private val local = Reading(t,7205,5000,75)
    private fun merge(vararg rows: ExternalWeight, ours: List<Reading> = emptyList()) =
        extraWeights(ours,rows.toList(),"weighin",t+86400000).visibleWeights(emptySet())

    @Test fun hidingIsReversibleAndSurvivesARefresh() {
        val source = listOf(original,original.copy(time=t+86400000,id="second"))
        val entries = extraWeights(emptyList(),source,"weighin",t+86400000)
        assertEquals(listOf(Reading(t+86400000,7205)),entries.visibleWeights(setOf("first")))
        assertEquals(2,entries.visibleWeights(emptySet()).size)
        assertEquals(1,extraWeights(emptyList(),source.reversed(),"weighin",t+86400000)
            .visibleWeights(setOf("first")).size)
        assertEquals(2,entries.visibleWeights(setOf("unrelated")).size)
    }

    @Test fun readPermissionsMatchManifest() {
        assertEquals("android.permission.health.READ_WEIGHT",readWeight)
        assertEquals("android.permission.health.READ_HEALTH_DATA_HISTORY",readHistory)
    }

    @Test fun localWinsOverSameTimestampAndRoundedTime() {
        val rows = listOf(local)
        assertTrue(merge(original.copy(kg=80.0),original.copy(time=t-60000),
            original.copy(time=t+60000),ours=rows).isEmpty())
        assertEquals(listOf(local),rows)
        assertEquals(1,merge(original.copy(time=t+60001),ours=rows).size)
    }

    @Test fun duplicatesAcrossAppsDoNotHideLaterWeighIns() {
        val next = original.copy(time=t+86400000)
        val extra = merge(next,original.copy(source="third",time=t+100),original)
        assertEquals(listOf(Reading(t,7205),Reading(next.time,7205)),extra)
        assertTrue(merge(original.copy(source="weighin")).isEmpty())
        assertEquals(2,merge(original,original.copy(time=t+100,kg=72.1)).size)
    }

    @Test fun invalidAndFutureRowsAreSkipped() {
        assertTrue(merge(original.copy(time=0),original.copy(time=t+86400001),
            original.copy(kg=Double.NaN),original.copy(kg=Double.POSITIVE_INFINITY),
            original.copy(kg=0.0)).isEmpty())
    }

    @Test fun externalPointsRespectLocalHoursAndWeeklyMeans() {
        val localRows = listOf(local)
        val extra = merge(original.copy(time=t+86400000,kg=71.95),
            original.copy(time=t+36000000,kg=78.0),ours=localRows)
        val points = daily(localRows+extra,Measure.WEIGHT,null,Schedule(),day.plusDays(1),0,ZoneOffset.UTC)
        assertEquals(listOf(Week(day,2,72.0)),weekly(points))
        assertEquals(1,storedRows(localRows.associate { it.time.toString() to it.stored() }).size)
        assertEquals(1,planChanges(localRows,Export.WEIGHT,0,null,emptyMap<String,String>()).write.size)
    }
}
