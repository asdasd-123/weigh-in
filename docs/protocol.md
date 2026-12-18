# Receiving C20 measurements

The T9130 advertises as `eufy T9130`. Windows may report its name in a separate scan response. Match the name, then use the sender address for the session. The manufacturer ID changed during a test weigh-in, so the decoders avoid filtering on a fixed company ID.

## Payload

Offsets start at zero **after** the two-byte manufacturer identifier. Observed lengths were 18 and 24 bytes. Multibyte values are unsigned little-endian.

| Offset | Meaning |
|---|---|
| 6–9 | Device clock. It can freeze on a repeated final frame. |
| 10 | Flags. Weight present `0x01`, weight stable `0x04`, testing impedance `0x10`, completed impedance `0x20`, testing pulse `0x40`, pulse field `0x80`. |
| 11 | Bit `0x80` marks the final result. |
| 12–13 | Weight in hundredths of a kilogram. Zero indicates idle. |
| 15 | Pulse in beats per minute when present. Skip zero and 255. |
| 17–18 | Impedance in tenths of an ohm when available. Ignore a failed contact signal, including `0x35`. |

## Synthetic example

| Flags | Value | Action |
|---|---|---|
| `0x01` | 71.80 kg | Wait |
| `0x05` | 72.00 kg | Save one weight |
| `0x15` | Measuring | Preserve weight |
| `0x25` | 510 Ω | Add impedance to the same entry |
| `0xA5` | 68 bpm | Add pulse once |
| Repeated final | Unchanged | Ignore |

Windows and Android normally require a live phase before a lock. Android background scans can miss it. Two matching non-final stable frames from the same address, at least 70 ms apart within six seconds, can also confirm a reading. A recent duplicate guard protects against replayed results. A very fast re-weigh can therefore be missed.

The [openScale C20 protocol notes](https://github.com/oliexdev/openScale/blob/master/android_app/app/src/main/java/com/health/openscale/core/bluetooth/scales/EufyC20Handler.kt) informed the field map. Compare the [Kotlin decoder](../android/app/src/main/kotlin/app/weighin/c20/C20.kt) and [Windows parser](../windows/Measurement.cs).
