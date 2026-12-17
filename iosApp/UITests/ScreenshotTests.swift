import XCTest

/**
 * Store screenshots with example entries (DemoData in the shared module), one set per app language. Runs only when
 * SCREENSHOT_DIR is set (workflow ios-screenshots.yml passes TEST_RUNNER_SCREENSHOT_DIR); the files get the Roborazzi
 * names that tools/store-boards.py reads, e.g. today/regular_enLight.png.
 */
final class ScreenshotTests: XCTestCase {
    /** Launch language, locale, file name suffix and the onboarding "Continue" label. */
    private let languages: [(String, String, String, String)] = [
        ("en", "en_US", "en", "Continue"),
        ("de", "de_DE", "de", "Weiter"),
        ("pt-BR", "pt_BR", "ptBR", "Continuar"),
        ("es", "es_ES", "es", "Continuar"),
        ("id", "id_ID", "id", "Lanjut"),
        ("tr", "tr_TR", "tr", "Devam et"),
        ("fr", "fr_FR", "fr", "Continuer"),
    ]

    /** Demo look (accent:theme:view:screen) and file name; the suffix is appended. */
    private let shots: [(String, String, String)] = [
        ("CORAL:LIGHT:calendar:today", "today/regular_", "Light"),
        ("INK:DARK:calendar:today", "today/regularInk_", "Dark"),
        ("INK:DARK:calendar:day", "day/filledInk_", "Dark"),
        ("SAGE:LIGHT:calendar:history", "history/chartsSage_", "Light"),
        ("PLUM:LIGHT:ring:today", "today/ringPlum_", "Light"),
    ]

    func testStoreScreenshots() throws {
        guard let dir = ProcessInfo.processInfo.environment["SCREENSHOT_DIR"], !dir.isEmpty else {
            throw XCTSkip("SCREENSHOT_DIR not set")
        }
        continueAfterFailure = false
        let app = XCUIApplication()
        // First the onboarding's past-periods page in every language (the app is new, onboarding not finished),
        // then the demo entries, which finish onboarding.
        for (language, locale, suffix, next) in languages {
            launch(app, language, locale, [])
            for _ in 0..<3 {
                let button = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", next)).firstMatch
                XCTAssertTrue(button.waitForExistence(timeout: 20), "No \(next) button")
                button.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
                settle()
            }
            save(dir, "onboarding/pastPeriods_\(suffix)Light")
            app.terminate()
        }
        for (language, locale, suffix, _) in languages {
            for (look, name, mode) in shots {
                launch(app, language, locale, ["-FreePeriodDemo", look])
                settle(3)
                save(dir, "\(name)\(suffix)\(mode)")
                app.terminate()
            }
        }
    }

    private func launch(_ app: XCUIApplication, _ language: String, _ locale: String, _ extra: [String]) {
        app.launchArguments = ["-AppleLanguages", "(\(language))", "-AppleLocale", locale] + extra
        app.launch()
        XCTAssertTrue(app.wait(for: .runningForeground, timeout: 30))
        settle(3)
    }

    private func settle(_ seconds: TimeInterval = 1.5) {
        RunLoop.current.run(until: Date().addingTimeInterval(seconds))
    }

    private func save(_ dir: String, _ name: String) {
        let screenshot = XCUIScreen.main.screenshot()
        let url = URL(fileURLWithPath: dir).appendingPathComponent(name + ".png")
        do {
            try FileManager.default.createDirectory(at: url.deletingLastPathComponent(), withIntermediateDirectories: true)
            try screenshot.pngRepresentation.write(to: url)
        } catch {
            XCTFail("Could not write \(url.path): \(error)")
        }
        let attachment = XCTAttachment(screenshot: screenshot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
