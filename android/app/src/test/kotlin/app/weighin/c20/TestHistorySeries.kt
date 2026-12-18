package app.weighin.c20

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class TestHistorySeries {
    private val zone=ZoneId.of("Europe/London")
    private val monday=LocalDate.of(2026,6,1)
    private val begin=monday.atStartOfDay(zone).toInstant()
    private val end=begin.plusSeconds(7*86400)
    private fun at(hour:Int,minute:Int=0,day:Long=0) =
        monday.plusDays(day).atTime(hour,minute).atZone(zone).toInstant()
    private fun series(m:Measure=Measure.HEART,window:Schedule=Schedule()) =
        HistorySeries(m,window,begin,end,"own",zone)

    @Test fun readTypesMatchManifest() {
        assertEquals("android.permission.health.READ_BODY_FAT",readFat)
        assertEquals("android.permission.health.READ_HEART_RATE",readHeart)
    }

    @Test fun samplesAreFilteredIndividuallyAndSourcesStaySeparate() {
        val s=series()
        s.add("watch",at(4,59),142.0)
        s.add("watch",at(5),78.0)
        s.add("watch",at(7,59),70.0)
        s.add("watch",at(8),112.0)
        s.add("other",at(6),82.0)
        s.add("own",at(6),115.0)
        val sources=s.finish().associateBy { it.source }
        assertEquals(2,sources.size)
        assertEquals(SampleDay(74.0,2),sources.getValue("watch").days[monday])
        assertEquals(SampleDay(82.0,1),sources.getValue("other").days[monday])
    }

    @Test fun largeSampleCountsDoNotGiveOneDayExtraWeight() {
        val s=series()
        val start=at(5)
        repeat(10000) { s.add("watch",start.plusSeconds(it.toLong()),65.0) }
        s.add("watch",at(6,0,1),75.0)
        val source=s.finish().single()
        assertEquals(10001L,source.total)
        assertEquals(2,source.days.size)
        assertEquals(listOf(Week(monday,2,70.0)),weekly(source.points()))
    }

    @Test fun percentagesDoNotDependOnTheLocalProfile() {
        val s=series(Measure.FAT)
        s.add("source",at(6),18.5)
        s.add("source",at(7),19.5)
        s.add("source",at(7),Double.NaN)
        s.add("source",at(7),101.0)
        assertEquals(listOf(Point(monday,19.0)),s.finish().single().points())
    }

    @Test fun dateRangeAndOvernightHours() {
        val s=series(window=Schedule(start=LocalTime.of(22,0),end=LocalTime.of(2,0)))
        s.add("watch",begin.minusSeconds(1),80.0)
        s.add("watch",begin,70.0)
        s.add("watch",at(2),74.0)
        s.add("watch",at(22),72.0)
        s.add("watch",end,94.0)
        val source=s.finish().single()
        assertEquals(3L,source.total)
        assertEquals(SampleDay(71.0,2),source.days[monday])
    }

    @Test fun gapsUseOnlyMissingDays() {
        val a=Point(monday,75.0)
        val b=Point(monday.plusDays(1),76.0)
        val c=Point(monday.plusDays(2),77.0)
        assertEquals(listOf(a,b,c),fillMissingDays(listOf(a,c),listOf(a.copy(value=115.0),b)))
        assertEquals(listOf(a),fillMissingDays(emptyList(),listOf(a)))
        assertEquals(listOf(b),fillMissingDays(listOf(b),emptyList()))
    }
}
