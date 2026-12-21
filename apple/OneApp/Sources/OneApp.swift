import OneAppKit
import SwiftUI

@main
struct OneApp: App {
    var body: some Scene {
        WindowGroup {
            OneAppWorkspaceView()
        }
        #if os(macOS)
        .defaultSize(width: 760, height: 550)
        #endif
    }
}
