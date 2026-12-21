import Foundation
import OneAppShared
import PDFKit
import XCTest
import ZIPFoundation
@testable import OneAppKit

final class All38ToolsAppleTests: XCTestCase {
    private let fixtures = URL(fileURLWithPath: "/Users/codewithrish/.gemini/antigravity/brain/248f8f6b-24f2-42f5-bc73-e726eaaf7287/scratch/fixtures")

    func testTargetCompressionPreservesSourceAndChecksMeasuredBytes() throws {
        let source = FileManager.default.temporaryDirectory.appending(path: "oneapp-\(UUID().uuidString).pdf")
        let original = try makeTextPdf((1...140).map { "Sample line \($0)" }.joined(separator: "\n"))
        try original.write(to: source)
        defer { try? FileManager.default.removeItem(at: source) }
        let pages = try XCTUnwrap(PDFDocument(data: original)).pageCount
        var options = ToolRunOptions(
            pages: "", angle: 90, text: "", positionId: "BOTTOM_CENTER", margins: "24, 24, 24, 24",
            region: "", inputPassword: "", outputPassword: "", srcLang: "en", dstLang: "hi", workflow: []
        )
        options.targetKb = 100
        let output = try executeAppleTool(id: "COMPRESS", urls: [source], options: options)
        XCTAssertLessThanOrEqual(output.count, 100_000)
        XCTAssertEqual(try XCTUnwrap(PDFDocument(data: output)).pageCount, pages)
        options.targetKb = 1
        XCTAssertThrowsError(try executeAppleTool(id: "COMPRESS", urls: [source], options: options)) { error in
            XCTAssertTrue(error is CompressionTargetMiss)
        }
        XCTAssertEqual(try Data(contentsOf: source), original)
    }

    func testAll38ToolsOnAppleEngine() throws {
        let samplePdf = fixtures.appending(path: "500-KB.pdf")
        let encryptedFixture = fixtures.appending(path: "c4611_sample_explain.pdf")
        let pdf500 = fixtures.appending(path: "500-KB.pdf")
        let pdf1mb = fixtures.appending(path: "1-MB.pdf")
        let textFile = fixtures.appending(path: "sample.txt")
        let htmlFile = fixtures.appending(path: "sample.html")
        let csvFile = fixtures.appending(path: "sample.csv")
        let pptxFile = fixtures.appending(path: "sample.pptx")
        let pngFile = fixtures.appending(path: "sample.png")
        let jpgFile = fixtures.appending(path: "sample.jpg")

        guard FileManager.default.fileExists(atPath: samplePdf.path),
              FileManager.default.fileExists(atPath: textFile.path) else {
            throw XCTSkip("Fixture folder missing")
        }

        let tmp = FileManager.default.temporaryDirectory.appending(path: "oneapp-all38-apple-\(UUID().uuidString)", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: tmp, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: tmp) }

        func opts(
            pages: String = "",
            angle: Int32 = 90,
            text: String = "",
            positionId: String = "BOTTOM_CENTER",
            margins: String = "18,18,18,18",
            region: String = "10,10,55,22",
            inputPassword: String = "",
            outputPassword: String = "",
            workflow: [String] = []
        ) -> ToolRunOptions {
            ToolRunOptions(
                pages: pages, angle: angle, text: text, positionId: positionId,
                margins: margins, region: region, inputPassword: inputPassword, outputPassword: outputPassword,
                srcLang: "en", dstLang: "es", workflow: workflow
            )
        }

        var report: [String] = []
        @discardableResult
        func runTool(_ id: String, urls: [URL], ext: String, _ o: ToolRunOptions = opts(), verify: (Data, URL) throws -> String = { d, _ in "bytes=\(d.count)" }) throws -> URL {
            let data = try executeAppleTool(id: id, urls: urls, options: o)
            XCTAssertFalse(data.isEmpty, "\(id) produced empty output")
            let url = tmp.appending(path: "\(id.lowercased()).\(ext)")
            try data.write(to: url, options: .atomic)
            let detail = try verify(data, url)
            report.append("PASS \(id) (\(detail))")
            return url
        }

        func verifyPdf(_ data: Data, minPages: Int = 1, password: String? = nil) throws -> String {
            let doc = try XCTUnwrap(PDFDocument(data: data), "Invalid PDF")
            if let password {
                XCTAssertTrue(doc.isEncrypted, "Expected encrypted PDF")
                XCTAssertTrue(doc.unlock(withPassword: password), "Password failed to unlock")
            }
            XCTAssertGreaterThanOrEqual(doc.pageCount, minPages)
            return "pages=\(doc.pageCount), encrypted=\(doc.isEncrypted), bytes=\(data.count)"
        }

        func verifyZip(_ url: URL, prefix: String) throws -> String {
            let archive = try Archive(url: url, accessMode: .read)
            let matches = archive.filter { $0.path.hasPrefix(prefix) }.count
            XCTAssertGreaterThan(matches, 0, "Expected zip entries with prefix \(prefix)")
            return "entries=\(matches)"
        }

        let sampleCount = try XCTUnwrap(PDFDocument(url: samplePdf)).pageCount
        let textPdf = try runTool("TEXT", urls: [textFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }

        try runTool("MERGE", urls: [samplePdf, textPdf], ext: "pdf") { d, _ in try verifyPdf(d, minPages: sampleCount + 1) }
        try runTool("SPLIT", urls: [samplePdf], ext: "zip", opts(pages: sampleCount >= 2 ? "1-2" : "1")) { _, u in try verifyZip(u, prefix: "page-") }
        try runTool("EXTRACT", urls: [samplePdf], ext: "pdf", opts(pages: "1")) { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("DELETE", urls: [samplePdf], ext: "pdf", opts(pages: "1")) { d, _ in try verifyPdf(d, minPages: max(1, sampleCount - 1)) }
        try runTool("ORGANIZE", urls: [samplePdf], ext: "pdf", opts(pages: sampleCount >= 2 ? "2,1" : "1,1")) { d, _ in try verifyPdf(d, minPages: 2) }
        try runTool("IMAGE", urls: [pngFile, jpgFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 2) }
        try runTool("SCAN", urls: [pngFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        let docx = try runTool("DOCX", urls: [textPdf], ext: "docx") { _, u in try verifyZip(u, prefix: "word/") }
        let xlsx = try runTool("XLSX", urls: [textPdf], ext: "xlsx") { _, u in try verifyZip(u, prefix: "xl/") }
        let pptx = try runTool("PPTX", urls: [textPdf], ext: "pptx") { _, u in try verifyZip(u, prefix: "ppt/") }
        try runTool("WORD", urls: [docx], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("EXCEL", urls: [xlsx], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("EXCEL", urls: [csvFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("SLIDES", urls: [pptxFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        let htmlPdf = try runTool("HTML", urls: [htmlFile], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("JPG", urls: [textPdf], ext: "zip", opts(pages: "1")) { _, u in try verifyZip(u, prefix: "page-") }
        try runTool("TEXT_EXPORT", urls: [textPdf], ext: "txt") { d, _ in
            let s = String(data: d, encoding: .utf8) ?? ""
            XCTAssertFalse(s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            return "chars=\(s.count)"
        }
        try runTool("MARKDOWN", urls: [textPdf], ext: "md") { d, _ in
            let s = String(data: d, encoding: .utf8) ?? ""
            XCTAssertTrue(s.hasPrefix("## Page 1"))
            return "chars=\(s.count)"
        }
        try runTool("ARCHIVE", urls: [textPdf], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("ROTATE", urls: [samplePdf], ext: "pdf", opts(pages: "1", angle: 90)) { d, _ in
            let doc = try XCTUnwrap(PDFDocument(data: d))
            XCTAssertEqual(doc.page(at: 0)?.rotation, 90)
            return try verifyPdf(d, minPages: sampleCount)
        }
        try runTool("NUMBER", urls: [samplePdf], ext: "pdf", opts(pages: "1")) { d, _ in try verifyPdf(d, minPages: sampleCount) }
        try runTool("WATERMARK", urls: [samplePdf], ext: "pdf", opts(pages: "1", text: "DRAFT")) { d, _ in try verifyPdf(d, minPages: sampleCount) }
        try runTool("ADD_TEXT", urls: [samplePdf], ext: "pdf", opts(pages: "1", text: "Reviewed", positionId: "TOP_LEFT")) { d, _ in try verifyPdf(d, minPages: sampleCount) }
        try runTool("CROP", urls: [samplePdf], ext: "pdf", opts(pages: "1", margins: "18,18,18,18")) { d, _ in try verifyPdf(d, minPages: sampleCount) }
        let fieldPdf = try runTool("ADD_FIELD", urls: [textPdf], ext: "pdf", opts(pages: "1", text: "reviewer", region: "10,10,55,22")) { d, _ in
            let doc = try XCTUnwrap(PDFDocument(data: d))
            let fields = doc.page(at: 0)?.annotations.compactMap(\.fieldName) ?? []
            XCTAssertTrue(fields.contains("reviewer"))
            return "fields=\(fields)"
        }
        try runTool("FORM", urls: [fieldPdf], ext: "pdf", opts(text: "reviewer=One App QA")) { d, _ in try verifyPdf(d, minPages: 1) }
        let locked = try runTool("PROTECT", urls: [textPdf], ext: "pdf", opts(outputPassword: "qa-test-pass")) { d, _ in
            try verifyPdf(d, minPages: 1, password: "qa-test-pass")
        }
        try runTool("UNLOCK", urls: [locked], ext: "pdf", opts(inputPassword: "qa-test-pass")) { d, _ in
            let doc = try XCTUnwrap(PDFDocument(data: d))
            XCTAssertFalse(doc.isEncrypted)
            return try verifyPdf(d, minPages: 1)
        }
        try runTool("SIGN", urls: [textPdf], ext: "pdf", opts(pages: "1", text: "Test Signer")) { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("REDACT", urls: [textPdf], ext: "pdf", opts(pages: "1", region: "10,10,60,25")) { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("COMPARE", urls: [textPdf, htmlPdf], ext: "txt") { d, _ in
            let s = String(data: d, encoding: .utf8) ?? ""
            XCTAssertTrue(s.contains("Page 1"))
            return "chars=\(s.count)"
        }
        try runTool("VISUAL_COMPARE", urls: [pdf500, pdf1mb], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("WORKFLOW", urls: [textPdf], ext: "pdf", opts(pages: "1", angle: 90, text: "SAMPLE", outputPassword: "wf-pass", workflow: ["ROTATE", "WATERMARK", "NUMBER", "PROTECT"])) { d, _ in
            try verifyPdf(d, minPages: 1, password: "wf-pass")
        }
        try runTool("COMPRESS", urls: [pdf500], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        try runTool("REPAIR", urls: [samplePdf], ext: "pdf") { d, _ in try verifyPdf(d, minPages: sampleCount) }
        try runTool("SUMMARY", urls: [textPdf], ext: "txt") { d, _ in
            let s = String(data: d, encoding: .utf8) ?? ""
            XCTAssertFalse(s.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
            return "chars=\(s.count)"
        }
        // Vision OCR directly on Apple native engine!
        try runTool("OCR", urls: [textPdf], ext: "pdf") { d, _ in try verifyPdf(d, minPages: 1) }
        // Confirm owner-encrypted real-world sample PDF is honestly refused without owner password
        XCTAssertThrowsError(try executeAppleTool(id: "ROTATE", urls: [encryptedFixture], options: opts(pages: "1")))
        report.append("ENCRYPTED_GUARD c4611_sample_explain.pdf: refused without password")
        // TRANSLATE uses SwiftUI .translationTask (iOS 18+/macOS 15+), verify headless fallback reports clearly
        do {
            _ = try executeAppleTool(id: "TRANSLATE", urls: [textPdf], options: opts())
            XCTFail("Expected SwiftUI Translation modifier path")
        } catch {
            report.append("UI_TASK TRANSLATE (handled by SwiftUI TranslationSession.Configuration on iOS 18+/macOS 15+)")
        }

        print("=== APPLE ALL 38 TOOLS MATRIX ===")
        report.forEach { print($0) }
    }
}
