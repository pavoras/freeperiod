# iOS day editor spike

The iPhone app uses `:spike` with `-Pfreeperiod.ios=true`. It opens three fixed sample days in Compose Multiplatform, navigates to a day editor, and uses the iOS language preference to select English or German resources, including the logged-day plural.

Save waits for a Room upsert through bundled SQLite in the app's Application Support directory. CI starts from a fresh simulator for each language, saves an entry, terminates the app, and reopens the same day to assert the stored period, flow, symptom and note. Each run attaches a screenshot of the reopened editor.

This is throwaway Phase 0 code with an isolated database. Phase 2 moves the real screen, data model, and editing behavior. Use a fresh installation for each language test when running the XCUITest locally.
