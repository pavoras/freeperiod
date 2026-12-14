package org.freeperiod.engine

import kotlinx.datetime.LocalTime
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** Stable ISO local time without a device time zone. */
object LocalTimeSerializer : KSerializer<LocalTime> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LocalTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(buildString {
        append(value.hour.toString().padStart(2, '0'))
        append(':')
        append(value.minute.toString().padStart(2, '0'))
        val nanos = value.nanosecond
        if (value.second != 0 || nanos != 0) {
            append(':')
            append(value.second.toString().padStart(2, '0'))
        }
        if (nanos != 0) {
            val digits = when {
                nanos % 1_000_000 == 0 -> 3
                nanos % 1_000 == 0 -> 6
                else -> 9
            }
            append('.')
            append(nanos.toString().padStart(9, '0').take(digits))
        }
    })

    override fun deserialize(decoder: Decoder): LocalTime {
        val text = decoder.decodeString()
        // The previous ISO parser accepted a decimal point after seconds with no fraction.
        return LocalTime.parse(if (text.length == 9) text.removeSuffix(".") else text)
    }
}
