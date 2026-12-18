import CoreGraphics
import XCTest

/** Helpers for driving the Compose UI, which XCUITest sees through its accessibility labels. */
extension XCTestCase {
    func label(_ text: String, in app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", text)).firstMatch
    }

    /** A Compose test tag, which Compose on iOS passes on as the accessibility identifier. */
    func tagged(_ tag: String, in app: XCUIApplication) -> XCUIElement {
        app.descendants(matching: .any).matching(identifier: tag).firstMatch
    }

    // isHittable reports an XCTest failure while Compose is still laying out, so check the frame.
    func tappable(_ element: XCUIElement, in app: XCUIApplication) -> Bool {
        guard element.exists else { return false }
        let frame = element.frame
        return !frame.isEmpty && app.frame.contains(CGPoint(x: frame.midX, y: frame.midY))
    }

    func tapCenter(of element: XCUIElement) {
        element.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
    }

    func waitUntil(timeout: TimeInterval = 20, _ condition: @escaping () -> Bool) -> Bool {
        let deadline = Date().addingTimeInterval(timeout)
        while Date() < deadline {
            if condition() { return true }
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        }
        return condition()
    }

    func settle(_ seconds: TimeInterval = 1) {
        RunLoop.current.run(until: Date().addingTimeInterval(seconds))
    }

    /** Closes the one-time "Good to know" dialog on the first Today visit, if it shows. */
    func dismissHints(in app: XCUIApplication) {
        let gotIt = label("Got it", in: app)
        if waitUntil(timeout: 10, { self.tappable(gotIt, in: app) }) {
            tapCenter(of: gotIt)
            XCTAssertTrue(waitUntil { !gotIt.exists }, "The hint dialog did not close")
        }
    }

    func attachScreenshot(_ name: String) {
        let screenshot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        screenshot.name = name
        screenshot.lifetime = .keepAlways
        add(screenshot)
    }
}
