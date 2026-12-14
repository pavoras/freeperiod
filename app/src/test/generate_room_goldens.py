"""Generate populated SQL fixtures using the checked-in Room schemas."""

import json
import sqlite3
from datetime import date
from pathlib import Path


ROOT = Path(__file__).resolve().parents[3]
SCHEMAS = ROOT / "app/schemas/org.freeperiod.app.data.db.FreePeriodDatabase"
DESTINATION = ROOT / "fixtures/golden/db"
EPOCH = date(1970, 1, 1)


def epoch_day(year, month, day):
    return (date(year, month, day) - EPOCH).days


def literal(value):
    if value is None:
        return "NULL"
    if isinstance(value, str):
        return " || char(10) || ".join(
            "'" + part.replace("'", "''") + "'" for part in value.split("\n")
        )
    return str(value)


def seed_rows(version):
    leap_day = epoch_day(2024, 2, 29)
    ongoing = epoch_day(2024, 4, 3)
    yield "periods", dict(id=7, startEpochDay=leap_day, endEpochDay=leap_day + 2, cycleUse="EXCLUDE")
    yield "periods", dict(id=42, startEpochDay=ongoing, endEpochDay=None, cycleUse="INCLUDE")
    yield "domain_settings", dict(id=0, typicalCycleLength=31, predictionsPaused=1)

    log = dict(epochDay=leap_day, flow="HEAVY", mood="GOOD", symptoms="BLOATING;CRAMPS",
               pain="MODERATE", sex="PROTECTED", discharge="CREAMY",
               note='Café, "déjà vu" 🌙\nZeile 2 — it\'s fine.')
    explicit_none = dict(epochDay=leap_day + 3, flow="NONE", symptoms="", pain="NONE",
                         sex="NONE", discharge="NONE")
    if version >= 2:
        log["ovulationTest"] = "NEGATIVE"
    if version >= 5:
        log.update(appetite="HIGH", libido="LOW")
    if version >= 7:
        log.update(sexValues="PROTECTED;UNPROTECTED", dischargeValues="CREAMY;UNUSUAL")
        explicit_none.update(sexValues="NONE", dischargeValues="NONE")
    yield "day_logs", log
    yield "day_logs", dict(epochDay=leap_day + 1, symptoms="", note="雨の日 ☔")
    yield "day_logs", explicit_none
    yield "tags", dict(id=11, name="Spaziergang; 50%", archived=1)
    yield "day_tags", dict(epochDay=leap_day, tagId=11)

    if version < 2:
        return
    category = dict(id=21, name="Pausen: draußen", iconKey="leaf", sortOrder=11, archived=1)
    if version >= 3:
        category["singleChoice"] = 1
    if version >= 4:
        category.update(counted=1, itemSet="pain_diary:where")
    yield "custom_categories", category
    if version >= 3:
        # Versions 3–6 may have this marker with the old category default.
        yield "custom_categories", dict(id=25, name="Sex", iconKey="builtin:sex", sortOrder=15, archived=0)
    yield "tags", dict(id=12, name="Tee: Minze", archived=0, categoryId=21, iconKey="leaf")
    link = dict(epochDay=leap_day, tagId=12)
    if version >= 4:
        link["count"] = 3
    yield "day_tags", link

    yield "ui_overrides", dict(key="category:ovulation_test", hidden=0, sortOrder=6)
    override = dict(key="item:mood:GOOD", hidden=1, sortOrder=5)
    if version >= 3:
        override.update(label="Gut ☀", iconKey="calm")
    if version >= 6:
        override["chart"] = 0
    yield "ui_overrides", override

    # Exercise both branches of the ovulation visibility migration.
    phase = "TRYING_TO_CONCEIVE" if version == 5 else "PERIMENOPAUSE"
    situation = dict(id=0, phase=phase, method="PILL_COMBINED", pillPackStartEpochDay=leap_day,
                     pillActiveDays=24, pillBreakDays=4, fertileWindowEnabled=0)
    if version >= 4:
        situation["painDiary"] = 1
    yield "situation", situation
    for reminder in (
        dict(id=31, kind="PERIOD_DUE", recurrenceKind="DAILY", time="08:15",
             enabled=1, daysBefore=4, lastDeliveredDate=leap_day),
        dict(id=32, kind="CUSTOM", title="Alle drei Tage", recurrenceKind="EVERY_N_DAYS",
             recurrenceN=3, anchorEpochDay=leap_day, time="09:00", enabled=0),
        dict(id=33, kind="CUSTOM", title="Wöchentlich", recurrenceKind="WEEKLY",
             weekday="THURSDAY", time="10:05", enabled=1),
        dict(id=34, kind="CUSTOM", title="Monatsende", recurrenceKind="MONTHLY_ON_DAY",
             monthDay=31, time="11:30", enabled=1),
        dict(id=35, kind="METHOD", recurrenceKind="EVERY_N_MONTHS", recurrenceN=2,
             anchorEpochDay=leap_day, time="12:00", enabled=1),
        dict(id=36, kind="CUSTOM", title="Einmal 🌙", recurrenceKind="ONCE",
             onceEpochDay=ongoing + 1, time="19:40", enabled=1),
    ):
        yield "reminders", reminder
    yield "hint_dismissals", dict(startPeriodId=7)


def generate(schema_path):
    schema = json.loads(schema_path.read_text(encoding="utf-8"))["database"]
    version = schema["version"]
    statements = [f"PRAGMA user_version = {version}"]
    for entity in schema["entities"]:
        ddl = [entity["createSql"], *(index["createSql"] for index in entity.get("indices", []))]
        statements.extend(sql.replace("${TABLE_NAME}", entity["tableName"]) for sql in ddl)
    statements.extend(schema["setupQueries"])
    for table, row in seed_rows(version):
        columns = ", ".join(f"`{column}`" for column in row)
        values = ", ".join(literal(value) for value in row.values())
        statements.append(f"INSERT INTO `{table}` ({columns}) VALUES ({values})")
    sql = ";\n".join(statements) + ";\n"
    # Fail generation if the seed rows don't fit the original schema.
    database = sqlite3.connect(":memory:")
    try:
        database.execute("PRAGMA foreign_keys = ON")
        database.executescript(sql)
    finally:
        database.close()
    (DESTINATION / f"v{version}.sql").write_bytes(sql.encode("utf-8"))


if __name__ == "__main__":
    DESTINATION.mkdir(parents=True, exist_ok=True)
    for version in range(1, 8):
        generate(SCHEMAS / f"{version}.json")
