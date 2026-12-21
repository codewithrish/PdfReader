#if os(iOS)
import SwiftUI
import VisionKit

struct MobileDocumentScanner: UIViewControllerRepresentable {
    let onFinish: (Result<[URL], Error>?) -> Void
    static var available: Bool { VNDocumentCameraViewController.isSupported }

    func makeCoordinator() -> Coordinator { Coordinator(onFinish: onFinish) }
    func makeUIViewController(context: Context) -> VNDocumentCameraViewController {
        let camera = VNDocumentCameraViewController()
        camera.delegate = context.coordinator
        return camera
    }
    func updateUIViewController(_ camera: VNDocumentCameraViewController, context: Context) {}

    final class Coordinator: NSObject, VNDocumentCameraViewControllerDelegate {
        let onFinish: (Result<[URL], Error>?) -> Void
        init(onFinish: @escaping (Result<[URL], Error>?) -> Void) { self.onFinish = onFinish }

        func documentCameraViewControllerDidCancel(_ controller: VNDocumentCameraViewController) { onFinish(nil) }
        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFailWithError error: Error) {
            onFinish(.failure(error))
        }
        func documentCameraViewController(_ controller: VNDocumentCameraViewController, didFinishWith scan: VNDocumentCameraScan) {
            let folder = FileManager.default.temporaryDirectory.appending(path: UUID().uuidString)
            do {
                try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
                let urls = try (0..<scan.pageCount).map { index in
                    try autoreleasepool {
                        guard let data = scan.imageOfPage(at: index).jpegData(compressionQuality: 0.91)
                        else { throw OfficeIssue.output }
                        let url = folder.appending(path: "scan-page-\(index + 1).jpg")
                        try data.write(to: url, options: .atomic)
                        return url
                    }
                }
                onFinish(.success(urls))
            } catch {
                try? FileManager.default.removeItem(at: folder)
                onFinish(.failure(error))
            }
        }
    }
}
#endif
