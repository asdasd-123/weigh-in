package app.weighin.c20

import org.junit.Test
import org.junit.Assert.*

class C20Test {
    private fun frame(flags:Int, weight:Int, pulse:Int=0, z:Int=0, final:Boolean=false): Frame {
        val b=ByteArray(if(z==0)18 else 24)
        b[10]=flags.toByte()
        if(final) b[11]=128.toByte()
        b[12]=weight.toByte()
        b[13]=(weight shr 8).toByte()
        b[15]=pulse.toByte()
        if(z!=0) { b[17]=z.toByte(); b[18]=(z shr 8).toByte() }
        return Frame.decode(b)!!
    }
    @Test fun session() {
        val session=Session()
        fun give(ms: Long, f:Frame) = session.accept("test",f,ms,ms)
        assertNull(give(0,frame(1,7180)))
        assertNull(give(500,frame(1,7200)))
        assertEquals(Reading(1850,7200),give(1850,frame(5,7200)))
        assertNull(give(2500,frame(5,7200)))
        assertEquals(Reading(1850,7200,5012),give(5000,frame(37,7200,z=5012)))
        assertNull(give(8000,frame(101,7200,z=5012)))
        val last=frame(165,7200,72,5012,true)
        assertEquals(Reading(1850,7200,5012,72),give(13000,last))
        assertNull(give(14000,last))
        assertNull(give(15000,frame(13,0)))
        assertNull(give(16000,last))
    }
    @Test fun missedLivePhase() {
        val s = Session()
        fun send(t:Long, f:Frame) = s.accept("scale",f,t,t,true)
        assertNull(send(1000,frame(165,7300,75,5020,true)))
        assertNull(send(1100,frame(165,7300,75,5020,true)))
        assertNull(send(1200,frame(5,7300)))
        assertNull(send(1210,frame(5,7300)))
        assertEquals(Reading(1450,7300),send(1450,frame(5,7300)))
        assertEquals(Reading(1450,7300,5020,75),send(18000,frame(165,7300,75,5020,true)))
        assertNull(send(20000,frame(165,7300,75,5020,true)))
    }
    @Test fun missingContact() {
        assertNull(frame(53,7500,z=9999).ohm10)
        assertNull(frame(165,7500).bpm)
        assertNull(Frame.decode(ByteArray(8)))
        assertNull(Session().accept("test",frame(5,7500),1000,1000))
    }
    @Test fun onePingPerNewField() {
        val w = Reading(10,6700)
        val z = w.copy(ohm10=5120)
        val all = z.copy(bpm=70)
        assertEquals(listOf(Ping.WEIGHT),w.newPings(null))
        assertEquals(listOf(Ping.IMPEDANCE),z.newPings(w))
        assertEquals(listOf(Ping.PULSE),all.newPings(z))
        assertTrue(all.newPings(all).isEmpty())
        assertTrue(all.copy(bpm=72,ohm10=5190).newPings(all).isEmpty())
        assertEquals(Ping.entries.toList(),all.newPings(null))
        assertEquals(listOf(Ping.IMPEDANCE),all.newPings(all.copy(ohm10=null)))
        assertEquals(listOf(Ping.WEIGHT),w.copy(time=20).newPings(all))
    }
    @Test fun audibleDistinctNotes() {
        val notes = Ping.entries.toList()
        val pcm = bell(notes)
        val quiet = bell(notes,false)
        val ratio = pcm.sumOf { it.toDouble()*it } / quiet.sumOf { it.toDouble()*it }
        println("Level change in dB = " + 10*kotlin.math.log10(ratio))
        assertTrue(ratio>6)
        assertTrue(pcm.all { it.toInt() in -32100..32100 })
        assertEquals(NOTE_SAMPLES*3,pcm.size)
        notes.forEachIndexed { i,p ->
            val start=i*NOTE_SAMPLES
            val crossings=(start+1 until start+RATE/4).count { pcm[it-1]<=0 && pcm[it]>0 }
            assertEquals(p.hz,4.0*crossings,5.0)
            assertEquals(0,pcm[start+NOTE_SAMPLES-1].toInt())
        }
    }
    @Test fun modes() {
        val p=Schedule()
        fun at(t:String)=java.time.LocalTime.parse(t)
        assertFalse(p.active(at("04:59")))
        assertTrue(p.active(at("05:00")))
        assertTrue(p.active(at("07:59")))
        assertFalse(p.active(at("08:00")))
        assertTrue(p.copy(mode=Mode.ALWAYS).active(at("12:00")))
        assertFalse(p.copy(mode=Mode.MANUAL).active(at("06:00")))
        assertEquals(ScanMode.VISIBLE_ONLY,p.copy(mode=Mode.MANUAL).scanAt(at("12:00"),true))
        val night=p.copy(start=at("22:00"),end=at("01:30"))
        assertTrue(night.active(at("23:55")))
        assertTrue(night.active(at("00:25")))
        assertFalse(night.active(at("01:30")))
        assertTrue(runCatching { p.copy(start=p.end) }.isFailure)
    }
    @Test fun openingAfterHoursDoesNotChangeTheScheduleOrTrendWindow() {
        val p = Schedule()
        val now = java.time.ZonedDateTime.parse("2026-12-16T19:00:00Z")
        val next = p.next(now)
        val time = now.toLocalTime()
        assertEquals(ScanMode.OFF,p.scanAt(time,false))
        assertEquals(ScanMode.VISIBLE_ONLY,p.scanAt(time,true))
        assertEquals(ScanMode.OFF,p.scanAt(time,false))
        assertEquals(Mode.SCHEDULED,p.mode)
        assertEquals(next,p.next(now))
        assertFalse(p.active(time))
    }

    @Test fun scheduledBoundariesAndVisibility() {
        for (p in listOf(Schedule(),Schedule(start=java.time.LocalTime.of(22,0),end=java.time.LocalTime.of(2,0)))) {
            for (visible in listOf(false,true)) {
                val outside = if (visible) ScanMode.VISIBLE_ONLY else ScanMode.OFF
                assertEquals(outside,p.scanAt(p.start.minusNanos(1),visible))
                assertEquals(ScanMode.BACKGROUND,p.scanAt(p.start,visible))
                assertEquals(ScanMode.BACKGROUND,p.scanAt(p.end.minusNanos(1),visible))
                assertEquals(outside,p.scanAt(p.end,visible))
            }
        }
    }

    @Test fun manualAndAlwaysIgnoreWindow() {
        for (hour in 0..23) {
            val t=java.time.LocalTime.of(hour,0)
            val manual=Schedule(Mode.MANUAL)
            val always=Schedule(Mode.ALWAYS)
            assertEquals(ScanMode.OFF,manual.scanAt(t,false))
            assertEquals(ScanMode.VISIBLE_ONLY,manual.scanAt(t,true))
            assertEquals(ScanMode.BACKGROUND,always.scanAt(t,true))
            assertEquals(ScanMode.BACKGROUND,always.scanAt(t,false))
        }
    }

    @Test fun edges() {
        val london=java.time.ZoneId.of("Europe/London")
        val p=Schedule()
        fun edge(time:String,s:Schedule=p)=s.next(java.time.Instant.parse(time).atZone(london)).toString()
        assertEquals("2026-12-17T05:00:00Z",edge("2026-12-16T08:00:00Z"))
        assertEquals("2026-06-01T07:00:00Z",edge("2026-06-01T04:00:00Z"))
        assertEquals("2026-03-29T04:00:00Z",edge("2026-03-28T23:00:00Z"))
        val early=p.copy(start=java.time.LocalTime.of(1,30))
        assertEquals("2026-03-29T01:00:00Z",edge("2026-03-29T00:00:00Z",early))
        assertEquals("2026-10-25T01:00:00Z",edge("2026-10-25T00:40:00Z",early))
        assertEquals("2026-10-25T01:30:00Z",edge("2026-10-25T01:05:00Z",early))
        assertNull(p.copy(mode=Mode.ALWAYS).next(java.time.ZonedDateTime.now()))
    }
}
