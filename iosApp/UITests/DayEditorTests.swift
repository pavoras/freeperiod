import CoreGraphics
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
        _ = element("period-on", in: app)
        element("flow-LIGHT-off", in: app, scrollIntoView: true).tap()
        _ = element("flow-LIGHT-on", in: app)
        element("symptom-CRAMPS-off", in: app, scrollIntoView: true).tap()
        _ = element("symptom-CRAMPS-on", in: app)
        let noteText = "Simulator note"
        let note = element("entry-note", in: app, scrollIntoView: true)
        note.tap()
        app.typeText(noteText)
        element("save-entry", in: app).tap()
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))

        app.terminate()
        app.launch()
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))
        day.tap()
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 10))
        _ = element("period-on", in: app)
        _ = element("flow-LIGHT-on", in: app, scrollIntoView: true)
        _ = element("symptom-CRAMPS-on", in: app, scrollIntoView: true)
        assertNote(noteText, in: element("entry-note", in: app, scrollIntoView: true))

        let screenshot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        screenshot.name = "day-editor-\(language)"
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }

    private func element(
        _ identifier: String,
        in app: XCUIApplication,
        scrollIntoView: Bool = false,
        file: StaticString = #filePath,
        line: UInt = #line
    ) -> XCUIElement {
        let element = app.descendants(matching: .any).matching(identifier: identifier).firstMatch
        if scrollIntoView {
            // Visit fields in form order while the keyboard is closed.
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.78))
            let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.48))
            for _ in 0..<4 {
                if element.waitForExistence(timeout: 1), element.isHittable { return element }
                start.press(forDuration: 0.05, thenDragTo: end)
            }
        }
        XCTAssertTrue(element.waitForExistence(timeout: 10), "Missing element \(identifier)", file: file, line: line)
        XCTAssertTrue(element.isHittable, "Element is outside the visible form: \(identifier)", file: file, line: line)
        return element
    }

    private func assertNote(_ expected: String, in field: XCUIElement, file: StaticString = #filePath, line: UInt = #line) {
        let nodes = [field] + field.descendants(matching: .any).allElementsBoundByIndex
        XCTAssertTrue(nodes.contains { ($0.value as? String) == expected || $0.label == expected },
                      "The note field does not show the expected text", file: file, line: line)
    }
}
