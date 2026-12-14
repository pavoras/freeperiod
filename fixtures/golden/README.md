# Storage golden fixtures

Never edit a fixture by hand. A fixture diff means a format change. All records are synthetic, and
normal test runs only read the checked-in fixtures.

| Files | Contents |
|---|---|
| `backup/v1.json` through `v4.json` | Exact UTF-8 plaintext for each backup schema. |
| `backup/v1.fpbackup` through `v4.fpbackup` | Matching format-1 encrypted backups with test password `Pässwörd-🔒`, 600,000 PBKDF2 iterations and a fixed salt and nonce per schema. |
| `csv/diary.csv` | RFC 4180 export of the schema-4 diary as UTF-8 with CRLF record endings. Imports preserve the fields CSV carries. Period IDs, open ends, prediction flags and catalog metadata are outside that projection. |
| `db/v1.sql` through `v7.sql` | Room DDL, identity hash and user version from each exported schema, plus version-appropriate rows. |
| `datastore/device_settings.preferences_pb` | All 27 active settings keys with non-default values, including a synthetic sealed-password value. The app removes the retired `dynamic_color` key. |

The legacy backup shapes come from `fb51848` (schema 1), `bbb3f73` (initial schema 2) and
`fc9e197^` (last schema-3 writer). Schema 3 first appeared in `c0859e6` and gained optional fields
before schema 4. Schema 1 had no reminder support. Schemas 1–3 used scalar sex and discharge
fields. Schema 4 captures the legacy scalar fields alongside the full sets.

## Regeneration

From the repository root with the usual offline Gradle/JDK/Android environment, run the generators
below in PowerShell. The DataStore task uses the app test environment Claude runs.

```powershell
$env:FREEPERIOD_REGENERATE_DIARY_GOLDENS = '1'
gradle --offline :engine:test --tests '*BackupGoldenTest.regenerateBackupAndCsvWhenRequested' --rerun-tasks
Remove-Item Env:FREEPERIOD_REGENERATE_DIARY_GOLDENS

python app/src/test/generate_room_goldens.py

$env:FREEPERIOD_REGENERATE_SETTINGS_GOLDEN = '1'
gradle --offline :app:testPlayDebugUnitTest --tests '*DeviceSettingsGoldenTest.appWritesTheSamePreferencesBytes' --rerun-tasks
Remove-Item Env:FREEPERIOD_REGENERATE_SETTINGS_GOLDEN
```
