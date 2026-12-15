package org.freeperiod.engine.importing

import kotlin.test.*

class PeriodCalendarStreamTest {
    @Test fun periodCalendarBackup() {
        // Like the app's .pc file: a Java serialization stream whose data blocks hold a ZIP with cloud.db.
        val database = "SQLite format 3\u0000 made-up".toByteArray()
        val zip = java.io.ByteArrayOutputStream().also { out ->
            java.util.zip.ZipOutputStream(out).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry("1.period")); z.write(byteArrayOf(11, 123)); z.closeEntry()
                z.putNextEntry(java.util.zip.ZipEntry("cloud.db")); z.write(database); z.closeEntry()
            }
        }.toByteArray()
        val stream = java.io.ByteArrayOutputStream().also { out ->
            java.io.ObjectOutputStream(out).use { o -> o.writeInt(-1); o.writeInt(1); o.writeInt(0); o.write(zip) }
        }.toByteArray()
        assertTrue(PeriodCalendarImport.isBackup(stream))
        assertContentEquals(database, PeriodCalendarImport.database(stream))
        assertNull(PeriodCalendarImport.database(zip))
        assertNull(PeriodCalendarImport.database("{}".toByteArray()))
    }
}
