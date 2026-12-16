package org.freeperiod.app.data.db

import androidx.room.migration.Migration

/** A migration made only of SQL statements, run in order (platform actuals wire it to the connection Room uses). */
internal expect fun sqlMigration(from: Int, to: Int, vararg statements: String): Migration

val MIGRATION_6_7 = sqlMigration(6, 7,
    "ALTER TABLE day_logs ADD COLUMN sexValues TEXT NOT NULL DEFAULT ''",
    "ALTER TABLE day_logs ADD COLUMN dischargeValues TEXT NOT NULL DEFAULT ''",
    "UPDATE day_logs SET sexValues = COALESCE(sex, ''), dischargeValues = COALESCE(discharge, '')",
    // Sex used to be fixed to Pick one, even when its marker had the custom-category default.
    "UPDATE custom_categories SET singleChoice = 1 WHERE iconKey = 'builtin:sex'",
)

val MIGRATION_5_6 = sqlMigration(5, 6,
    "ALTER TABLE ui_overrides ADD COLUMN chart INTEGER",
    // Reordering used to store the ovulation test as shown, which only took effect when trying to conceive.
    // The switch now means what it says, so outside that phase keep it hidden as the user saw it.
    "UPDATE ui_overrides SET hidden = 1 WHERE `key` = 'category:ovulation_test' AND hidden = 0 AND " +
        "COALESCE((SELECT phase FROM situation WHERE id = 0), 'REGULAR') != 'TRYING_TO_CONCEIVE'",
)

val MIGRATION_4_5 = sqlMigration(4, 5,
    "ALTER TABLE day_logs ADD COLUMN appetite TEXT",
    "ALTER TABLE day_logs ADD COLUMN libido TEXT",
)

val MIGRATION_3_4 = sqlMigration(3, 4,
    "ALTER TABLE day_tags ADD COLUMN count INTEGER NOT NULL DEFAULT 1",
    "ALTER TABLE custom_categories ADD COLUMN counted INTEGER NOT NULL DEFAULT 0",
    "ALTER TABLE custom_categories ADD COLUMN itemSet TEXT",
    "ALTER TABLE situation ADD COLUMN painDiary INTEGER NOT NULL DEFAULT 0",
)

val MIGRATION_2_3 = sqlMigration(2, 3,
    "ALTER TABLE ui_overrides ADD COLUMN label TEXT",
    "ALTER TABLE ui_overrides ADD COLUMN iconKey TEXT",
    "ALTER TABLE custom_categories ADD COLUMN singleChoice INTEGER NOT NULL DEFAULT 0",
)

val MIGRATION_1_2 = sqlMigration(1, 2,
    "CREATE TABLE IF NOT EXISTS custom_categories (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT COLLATE NOCASE NOT NULL, iconKey TEXT NOT NULL, sortOrder INTEGER NOT NULL, archived INTEGER NOT NULL)",
    "CREATE UNIQUE INDEX IF NOT EXISTS index_custom_categories_name ON custom_categories (name)",
    "ALTER TABLE tags ADD COLUMN categoryId INTEGER REFERENCES custom_categories(id) ON DELETE RESTRICT",
    "ALTER TABLE tags ADD COLUMN iconKey TEXT NOT NULL DEFAULT 'tag'",
    "DROP INDEX index_tags_name",
    "CREATE INDEX index_tags_categoryId ON tags (categoryId)",
    "CREATE UNIQUE INDEX index_tags_categoryId_name ON tags (categoryId, name)",
    "ALTER TABLE day_logs ADD COLUMN ovulationTest TEXT",
    "CREATE TABLE IF NOT EXISTS ui_overrides (`key` TEXT NOT NULL PRIMARY KEY, hidden INTEGER NOT NULL, sortOrder INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS situation (id INTEGER NOT NULL PRIMARY KEY, phase TEXT NOT NULL, method TEXT NOT NULL, pillPackStartEpochDay INTEGER, pillActiveDays INTEGER, pillBreakDays INTEGER, fertileWindowEnabled INTEGER NOT NULL)",
    "CREATE TABLE IF NOT EXISTS reminders (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, kind TEXT NOT NULL, title TEXT, recurrenceKind TEXT NOT NULL, recurrenceN INTEGER, anchorEpochDay INTEGER, weekday TEXT, monthDay INTEGER, onceEpochDay INTEGER, time TEXT NOT NULL, enabled INTEGER NOT NULL, daysBefore INTEGER, lastDeliveredDate INTEGER)",
    "CREATE TABLE IF NOT EXISTS hint_dismissals (startPeriodId INTEGER NOT NULL PRIMARY KEY, FOREIGN KEY(startPeriodId) REFERENCES periods(id) ON DELETE CASCADE)",
)
