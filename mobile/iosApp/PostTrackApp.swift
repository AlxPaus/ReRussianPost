import SwiftUI
import PostTrackKit

@main
struct PostTrackApp: App {
    var body: some Scene {
        WindowGroup {
            PostTrackView().ignoresSafeArea()
        }
    }
}

private struct PostTrackView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
