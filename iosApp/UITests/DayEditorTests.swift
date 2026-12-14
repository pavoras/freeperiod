import CoreGraphics
import XCTest

final class DayEditorTests: XCTestCase {
    func testDayEditorSurvivesRestartInEnglish() {
        verifyRestart(
            language: "en", title: "Day entry", zeroDays: "0 days logged", oneDay: "1 day logged",
            periodState: ("Off", "On"), chipState: ("Not selected", "Selected")
        )
    }

    func testDayEditorSurvivesRestartInGerman() {
        verifyRestart(
            language: "de", title: "Tageseintrag", zeroDays: "0 Tage erfasst", oneDay: "1 Tag erfasst",
            periodState: ("Aus", "Ein"), chipState: ("Nicht ausgewählt", "Ausgewählt")
        )
    }

    private func verifyRestart(
        language: String,
        title: String,
        zeroDays: String,
        oneDay: String,
        periodState: (off: String, on: String),
        chipState: (off: String, on: String)
    ) {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(\(language))"]
        app.launch()

        XCTAssertTrue(app.staticTexts[zeroDays].waitForExistence(timeout: 10))
        tapCenter(of: element("day-0", in: app))
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 10))

        let controls = [("period", periodState), ("flow-LIGHT", chipState), ("symptom-CRAMPS", chipState)]
        for (id, states) in controls {
            let control = element(id, in: app, scrollIntoView: true)
            assertState(false, of: control, id: id, labels: states)
            tapCenter(of: control)
            assertState(true, of: control, id: id, labels: states)
        }
        let noteText = "Simulator 36"
        let note = element("entry-note", in: app, scrollIntoView: true)
        tapCenter(of: note)
        app.typeText(noteText)
        assertNote(noteText, in: note)
        tapCenter(of: element("save-entry", in: app))
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))

        app.terminate()
        XCTAssertTrue(app.wait(for: .notRunning, timeout: 10))
        app.launch()
        XCTAssertTrue(app.staticTexts[oneDay].waitForExistence(timeout: 10))
        tapCenter(of: element("day-0", in: app))
        XCTAssertTrue(app.staticTexts[title].waitForExistence(timeout: 10))
        for (id, states) in controls {
            let control = element(id, in: app, scrollIntoView: true)
            assertState(true, of: control, id: id, labels: states)
        }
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
        let element = app.descendants(matching: .any)
            .matching(NSPredicate(format: "identifier == %@", identifier)).firstMatch
        let tappable = {
            guard element.exists, element.isEnabled else { return false }
            // isHittable reports an XCTest failure while Compose is still laying out, so check the frame.
            let frame = element.frame
            return !frame.isEmpty && app.frame.contains(CGPoint(x: frame.midX, y: frame.midY))
        }
        if scrollIntoView {
            // Visit fields in form order while the keyboard is closed.
            let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.78))
            let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.48))
            for _ in 0..<4 {
                if waitUntil(timeout: 1, tappable) { return element }
                start.press(forDuration: 0.05, thenDragTo: end)
            }
        }
        XCTAssertTrue(waitUntil(tappable), element.exists ? "Could not tap \(identifier)" : "Missing \(identifier)",
                      file: file, line: line)
        return element
    }

    private func tapCenter(of element: XCUIElement) {
        element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    private func assertState(
        _ active: Bool,
        of element: XCUIElement,
        id: String,
        labels: (off: String, on: String),
        file: StaticString = #filePath,
        line: UInt = #line
    ) {
        let expected = active ? labels.on : labels.off
        let matched = waitUntil {
            guard element.exists else { return false }
            let value = element.value as? String
            if value == labels.off || value == labels.on { return value == expected }
            if value == "0" || value == "1" { return value == (active ? "1" : "0") }
            return element.isSelected == active
        }
        if !matched {
            let observed = element.exists ? "value \(String(describing: element.value)), selected \(element.isSelected)" : "element missing"
            XCTFail("Expected \(id) to report \(expected) (\(observed))", file: file, line: line)
        }
    }

    private func assertNote(_ expected: String, in field: XCUIElement, file: StaticString = #filePath, line: UInt = #line) {
        let matched = waitUntil {
            guard field.exists else { return false }
            if (field.value as? String) == expected || field.label == expected { return true }
            return field.descendants(matching: .any).allElementsBoundByIndex.contains {
                ($0.value as? String) == expected || $0.label == expected
            }
        }
        XCTAssertTrue(matched, "The note field does not show the expected text", file: file, line: line)
    }

    private func waitUntil(timeout: TimeInterval = 20, _ condition: @escaping () -> Bool) -> Bool {
        let predicate = NSPredicate { _, _ in condition() }
        let expectation = XCTNSPredicateExpectation(predicate: predicate, object: nil)
        return XCTWaiter.wait(for: [expectation], timeout: timeout) == .completed
    }
}
