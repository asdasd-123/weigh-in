package app.weighin.c20

import kotlin.math.*

enum class Ping(val hz: Double) { WEIGHT(659.255), IMPEDANCE(880.0), PULSE(1318.51) }

fun Reading.newPings(previous: Reading?): List<Ping> {
    val old = previous?.takeIf { it.time == time }
    return buildList {
        if (old == null) add(Ping.WEIGHT)
        if (ohm10 != null && old?.ohm10 == null) add(Ping.IMPEDANCE)
        if (bpm != null && old?.bpm == null) add(Ping.PULSE)
    }
}

// Each distinct bell is followed by a short gap, even in a batch of BLE results.
const val RATE = 24000
const val NOTE_SAMPLES = RATE * 420 / 1000
fun bell(notes: List<Ping>, louder: Boolean = true): ShortArray = ShortArray(notes.size * NOTE_SAMPLES) { i ->
    val t = (i % NOTE_SAMPLES).toDouble() / RATE
    val a = min(1.0,t/0.008) * exp(-10*t) * ((0.36-t)/0.035).coerceIn(0.0,1.0)
    val angle = 2*PI*t*notes[i/NOTE_SAMPLES].hz
    if (louder) {
        // Gentle attack, sustained body, then a smooth decay. Soft saturation
        // keeps peaks inside PCM range while lifting the average level.
        val rise = min(t/0.009,1.0)
        val fade = ((0.375-t)/0.16).coerceIn(0.0,1.0)
        val gain = rise * fade * fade * (3-2*fade) * exp(-0.95*t)
        val wave = sin(angle) + 0.23*sin(2*angle) + 0.1*sin(3*angle)
        (32100*gain*tanh(1.85*wave)).roundToInt().toShort()
    } else (23000*a*(sin(angle)+0.19*sin(2*angle)*exp(-14*t))).roundToInt().toShort()
}
