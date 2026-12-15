package org.freeperiod.engine

import kotlin.math.abs
import kotlinx.datetime.LocalDate
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** ISO text shared by the backup and CSV formats. */
internal fun LocalDate.isoDate(): String = buildString {
    if (year < 0) append('-') else if (year > 9999) append('+')
    append(abs(year).toString().padStart(4, '0'))
    append('-')
    append(monthNumber.toString().padStart(2, '0'))
    append('-')
    append(dayOfMonth.toString().padStart(2, '0'))
}

/** Serializes calendar dates as ISO-8601 strings without a time zone. */
object LocalDateSerializer : KSerializer<LocalDate> {
    /** Describes the ISO date string representation. */
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("LocalDate", PrimitiveKind.STRING)

    /** Writes a date as an ISO string. */
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.isoDate())

    /** Reads an ISO date string. */
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}
