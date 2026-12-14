import XCTest

final class DayEditorTests: XCTestCase {
    func testDayEditorSurvivesRestartInEnglish() {
        verifyRestart(language: "en", title: "Day entry", zeroDays: "0 days logged", oneDay: "1 day logged")
    }

    func testDayEditorSurvivesRestartInGerman() {
        verifyRestart(language: "de", title: "Tageseintrag", zeroDays: "0 Tage erfasst", oneDay: "1 Tag erfasst")
    }

    private func verifyRestart(language: String, title: String, zeroDays: String, oneDay: String) {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(\(language))"]
        app.launch()

        XCTAssertTrue(app.staticTexts[zeroDays].waitForExistence(timeout: 10))
        let day = element("day-0", in: app)
        day.tap()
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 10))

        element("period-off", in: app).tap()
        element("flow-LIGHT-off", in: app).tap()
        element("symptom-CRAMPS-off", in: app).tap()
        let noteText = "Simulator note"
        let note = element("entry-note", in: app)
        note.tap()
        note.typeText(noteText)
        element("save-entry", in: app).tap()
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))

        app.terminate()
        app.launch()
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))
        day.tap()
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 10))
        _ = element("period-on", in: app)
        _ = element("flow-LIGHT-on", in: app)
        _ = element("symptom-CRAMPS-on", in: app)
        XCTAssertEqual(element("entry-note", in: app).value as? String, noteText)

        let screenshot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        screenshot.name = "day-editor-\(language)"
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }

    private func element(_ identifier: String, in app: XCUIApplication) -> XCUIElement {
        let element = app.descendants(matching: .any).matching(identifier: identifier).firstMatch
        XCTAssertTrue(element.waitForExistence(timeout: 10), "Missing element \(identifier)")
        return element
    }
}
