import FreePeriodShared
import SwiftUI

@main
struct FreePeriodApp: App {
    var body: some Scene {
        WindowGroup {
            Text(verbatim: SharedApp.shared.displayName())
        }
    }
}
