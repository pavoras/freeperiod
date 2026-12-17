package org.freeperiod.app.data.db

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.execSQL

/**
 * The app opens its database through Android's framework SQLite (no driver set), where Room hands migrations a
 * SupportSQLiteDatabase; with a driver it hands them a connection. Both run the same statements.
 */
internal actual fun sqlMigration(from: Int, to: Int, vararg statements: String): Migration = object : Migration(from, to) {
    override fun migrate(db: SupportSQLiteDatabase) = statements.forEach(db::execSQL)
    override fun migrate(connection: SQLiteConnection) = statements.forEach(connection::execSQL)
}
