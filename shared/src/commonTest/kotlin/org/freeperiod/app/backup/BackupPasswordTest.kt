package org.freeperiod.app.backup

import org.freeperiod.shared.resources.*
import kotlin.test.*
import kotlin.test.Test

class BackupPasswordTest {
    @Test fun emptyFieldsUseTheDefaultSilently() {
        assertNull(BackupPassword.problem("", ""))
        assertEquals("freeperiod", BackupPassword.effective("").concatToString())
        assertEquals("my own password", BackupPassword.effective("my own password").concatToString())
    }

    @Test fun ownPasswordsKeepTheirRules() {
        assertEquals(Res.string.backup_password_short, BackupPassword.problem("short", "short"))
        assertEquals(Res.string.backup_password_short, BackupPassword.problem("", "something"))
        assertEquals(Res.string.backup_password_mismatch, BackupPassword.problem("long enough", "different"))
        assertNull(BackupPassword.problem("long enough", "long enough"))
    }

    @Test fun restoreTriesTheDefaultFirst() {
        assertEquals(listOf("freeperiod"), BackupPassword.candidates(""))
        assertEquals(listOf("freeperiod"), BackupPassword.candidates("freeperiod"))
        assertEquals(listOf("freeperiod", "typed one"), BackupPassword.candidates("typed one"))
    }
}
