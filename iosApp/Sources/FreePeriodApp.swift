import FreePeriodSpike
import SwiftUI
import UIKit

@main
struct FreePeriodApp: App {
    var body: some Scene {
        WindowGroup {
            SpikeView().ignoresSafeArea()
        }
    }
}

private struct SpikeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        SpikeViewControllerKt.makeSpikeViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
