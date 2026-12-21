#if os(iOS)
import SwiftUI
import VisionKit

struct OneSendQrScanner: UIViewControllerRepresentable {
    let onResult: (String?) -> Void

    static var isAvailable: Bool {
        DataScannerViewController.isSupported && DataScannerViewController.isAvailable
    }

    func makeCoordinator() -> Coordinator { Coordinator(onResult: onResult) }

    func makeUIViewController(context: Context) -> DataScannerViewController {
        let scanner = DataScannerViewController(
            recognizedDataTypes: [.barcode(symbologies: [.qr])],
            qualityLevel: .balanced,
            recognizesMultipleItems: false,
            isHighFrameRateTrackingEnabled: false,
            isHighlightingEnabled: true
        )
        scanner.delegate = context.coordinator
        return scanner
    }

    func updateUIViewController(_ scanner: DataScannerViewController, context: Context) {
        let coordinator = context.coordinator
        guard !coordinator.started else { return }
        coordinator.started = true
        Task { @MainActor in
            do { try scanner.startScanning() }
            catch { coordinator.finish(nil) }
        }
    }

    static func dismantleUIViewController(_ scanner: DataScannerViewController, coordinator: Coordinator) {
        scanner.stopScanning()
    }

    final class Coordinator: NSObject, DataScannerViewControllerDelegate {
        var started = false
        private var finished = false
        private let onResult: (String?) -> Void

        init(onResult: @escaping (String?) -> Void) { self.onResult = onResult }

        func dataScanner(_ dataScanner: DataScannerViewController, didAdd addedItems: [RecognizedItem], allItems: [RecognizedItem]) {
            for item in addedItems {
                if case let .barcode(barcode) = item, let text = barcode.payloadStringValue {
                    dataScanner.stopScanning()
                    finish(text)
                    return
                }
            }
        }

        func dataScanner(_ dataScanner: DataScannerViewController, becameUnavailableWithError error: DataScannerViewController.ScanningUnavailable) {
            finish(nil)
        }

        func finish(_ result: String?) {
            guard !finished else { return }
            finished = true
            onResult(result)
        }
    }
}
#endif
