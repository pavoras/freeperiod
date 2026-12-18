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
}
