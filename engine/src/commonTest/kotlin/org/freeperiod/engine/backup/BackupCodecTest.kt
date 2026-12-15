package org.freeperiod.engine.backup

import kotlinx.datetime.DateTimeUnit.Companion.DAY
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.freeperiod.engine.*
import kotlin.test.*

class BackupCodecTest {
    private val password = "test password".toCharArray()
    private val today = LocalDate(2026, 3, 11)
    private val data = BackupData(
        periods = listOf(
            Period(1, LocalDate(2026, 2, 1), LocalDate(2026, 2, 5), CycleUse.EXCLUDE),
            Period(2, LocalDate(2026, 3, 1), null, CycleUse.INCLUDE),
        ),
        dayLogs = listOf(DayLog(
            LocalDate(2026, 3, 1), FlowLevel.HEAVY, Mood.LOW,
            setOf(Symptom.CRAMPS, Symptom.FATIGUE), Pain.MODERATE, setOf(Sex.PROTECTED),
            setOf(Discharge.CREAMY), "A note: Ã¤, æ°´", setOf(1, 2),
        )),
        tags = listOf(Tag(1, "Work"), Tag(2, "Hike", archived = true)),
        settings = BackupSettings(30, false),
    )

    private fun encode(input: BackupData = data) = BackupCodec.encode(input, password, iterations = 100_000)
    private fun decode(bytes: ByteArray) = BackupCodec.decode(bytes, password, today)
    private fun assertInvalid(input: BackupData) = assertEquals(DecodeResult.InvalidContent, decode(encode(input)))

    @Test fun multipleBuiltInsAndOwnItemsRoundTripEvenAfterSwitchingToOne() {
        val input = data.copy(dayLogs = listOf(DayLog(today, sex = setOf(Sex.PROTECTED, Sex.UNPROTECTED),
            discharge = setOf(Discharge.CREAMY, Discharge.UNUSUAL), tagIds = setOf(1, 2))),
            customCategories = listOf(CustomCategory(1, "Sex", "builtin:sex", 0, false, singleChoice = true),
                CustomCategory(2, "Discharge", "builtin:discharge", 0, false, singleChoice = true)),
            tags = listOf(Tag(1, "Own sex", categoryId = 1), Tag(2, "Own discharge", categoryId = 2)))
        assertEquals(DecodeResult.Ok(input), decode(encode(input)))
        val several = input.copy(customCategories = input.customCategories.map { it.copy(singleChoice = false) })
        assertEquals(DecodeResult.Ok(several), decode(encode(several)))
        val json = Json.encodeToString(input)
        assertTrue(json.contains("\"sexValues\":[\"PROTECTED\",\"UNPROTECTED\"]"), json)
        assertTrue(json.contains("\"sex\":\"PROTECTED\""), json)
    }

    @Test fun allOlderSchemasReadScalarSelectionsAndKeepSexPickOne() {
        for (version in 1..3) {
            val extras = if (version == 1) "" else """, "customCategories":[{"id":1,"name":"Sex","iconKey":"builtin:sex","sortOrder":0,"archived":false,"singleChoice":false}]"""
            val legacy = """{"schemaVersion":$version,"periods":[],"dayLogs":[{"date":"2026-03-01","sex":"NONE","discharge":"CREAMY"},{"date":"2026-03-02","sex":null,"discharge":null}],"tags":[],"settings":{"typicalCycleLength":null,"predictionsPaused":false}$extras}"""
            val restored = (decode(rawBackup(legacy)) as DecodeResult.Ok).data
            assertEquals(4, restored.schemaVersion)
            assertEquals(setOf(Sex.NONE), restored.dayLogs[0].sex)
            assertEquals(setOf(Discharge.CREAMY), restored.dayLogs[0].discharge)
            assertTrue(restored.dayLogs[1].sex.isEmpty())
            assertTrue(restored.dayLogs[1].discharge.isEmpty())
            assertTrue(restored.customCategories.isSingleChoice("sex"))
        }
    }

    @Test fun noneWithAnotherSelectionIsRejected() {
        assertInvalid(data.copy(dayLogs = listOf(DayLog(today, sex = setOf(Sex.NONE, Sex.PROTECTED)))))
        assertInvalid(data.copy(dayLogs = listOf(DayLog(today, discharge = setOf(Discharge.NONE, Discharge.CREAMY)))))
    }

    @Test fun roundTripEqualsInput() {
        val bytes = BackupCodec.encode(data, password)
        assertEquals(600_000, BackupCodec.ITERATIONS)
        assertEquals(600_000, bytes.readIntBigEndian(5))
        assertEquals(DecodeResult.Ok(data), decode(bytes))
        assertEquals(DecodeResult.Ok(data), BackupCodec.decode(bytes, password) { today })
    }

    @Test fun schemaThreeCustomizationRoundTrip() {
        val customized = data.copy(customCategories = listOf(CustomCategory(1, "Activities", "leaf", 10, false, true)),
            overrides = listOf(UiOverride("item:mood:GOOD", false, 2, "Content", "calm")))
        assertEquals(DecodeResult.Ok(customized), decode(encode(customized)))
    }

    @Test fun encodingLegacyDataKeepsTheMigratedSexCategorySingleChoice() {
        val marker = CustomCategory(1, "Sex", "builtin:sex", 0, false, singleChoice = false)
        val legacy = data.copy(schemaVersion = 3, customCategories = listOf(marker))
        val expected = legacy.copy(schemaVersion = 4, customCategories = listOf(marker.copy(singleChoice = true)))
        assertEquals(DecodeResult.Ok(expected), decode(encode(legacy)))
    }

    @Test fun schemaTwoWithoutNewFieldsRestoresAsFour() {
        val legacy = """{"schemaVersion":2,"periods":[],"dayLogs":[],"tags":[{"id":1,"name":"Walk","categoryId":1,"iconKey":"tag"}],"settings":{"typicalCycleLength":null,"predictionsPaused":false},"customCategories":[{"id":1,"name":"Activities","iconKey":"leaf","sortOrder":10,"archived":false}],"overrides":[{"key":"category:mood","hidden":true,"sortOrder":3}]}"""
        val restored = (decode(rawBackup(legacy)) as DecodeResult.Ok).data
        assertEquals(4, restored.schemaVersion)
        assertFalse(restored.customCategories.single().singleChoice)
        assertNull(restored.overrides.single().label)
        assertNull(restored.overrides.single().iconKey)
        assertEquals(1L, restored.tags.single().categoryId)
    }

    @Test fun wrongPasswordFailsWithoutData() {
        val result = BackupCodec.decode(encode(), "wrong password".toCharArray(), today)
        assertEquals(DecodeResult.WrongPasswordOrCorrupt, result)
        assertFalse(result is DecodeResult.Ok)
    }

    @Test fun flippedByteFails() {
        val bytes = encode()
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        assertEquals(DecodeResult.WrongPasswordOrCorrupt, decode(bytes))
    }

    @Test fun randomBytesAreNotABackup() {
        assertEquals(DecodeResult.NotABackup, decode(ByteArray(60) { it.toByte() }))
        assertEquals(DecodeResult.NotABackup, decode(byteArrayOf()))
        assertEquals(DecodeResult.NotABackup, decode("FPBK".encodeToByteArray()))
    }

    @Test fun futureVersionUnsupported() {
        val bytes = encode()
        bytes[4] = 2
        assertEquals(DecodeResult.UnsupportedVersion, decode(bytes))
    }

    @Test fun lowIterationsRejected() {
        val bytes = encode()
        bytes.writeIntBigEndian(5, 99_999)
        assertEquals(DecodeResult.InvalidContent, decode(bytes))
    }

    @Test fun iterationsAboveMaxRejected() {
        val bytes = encode()
        bytes.writeIntBigEndian(5, 10_000_001)
        assertEquals(DecodeResult.InvalidContent, decode(bytes))
    }

    @Test fun oversizedFileRejected() {
        assertEquals(DecodeResult.InvalidContent, BackupCodec.decode(ByteArray(65), password, today, maxFileBytes = 64))
    }

    @Test fun overlappingPeriodsRejected() {
        assertInvalid(data.copy(periods = listOf(data.periods[0], data.periods[1].copy(start = LocalDate(2026, 2, 5)))))
    }

    @Test fun duplicateDayDatesRejected() {
        assertInvalid(data.copy(dayLogs = data.dayLogs + data.dayLogs.single()))
    }

    @Test fun unknownTagReferenceRejected() {
        assertInvalid(data.copy(dayLogs = listOf(data.dayLogs.single().copy(tagIds = setOf(99)))))
    }

    @Test fun typicalLengthOutOfRangeRejected() {
        listOf(14, 91).forEach { assertInvalid(data.copy(settings = BackupSettings(it, false))) }
        listOf(null, 15, 90).forEach {
            val input = data.copy(settings = BackupSettings(it, true))
            assertEquals(DecodeResult.Ok(input), decode(encode(input)))
        }
    }

    @Test fun duplicatePeriodIdsRejected() {
        assertInvalid(data.copy(periods = data.periods.map { it.copy(id = 1) }))
    }

    @Test fun duplicateTagIdsAndNamesRejected() {
        assertInvalid(data.copy(tags = listOf(Tag(1, "Work"), Tag(1, "Hike"))))
        assertInvalid(data.copy(tags = listOf(Tag(1, "Work"), Tag(2, "work"))))
    }

    @Test fun futureAndReversedPeriodDatesRejected() {
        assertInvalid(data.copy(periods = listOf(data.periods[1].copy(start = today.plus(1, DAY)))))
        assertInvalid(data.copy(periods = listOf(data.periods[1].copy(end = today.plus(1, DAY)))))
        assertInvalid(data.copy(periods = listOf(data.periods[1].copy(end = data.periods[1].start.minus(1, DAY)))))
    }

    @Test fun multipleOngoingPeriodsRejected() {
        assertInvalid(data.copy(periods = data.periods.map { it.copy(end = null) }))
    }

    @Test fun schemaVersionUnsupported() {
        assertEquals(DecodeResult.UnsupportedVersion, decode(rawBackup("""{"schemaVersion":5,"unknownFutureField":true}""")))
    }

    @Test fun decodesSchema1() {
        val legacy = """{"schemaVersion":1,"periods":[{"id":1,"start":"2026-02-01","end":"2026-02-05","cycleUse":"EXCLUDE"}],"dayLogs":[{"date":"2026-02-01","flow":"LIGHT","tagIds":[7],"note":"${"x".repeat(2001)}"}],"tags":[{"id":7,"name":"Walk","archived":true}],"settings":{"typicalCycleLength":28,"predictionsPaused":false}}"""
        val result = decode(rawBackup(legacy)) as DecodeResult.Ok
        assertEquals(4, result.data.schemaVersion)
        assertEquals(listOf(Tag(7, "Walk", true)), result.data.tags)
        assertEquals(Situation(), result.data.situation)
        assertTrue(result.data.situation.fertileWindowEnabled)
        assertTrue(result.data.customCategories.isEmpty())
        assertEquals(2001, result.data.dayLogs.single().note!!.length)
        assertNull(result.data.dayLogs.single().ovulationTest)
    }

    @Test fun missingV2PreferenceDefaultsOnAndExplicitFalseSurvivesRestore() {
        val json = Json { encodeDefaults = true }.encodeToString(data)
        val withoutPreference = json.replace(Regex(",?\"fertileWindowEnabled\":(?:true|false)"), "")
        val restored = decode(rawBackup(withoutPreference)) as DecodeResult.Ok
        assertTrue(restored.data.situation.fertileWindowEnabled)
        val disabled = data.copy(situation = Situation(fertileWindowEnabled = false))
        assertEquals(DecodeResult.Ok(disabled), decode(encode(disabled)))
    }

    @Test fun roundTripV2() {
        val recurrences = listOf(Recurrence.Daily, Recurrence.EveryNDays(3, today),
            Recurrence.Weekly(kotlinx.datetime.DayOfWeek.MONDAY), Recurrence.MonthlyOnDay(31),
            Recurrence.EveryNMonths(3, LocalDate(2026, 1, 31)), Recurrence.Once(today.plus(90, DAY)))
        val input = data.copy(
            situation = Situation(LifePhase.PERIMENOPAUSE, Method.PILL_COMBINED, PillSchedule(today, 24, 4), true),
            customCategories = listOf(CustomCategory(9, "Activities", "leaf", 3, true)),
            tags = listOf(Tag(1, "Work", categoryId = 9, iconKey = "leaf"), Tag(2, "Hike", true)),
            overrides = listOf(UiOverride("category:flow", true, 2), UiOverride("item:symptoms:HOT_FLUSHES", false, 1),
                UiOverride("customCategory:9", false, 4), UiOverride("tag:1", true, 5)),
            reminders = recurrences.mapIndexed { index, recurrence ->
                Reminder(index + 1L, ReminderKind.CUSTOM, "My reminder", recurrence, LocalTime(9, 30), index % 2 == 0)
            } + Reminder(7, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(8, 0), true, 2),
            hintDismissals = setOf(1),
            dayLogs = listOf(data.dayLogs.single().copy(ovulationTest = OvulationTest.POSITIVE,
                symptoms = setOf(Symptom.HOT_FLUSHES, Symptom.NIGHT_SWEATS, Symptom.BRAIN_FOG, Symptom.JOINT_PAIN))),
        )
        assertEquals(DecodeResult.Ok(input), decode(encode(input)))
    }

    @Test fun invalidRecurrenceAndPillConfigRejected() {
        val input = data.copy(situation = Situation(method = Method.PILL_COMBINED, pill = PillSchedule(today, 21, 7)),
            reminders = listOf(Reminder(1, ReminderKind.CUSTOM, null, Recurrence.EveryNDays(3, today), LocalTime(12, 0), true)))
        val text = Json { encodeDefaults = true }.encodeToString(input)
        listOf(text.replace("\"n\":3", "\"n\":0"), text.replace("\"n\":3", "\"n\":1000"),
            text.replace("\"activeDays\":21", "\"activeDays\":0"), text.replace("\"breakDays\":7", "\"breakDays\":31"),
            text.replace(",\"breakDays\":7", ""), text.replace("\"activeDays\":21,", "")).forEach {
            assertEquals(DecodeResult.InvalidContent, decode(rawBackup(it)))
        }
    }

    @Test fun validatesV2IdsReferencesAndKeys() {
        assertInvalid(data.copy(customCategories = listOf(CustomCategory(1, "A", "tag", 0, false), CustomCategory(1, "B", "tag", 1, false))))
        assertInvalid(data.copy(tags = data.tags.map { it.copy(categoryId = 99) }))
        assertInvalid(data.copy(tags = data.tags.map { it.copy(id = -it.id) }))
        assertInvalid(data.copy(hintDismissals = setOf(99)))
        assertInvalid(data.copy(overrides = listOf(UiOverride("category:unknown", false, 0))))
        assertInvalid(data.copy(overrides = listOf(UiOverride("customCategory:99", false, 0))))
        assertInvalid(data.copy(overrides = listOf(UiOverride("tag:99", false, 0))))
        assertInvalid(data.copy(overrides = List(2) { UiOverride("category:flow", false, it) }))
        val reminder = Reminder(1, ReminderKind.PERIOD_DUE, null, Recurrence.Daily, LocalTime(12, 0), true, 2)
        assertInvalid(data.copy(reminders = listOf(reminder, reminder)))
        assertInvalid(data.copy(reminders = listOf(reminder.copy(daysBefore = null))))
        assertInvalid(data.copy(reminders = listOf(reminder.copy(daysBefore = -1))))
        assertInvalid(data.copy(reminders = listOf(reminder.copy(kind = ReminderKind.CUSTOM))))
        assertEquals(DecodeResult.Ok(data.copy(tags = listOf(Tag(1, "Walk"), Tag(2, "Walk", categoryId = 9)),
            customCategories = listOf(CustomCategory(9, "Activities", "tag", 0, false)))),
            decode(encode(data.copy(tags = listOf(Tag(1, "Walk"), Tag(2, "Walk", categoryId = 9)),
                customCategories = listOf(CustomCategory(9, "Activities", "tag", 0, false))))))
    }

    @Test fun headerIsAuthenticated() {
        listOf(9, 25).forEach { index ->
            val bytes = encode()
            bytes[index] = (bytes[index].toInt() xor 1).toByte()
            assertEquals(DecodeResult.WrongPasswordOrCorrupt, decode(bytes))
        }
        val bytes = encode()
        bytes.writeIntBigEndian(5, 100_001)
        assertEquals(DecodeResult.WrongPasswordOrCorrupt, decode(bytes))
    }

    @Test fun eachExportHasFreshSaltAndNonce() {
        val first = encode()
        val second = encode()
        assertEquals("FPBK", first.decodeToString(0, 4))
        assertEquals(1, first[4].toInt())
        assertFalse(first.copyOfRange(9, 25).contentEquals(second.copyOfRange(9, 25)))
        assertFalse(first.copyOfRange(25, 37).contentEquals(second.copyOfRange(25, 37)))
        assertEquals(DecodeResult.Ok(data), decode(second))
    }

    @Test fun authenticatedInvalidJsonRejected() {
        assertEquals(DecodeResult.InvalidContent, decode(rawBackup("{")))
        val json = Json.encodeToString(data)
        assertEquals(DecodeResult.InvalidContent, decode(rawBackup(json.replace("2026-03-01", "2026-02-30"))))
        assertEquals(DecodeResult.InvalidContent, decode(rawBackup(json.replace("HEAVY", "UNKNOWN"))))
    }

    @Test fun authenticatedMalformedUtf8IsRejected() {
        val json = Json.encodeToString(data.copy(dayLogs = listOf(DayLog(today, note = "~"))))
        val malformed = json.encodeToByteArray()
        malformed[malformed.indexOf('~'.code.toByte())] = 0xff.toByte()
        assertEquals(DecodeResult.InvalidContent, decode(rawBackup(malformed)))
    }

    @Test fun oversizedJsonRejectedAfterAuthentication() {
        val bytes = encode()
        assertEquals(DecodeResult.InvalidContent, BackupCodec.decode(bytes, password, today, maxJsonBytes = 8))
    }

    @Test fun modelSerializesIsoDatesAndStableEnumNames() {
        val json = Json.encodeToString(data)
        assertTrue(json.contains("\"start\":\"2026-02-01\""))
        assertTrue(json.contains("\"cycleUse\":\"EXCLUDE\""))
        assertTrue(json.contains("\"flow\":\"HEAVY\""))
        assertEquals(data, Json.decodeFromString<BackupData>(json))
    }

    @Test fun encodeRejectsInvalidIterationBoundsAndPreservesPassword() {
        val copy = password.copyOf()
        listOf(99_999, 10_000_001).forEach { iterations ->
            assertFailsWith<IllegalArgumentException> { BackupCodec.encode(data, password, iterations = iterations) }
        }
        decode(encode())
        assertContentEquals(copy, password)
    }

    @Test fun truncatedCiphertextFailsWithoutData() {
        val bytes = encode()
        assertEquals(DecodeResult.WrongPasswordOrCorrupt, decode(bytes.copyOf(bytes.size - 1)))
        assertEquals(DecodeResult.InvalidContent, decode(bytes.copyOf(37)))
    }

    // Build independently encrypted payloads so JSON validation is tested after valid GCM authentication.
    private fun rawBackup(json: String): ByteArray = rawBackup(json.encodeToByteArray())

    private fun rawBackup(plaintext: ByteArray): ByteArray {
        val salt = ByteArray(16) { it.toByte() }
        val nonce = ByteArray(12) { (it + 16).toByte() }
        val header = "FPBK".encodeToByteArray() + byteArrayOf(1, 0, 1, 0x86.toByte(), 0xa0.toByte()) + salt + nonce
        val key = backupCrypto.deriveKey(password, salt, 100_000)
        try {
            return header + backupCrypto.seal(key, nonce, header, plaintext)
        } finally {
            key.fill(0)
        }
    }
}
