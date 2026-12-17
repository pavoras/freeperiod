import CoreGraphics
import XCTest

/** Onboarding, one logged period and a restart: the data must still be there. */
final class SmokeTests: XCTestCase {
    func testPeriodSurvivesRestart() {
        continueAfterFailure = false
        let app = XCUIApplication()
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()

        // Skip every onboarding page; the last Skip finishes onboarding.
        for _ in 0..<10 {
            if label("Period started", in: app).exists { break }
            let skip = label("Skip", in: app)
            if waitUntil(timeout: 20, { self.tappable(skip, in: app) || self.label("Period started", in: app).exists }),
               !label("Period started", in: app).exists {
                tapCenter(of: skip)
            }
        }
        // The first Today visit shows a one-time "Good to know" dialog.
        dismissHints(in: app)
        let start = label("Period started", in: app)
        XCTAssertTrue(waitUntil { self.tappable(start, in: app) }, "Today has no Period started button")
        tapCenter(of: start)
        XCTAssertTrue(waitUntil { self.label("Period ended", in: app).exists }, "The period did not start")
        attachScreenshot("logged")

        app.terminate()
        XCTAssertTrue(app.wait(for: .notRunning, timeout: 20))
        app.launch()
        dismissHints(in: app)
        XCTAssertTrue(waitUntil { self.label("Period ended", in: app).exists }, "The period is gone after the restart")
        XCTAssertFalse(label("Skip", in: app).exists, "Onboarding came back after the restart")
        attachScreenshot("after-restart")
    }

    private func dismissHints(in app: XCUIApplication) {
        let gotIt = label("Got it", in: app)
        if waitUntil(timeout: 10, { self.tappable(gotIt, in: app) }) {
            tapCenter(of: gotIt)
            XCTAssertTrue(waitUntil { !gotIt.exists }, "The hint dialog did not close")
        }
    }

    private func label(_ text: String, in app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", text)).firstMatch
    }

    // isHittable reports an XCTest failure while Compose is still laying out, so check the frame.
    private func tappable(_ element: XCUIElement, in app: XCUIApplication) -> Bool {
        guard element.exists else { return false }
        let frame = element.frame
        return !frame.isEmpty && app.frame.contains(CGPoint(x: frame.midX, y: frame.midY))
    }

    private func tapCenter(of element: XCUIElement) {
        element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    private func waitUntil(timeout: TimeInterval = 20, _ condition: @escaping () -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if condition() { return true }
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        }
        return condition()
    }

    private func attachScreenshot(_ name: String) {
        let screenshot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        screenshot.name = name
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }
}
