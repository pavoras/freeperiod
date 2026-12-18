import CoreGraphics
import XCTest

/**
 * Period entry on Today (1.7.0): the "Edit periods" mode, hold and drag over days, and the diary sheet with its
 * period switch and its ways out. Every test leaves no period behind, so the smoke test after it starts clean.
 * "Period started" keeping the period open on the next days is covered by the shared unit tests.
 */
final class PeriodEntryTests: XCTestCase {
    private let app = XCUIApplication()
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .current
        return calendar
    }()

    override func setUp() {
        continueAfterFailure = false
        app.launchArguments = ["-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
        app.launch()
        // A new install shows the onboarding first; Skip on every page finishes it.
        for _ in 0..<10 {
            if label("Edit periods", in: app).exists { break }
            let skip = label("Skip", in: app)
            if waitUntil(timeout: 20, { self.tappable(skip, in: self.app) || self.label("Edit periods", in: self.app).exists }),
               !label("Edit periods", in: app).exists {
                tapCenter(of: skip)
            }
        }
        dismissHints(in: app)
        XCTAssertTrue(waitUntil { self.tappable(self.label("Edit periods", in: self.app), in: self.app) },
            "Today has no Edit periods button")
    }

    func testEditModeTogglesDaysWithUndo() {
        let day = anchor().addingDays(-2, calendar)
        tapCenter(of: label("Edit periods", in: app))
        XCTAssertTrue(waitUntil { self.label("Tap days to mark or unmark your period.", in: self.app).exists }, "No edit mode hint")
        XCTAssertTrue(label("Done", in: app).exists, "Edit periods did not turn into Done")

        tapDay(day)
        XCTAssertTrue(waitUntil { self.isPeriodDay(day) }, "A tap in edit mode did not mark the day")
        XCTAssertTrue(waitUntil { self.label("Period days saved.", in: self.app).exists }, "No notice after marking")
        attachScreenshot("edit-marked")
        tapCenter(of: label("Undo", in: app))
        XCTAssertTrue(waitUntil { !self.isPeriodDay(day) }, "Undo did not unmark the day")
        XCTAssertTrue(waitUntil { self.label("Undone.", in: self.app).exists }, "No notice after Undo")

        tapDay(day)
        XCTAssertTrue(waitUntil { self.isPeriodDay(day) }, "The second tap did not mark the day")
        tapDay(day)
        XCTAssertTrue(waitUntil { !self.isPeriodDay(day) }, "A tap on a marked day did not unmark it")
        XCTAssertTrue(waitUntil { self.label("Period day removed.", in: self.app).exists }, "No notice after unmarking")

        tapCenter(of: label("Done", in: app))
        XCTAssertTrue(waitUntil { self.label("Edit periods", in: self.app).exists }, "Done did not end edit mode")
        XCTAssertTrue(waitUntil { !self.tagged("edit-bar", in: self.app).exists }, "The edit bar stayed after Done")
        // Outside edit mode a tap opens the diary instead of marking.
        tapDay(day)
        XCTAssertTrue(waitUntil { self.label("Period on this day", in: self.app).exists }, "A tap after Done did not open the diary")
        XCTAssertFalse(isPeriodDay(day), "A tap after Done marked the day")
        tapCenter(of: label("Close", in: app))
        XCTAssertTrue(waitUntil { !self.label("Period on this day", in: self.app).exists }, "The diary did not close")
    }

    func testHoldAndDragMarksRange() {
        let last = anchor().addingDays(-1, calendar)
        let middle = last.addingDays(-1, calendar)
        let first = last.addingDays(-2, calendar)
        XCTAssertTrue(ensureVisible(first) && ensureVisible(last), "The days to drag over are not on screen")
        let from = dayCell(first).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        let to = dayCell(last).coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        from.press(forDuration: 1.0, thenDragTo: to)
        XCTAssertTrue(waitUntil { self.isPeriodDay(first) && self.isPeriodDay(middle) && self.isPeriodDay(last) },
            "Hold and drag did not mark every day from the first to the last one")
        XCTAssertTrue(label("Edit periods", in: app).exists, "Hold and drag switched to edit mode")
        attachScreenshot("drag-marked")
        // The snackbar's Undo takes the range back.
        let undo = label("Undo", in: app)
        XCTAssertTrue(waitUntil { self.tappable(undo, in: self.app) }, "No Undo after hold and drag")
        tapCenter(of: undo)
        XCTAssertTrue(waitUntil { !self.isPeriodDay(first) && !self.isPeriodDay(middle) && !self.isPeriodDay(last) },
            "Undo did not remove the dragged days")
    }

    func testDiarySwitchAndWaysToClose() {
        let today = calendar.startOfDay(for: Date())
        let periodSwitch = label("Period on this day", in: app)
        let close = label("Close", in: app)

        // A tap on a day opens its diary; the switch marks the day.
        tapDay(today)
        XCTAssertTrue(waitUntil { self.tappable(periodSwitch, in: self.app) }, "A tap on today did not open the diary")
        tapCenter(of: periodSwitch)
        settle()
        attachScreenshot("diary-switch-on")
        tapCenter(of: close)
        XCTAssertTrue(waitUntil { !periodSwitch.exists }, "X did not close the diary")
        XCTAssertTrue(waitUntil { self.isPeriodDay(today) }, "The switch did not mark today")
        XCTAssertTrue(label("Period ended", in: app).exists, "Today's period is not going on")

        tapDay(today)
        XCTAssertTrue(waitUntil { self.tappable(periodSwitch, in: self.app) }, "The diary did not open again")
        tapCenter(of: periodSwitch)
        settle()

        // A drag that starts low in the sheet scrolls the entry and never closes it.
        let top = close.frame.minY
        drag(fromY: 0.8, toY: 0.4)
        XCTAssertTrue(waitUntil(timeout: 5) { !close.exists || close.frame.minY < top - 40 }, "A drag up did not scroll the diary")
        drag(fromY: 0.4, toY: 0.9)
        drag(fromY: 0.4, toY: 0.9)
        settle()
        XCTAssertTrue(periodSwitch.exists, "A drag down that started low closed the diary")
        XCTAssertTrue(waitUntil(timeout: 5) { close.exists && abs(close.frame.minY - top) < 20 }, "A drag down did not scroll back")
        attachScreenshot("diary-after-low-drag")

        // A drag down from the top of the sheet closes it, and the calendar takes the very next tap.
        drag(fromY: 0.12, toY: 0.85)
        XCTAssertTrue(waitUntil(timeout: 5) { !periodSwitch.exists }, "A drag down from the sheet top did not close the diary")
        tapDay(today, scrolling: false)
        XCTAssertTrue(waitUntil(timeout: 5) { self.tappable(periodSwitch, in: self.app) },
            "The calendar did not take the first tap after the diary closed")
        tapCenter(of: close)
        XCTAssertTrue(waitUntil { !periodSwitch.exists }, "X did not close the diary")
        XCTAssertTrue(waitUntil { !self.isPeriodDay(today) }, "The switch did not unmark today")
        XCTAssertTrue(label("Period started", in: app).exists, "Today still has a period going on")
    }

    // MARK: Calendar

    /** Today, or the first of the month if today is too close to it, so days before it stay in one month. */
    private func anchor() -> Date {
        let today = calendar.startOfDay(for: Date())
        return calendar.component(.day, from: today) >= 4 ? today : calendar.dateInterval(of: .month, for: today)!.start
    }

    private func dayText(_ day: Date) -> String {
        let format = DateFormatter()
        format.locale = Locale(identifier: "en_US")
        format.calendar = calendar
        format.timeZone = calendar.timeZone
        format.dateFormat = "d MMMM yyyy"
        return format.string(from: day)
    }

    /** A calendar day: its label starts with the date ("18 December 2026, period day, today"). */
    private func dayCell(_ day: Date) -> XCUIElement {
        let text = dayText(day)
        return app.descendants(matching: .any)
            .matching(NSPredicate(format: "label == %@ OR label BEGINSWITH %@", text, text + ",")).firstMatch
    }

    private func isPeriodDay(_ day: Date) -> Bool {
        let cell = dayCell(day)
        return cell.exists && cell.label.contains("period day")
    }

    private func tapDay(_ day: Date, scrolling: Bool = true) {
        if scrolling { XCTAssertTrue(ensureVisible(day), "\(dayText(day)) is not on screen") }
        tapCenter(of: dayCell(day))
    }

    /** Top and bottom of the calendar's scrolling part: under the weekday row, above the dots or the edit bar. */
    private func calendarArea() -> (CGFloat, CGFloat)? {
        let header = label("Wednesday", in: app)
        guard header.exists else { return nil }
        let top = header.frame.maxY
        let bottom = [tagged("edit-bar", in: app), label("Calendar", in: app), tagged("action-bar", in: app)]
            .filter { $0.exists }.map { $0.frame.minY }.filter { $0 > top + 100 }.min() ?? app.frame.maxY
        return (top, bottom)
    }

    /** Scrolls the calendar until [day] is fully in its scrolling part. */
    private func ensureVisible(_ day: Date) -> Bool {
        for _ in 0..<8 {
            guard let area = calendarArea() else { return false }
            let (top, bottom) = area
            let cell = dayCell(day)
            if cell.exists, cell.frame.minY >= top - 1, cell.frame.maxY <= bottom + 1 { return true }
            let middle = (top + bottom) / 2
            // Below the area: move the rows up; above it or not laid out: move them down to earlier weeks.
            let up = cell.exists && cell.frame.midY > middle
            let start = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: app.frame.midX, dy: middle))
            start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: up ? -60 : 60)),
                withVelocity: .slow, thenHoldForDuration: 0.3)
            settle(0.5)
        }
        return false
    }

    /** A slow vertical drag across the screen, from and to a share of its height. */
    private func drag(fromY: CGFloat, toY: CGFloat) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: fromY))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: toY))
        start.press(forDuration: 0.05, thenDragTo: end, withVelocity: .slow, thenHoldForDuration: 0.1)
    }
}

private extension Date {
    func addingDays(_ days: Int, _ calendar: Calendar) -> Date {
        calendar.date(byAdding: .day, value: days, to: self)!
    }
}
