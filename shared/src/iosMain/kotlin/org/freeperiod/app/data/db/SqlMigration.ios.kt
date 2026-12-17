package org.freeperiod.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

internal actual fun sqlMigration(from: Int, to: Int, vararg statements: String): Migration = object : Migration(from, to) {
    override fun migrate(connection: SQLiteConnection) = statements.forEach(connection::execSQL)
}
