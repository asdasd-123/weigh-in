package app.weighin.c20

import java.time.*
import org.junit.Assert.*
import org.junit.Test

class TestTrends {
    private val monday = LocalDate.of(2026, 6, 1)
    private val zone = ZoneId.of("Europe/London")
    private val profile = Profile(180, monday.minusYears(30), true, false)
    private fun reading(day: Long, time: String, kg: Int = 7200) = Reading(
        monday.plusDays(day).atTime(LocalTime.parse(time)).atZone(zone).toInstant().toEpochMilli(), kg
    )

    private fun points(rows: List<Reading>, metric: Measure = Measure.WEIGHT, window: Schedule = Schedule()) =
        daily(rows, metric, profile, window, monday.plusDays(6), 7, zone)

    @Test fun localHoursAndDateLimits() {
        val rows = listOf(reading(-1,"06:00"), reading(0,"04:59"), reading(0,"05:00",7100),
            reading(6,"07:59"), reading(6,"08:00",7400), reading(7,"06:00"))
        assertEquals(listOf(Point(monday,71.0), Point(monday.plusDays(6),72.0)), points(rows.reversed()))
        assertEquals(listOf(71.5,73.0), points(rows, window=Schedule(Mode.ALWAYS)).map { it.value })
        assertEquals(3, daily(rows,Measure.WEIGHT,null,Schedule(),monday.plusDays(6),0,zone).size)
    }

    @Test fun firstToLastCountsCalendarDaysAcrossGapsAndLeapYears() {
        val first = Point(LocalDate.of(2024,2,28),70.0)
        val last = Point(LocalDate.of(2025,3,1),69.0)
        assertEquals(367L,listOf(first,last).elapsedDays())
        assertEquals(367L,listOf(first,first.copy(day=first.day.plusDays(5)),last).elapsedDays())
        assertEquals(1L,listOf(first,first.copy(day=first.day.plusDays(1))).elapsedDays())
        assertEquals(0L,listOf(first).elapsedDays())
    }

    @Test fun savedRangeWinsOverTheHealthConnectDefault() {
        for (days in listOf(0,7,30,90)) {
            assertEquals(days,trendPeriod(days,true))
            assertEquals(days,trendPeriod(days,false))
        }
        assertEquals(0,trendPeriod(-1,true))
        assertEquals(30,trendPeriod(-1,false))
        assertEquals(30,trendPeriod(21,false))
    }

    @Test fun pulseIsVisibleEvenWhenThereIsNoMatchingHealthConnectSource() {
        val rows = listOf(reading(5,"06:15").copy(bpm=70),reading(6,"06:15").copy(bpm=71))
        val local = points(rows,Measure.HEART)
        assertEquals(2,local.size)
        assertEquals(local,chartSeries(local,null,true,true))
        assertEquals(local,chartSeries(local,emptyList(),true,true))
        val other = listOf(Point(monday,74.0),Point(monday.plusDays(5),90.0))
        assertEquals(listOf(other.first())+local,chartSeries(local,other,true,true))
        assertEquals(other,chartSeries(local,other,true,false))
        assertEquals(local,chartSeries(local,other,false,false))
    }

    @Test fun weeklyAveragesGiveEachDayOneVote() {
        val rows = listOf(reading(0,"05:00",7000), reading(0,"06:00"), reading(6,"06:00",7500))
        assertEquals(listOf(Week(monday,2,73.0)), weekly(points(rows)))
        assertEquals(listOf(Week(monday,2,73.5)), weekly(points(rows.withoutEntry(rows.first().time))))
        assertEquals(2, weekly(points(rows) + Point(monday.plusDays(7),74.0)).size)
    }

    @Test fun onlySelectedRecordIsRemovedEvenWhenWeightsMatch() {
        val first = reading(0,"06:00").copy(ohm10=5000,bpm=78)
        val second = reading(0,"06:01")
        val rows = listOf(first,second).withoutEntry(first.time)
        assertEquals(listOf(second),rows)
        assertEquals(72.0,points(rows).single().value,0.001)
        for (metric in Measure.entries - Measure.WEIGHT) assertTrue(points(rows,metric).isEmpty())
        assertTrue(weekly(points(rows.withoutEntry(second.time))).isEmpty())
    }

    @Test fun deletedLockRejectsLatePacketsThenAllowsAnotherWeighIn() {
        val session = Session()
        val stable = Frame(7200,true,false,null,null,false)
        fun input(ms: Long, f: Frame) = session.accept("scale",f,ms,ms,true)
        input(100,stable.copy(stable=false))
        val saved = input(500,stable)!!
        session.discard(200)
        assertEquals(saved,session.reading)
        session.discard(saved.time)
        assertNull(input(7000,stable.copy(ohm10=5000)))
        assertNull(input(12000,stable.copy(bpm=70,final=true)))
        assertNull(input(27000,stable))
        assertNull(input(28000,stable))
        assertNull(session.reading)
        input(29000,stable.copy(stable=false))
        assertEquals(Reading(30000,7200),input(30000,stable))
    }

    @Test fun bodyEstimatesMatchWindowsExamples() {
        val r = reading(0,"06:00").copy(ohm10=5000)
        val result = profile.estimate(r,monday)!!
        assertEquals(20.39,result.fat!!,0.01)
        assertEquals(18.3,result.comparison,0.001)
        assertEquals(56.0,result.muscle,0.001)
        val athlete = Profile(165,monday.minusYears(55),false,true)
        val other = athlete.estimate(r.copy(rawKg=6200,ohm10=6000),monday)!!
        assertEquals(41.77,other.fat!!,0.01)
        assertEquals(29.6,other.comparison,0.001)
        assertEquals(41.1,other.muscle,0.001)
        assertEquals(56.0,points(listOf(r,reading(0,"06:01")),Measure.MUSCLE).single().value,0.001)
        assertNull(Measure.MUSCLE.value(r,monday,null))
        assertNull(profile.estimate(r.copy(ohm10=100),monday))
    }

    @Test fun ageIsCalculatedOnMeasurementDay() {
        assertEquals(29, profile.ageAt(monday.minusDays(1)))
        assertEquals(30, profile.ageAt(monday))
        val leap = profile.copy(birth=LocalDate.of(2000,2,29))
        assertEquals(25, leap.ageAt(LocalDate.of(2025,2,28)))
        val r = reading(0,"06:00").copy(ohm10=5000)
        assertNull(profile.estimate(r,monday.minusYears(13)))
        assertNull(profile.estimate(r,monday.plusYears(46))!!.fat)
    }
}
