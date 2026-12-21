import CoreGraphics
import CoreText
import Foundation
import ImageIO
import OneAppShared
import PDFKit
import UniformTypeIdentifiers
import Vision
import ZIPFoundation

#if os(iOS)
import UIKit
#else
import AppKit
#endif

enum OfficeIssue: LocalizedError {
    case invalidWord, invalidText, emptyPDF, output, unsupported(String)

    var errorDescription: String? {
        switch self {
        case .invalidWord: "Choose a readable DOCX or ODT file."
        case .invalidText: "The file contains no readable text."
        case .emptyPDF: "No selectable text found. This PDF may be a scan — try Make searchable (OCR)."
        case .output: "Could not create the output file."
        case .unsupported(let message): message
        }
    }
}

func readPdfText(_ pdf: PDFDocument) throws -> [String] {
    let pages = (0..<pdf.pageCount).map { pdf.page(at: $0)?.string?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "" }
    guard pages.contains(where: { !$0.isEmpty }) else { throw OfficeIssue.emptyPDF }
    return pages
}

func makeWordDocument(_ pages: [String]) throws -> Data {
    try packageOfficeParts(OfficeText().wordParts(pages: pages))
}

func makeExcelDocument(_ pages: [String]) throws -> Data {
    try packageOfficeParts(OfficeText().excelParts(pages: pages))
}

func makePowerPointDocument(_ pdf: PDFDocument) throws -> Data {
    guard pdf.pageCount > 0 else { throw OfficeIssue.emptyPDF }
    var images: [Data] = []
    var sizes: [SlideImageSize] = []
    for index in 0..<pdf.pageCount {
        guard let page = pdf.page(at: index),
              let cgImage = renderPDFPageImage(page, maxPixels: 1600),
              let jpeg = encodeJPEG(cgImage, quality: 0.88) else { throw OfficeIssue.output }
        images.append(jpeg)
        sizes.append(SlideImageSize(width: Int32(cgImage.width), height: Int32(cgImage.height)))
    }
    let archive = try Archive(accessMode: .create)
    for part in try OfficeText().powerPointParts(imageSizes: sizes) {
        let data = Data(part.xml.utf8)
        try addArchiveEntry(archive, path: part.path, data: data)
    }
    for (idx, jpeg) in images.enumerated() {
        try addArchiveEntry(archive, path: "ppt/media/page\(idx + 1).jpg", data: jpeg)
    }
    guard let data = archive.data else { throw OfficeIssue.output }
    return data
}

func packageOfficeParts(_ parts: [OfficePart]) throws -> Data {
    let archive = try Archive(accessMode: .create)
    for part in parts {
        try addArchiveEntry(archive, path: part.path, data: Data(part.xml.utf8))
    }
    guard let data = archive.data else { throw OfficeIssue.output }
    return data
}

func addArchiveEntry(_ archive: Archive, path: String, data: Data) throws {
    try archive.addEntry(with: path, type: .file, uncompressedSize: Int64(data.count), compressionMethod: .deflate) { offset, count in
        let start = Int(offset)
        return data.subdata(in: start..<(start + count))
    }
}

func readWordDocument(_ source: URL) throws -> String {
    let office = OfficeText()
    let archive = try Archive(url: source, accessMode: .read)
    if let odf = archive["content.xml"], archive["META-INF/manifest.xml"] != nil {
        return try readOpenDocument(archive: archive, entry: odf, office: office)
    }
    guard let entry = archive[office.documentPart] else {
        throw OfficeIssue.unsupported("Legacy .doc files aren't supported on Apple devices. Use .docx or .odt.")
    }
    let xml = try extractEntry(archive, entry: entry, maxBytes: Int(office.maximumExpandedPartBytes))
    return try office.requireText(text: parseWordXML(xml, office: office))
}

func readSpreadsheetDocument(_ source: URL) throws -> String {
    let office = OfficeText()
    let ext = source.pathExtension.lowercased()
    if ext == "csv" || ext == "tsv" {
        let raw = try String(contentsOf: source, encoding: .utf8).replacingOccurrences(of: "\u{FEFF}", with: "")
        return try office.requireText(text: office.csvToText(text: raw, delimiter: ext == "tsv" ? 9 : 44))
    }
    let archive = try Archive(url: source, accessMode: .read)
    if let odf = archive["content.xml"], archive["META-INF/manifest.xml"] != nil {
        return try readOpenDocument(archive: archive, entry: odf, office: office)
    }
    guard let wbEntry = archive["xl/workbook.xml"] else {
        throw OfficeIssue.unsupported("Legacy .xls files aren't supported on Apple devices. Use .xlsx, .ods, or .csv.")
    }
    var sharedStrings: [String] = []
    if let ssEntry = archive["xl/sharedStrings.xml"] {
        let ssData = try extractEntry(archive, entry: ssEntry, maxBytes: Int(office.maximumExpandedPartBytes))
        let ssReader = SharedStringsReader()
        let parser = XMLParser(data: ssData)
        parser.shouldProcessNamespaces = true
        parser.shouldResolveExternalEntities = false
        parser.delegate = ssReader
        _ = parser.parse()
        sharedStrings = ssReader.strings
    }
    let rels = try readRels(archive: archive, path: "xl/workbook.xml", office: office)
    let wbData = try extractEntry(archive, entry: wbEntry, maxBytes: Int(office.maximumExpandedPartBytes))
    let wbReader = WorkbookSheetsReader()
    let wbParser = XMLParser(data: wbData)
    wbParser.shouldProcessNamespaces = true
    wbParser.shouldResolveExternalEntities = false
    wbParser.delegate = wbReader
    _ = wbParser.parse()
    var output = ""
    for (name, rId) in wbReader.sheets {
        guard let target = rels[rId] else { continue }
        let path = try office.resolveArchivePart(directory: "xl", target: target)
        guard let sheetEntry = archive[path] else { continue }
        output += "\(name)\n"
        let sheetData = try extractEntry(archive, entry: sheetEntry, maxBytes: Int(office.maximumExpandedPartBytes))
        let sr = WorksheetReader(sharedStrings: sharedStrings, office: office)
        let sp = XMLParser(data: sheetData)
        sp.shouldProcessNamespaces = true
        sp.shouldResolveExternalEntities = false
        sp.delegate = sr
        _ = sp.parse()
        output += sr.output + "\n"
    }
    return try office.requireText(text: output)
}

func readSlidesDocument(_ source: URL) throws -> String {
    let office = OfficeText()
    let archive = try Archive(url: source, accessMode: .read)
    if let odf = archive["content.xml"], archive["META-INF/manifest.xml"] != nil {
        return try readOpenDocument(archive: archive, entry: odf, office: office)
    }
    guard let presEntry = archive["ppt/presentation.xml"] else {
        throw OfficeIssue.unsupported("Legacy .ppt files aren't supported on Apple devices. Use .pptx or .odp.")
    }
    let rels = try readRels(archive: archive, path: "ppt/presentation.xml", office: office)
    let presData = try extractEntry(archive, entry: presEntry, maxBytes: Int(office.maximumExpandedPartBytes))
    let presReader = SlideOrderReader()
    let pp = XMLParser(data: presData)
    pp.shouldProcessNamespaces = true
    pp.shouldResolveExternalEntities = false
    pp.delegate = presReader
    _ = pp.parse()
    var parts: [String] = []
    for (idx, rId) in presReader.relIds.enumerated() {
        guard let target = rels[rId] else { continue }
        let path = try office.resolveArchivePart(directory: "ppt", target: target)
        guard let entry = archive[path] else { continue }
        let xml = try extractEntry(archive, entry: entry, maxBytes: Int(office.maximumExpandedPartBytes))
        let text = try parseWordXML(xml, office: office)
        if !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            parts.append("Slide \(idx + 1)\n\n\(text)")
        }
    }
    return try office.requireText(text: parts.joined(separator: "\n\n"))
}

func readEpubDocument(_ source: URL) throws -> String {
    let office = OfficeText()
    let archive = try Archive(url: source, accessMode: .read)
    guard let container = archive["META-INF/container.xml"] else { throw OfficeIssue.invalidWord }
    let cData = try extractEntry(archive, entry: container, maxBytes: 4 * 1024 * 1024)
    let cReader = EpubContainerReader()
    let cp = XMLParser(data: cData); cp.shouldProcessNamespaces = true; cp.shouldResolveExternalEntities = false; cp.delegate = cReader; _ = cp.parse()
    guard let opfPath = cReader.fullPath, let opfEntry = archive[opfPath] else { throw OfficeIssue.invalidWord }
    let dir = (opfPath as NSString).deletingLastPathComponent
    let opfData = try extractEntry(archive, entry: opfEntry, maxBytes: 8 * 1024 * 1024)
    let opfReader = EpubPackageReader()
    let op = XMLParser(data: opfData); op.shouldProcessNamespaces = true; op.shouldResolveExternalEntities = false; op.delegate = opfReader; _ = op.parse()
    var chapters: [String] = []
    for idref in opfReader.spine {
        guard let href = opfReader.manifest[idref] else { continue }
        let clean = href.components(separatedBy: "#").first?.removingPercentEncoding ?? href
        let path = try office.resolveArchivePart(directory: dir, target: clean)
        guard let entry = archive[path] else { continue }
        let htmlData = try extractEntry(archive, entry: entry, maxBytes: 4 * 1024 * 1024)
        if let html = String(data: htmlData, encoding: .utf8) {
            chapters.append(office.stripHtmlToText(html: html))
        }
    }
    return try office.requireText(text: chapters.joined(separator: "\n\n"))
}

func listArchiveEntries(_ source: URL) throws -> String {
    let archive = try Archive(url: source, accessMode: .read)
    return archive.prefix(500).map { "\($0.path) (\($0.uncompressedSize) B)" }.joined(separator: "\n")
}

func makeTextPdf(_ contents: String, landscape: Bool = false) throws -> Data {
    guard !contents.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { throw OfficeIssue.invalidText }
    var bounds = landscape ? CGRect(x: 0, y: 0, width: 842, height: 595) : CGRect(x: 0, y: 0, width: 595, height: 842)
    let bytes = NSMutableData()
    guard let sink = CGDataConsumer(data: bytes as CFMutableData),
          let context = CGContext(consumer: sink, mediaBox: &bounds, nil) else { throw OfficeIssue.output }
    let font = CTFontCreateWithName((landscape ? "Courier" : "Helvetica") as CFString, landscape ? 10.5 : 12, nil)
    let fontKey = NSAttributedString.Key(kCTFontAttributeName as String)
    let ligatureKey = NSAttributedString.Key(kCTLigatureAttributeName as String)
    let text = NSAttributedString(string: contents, attributes: [fontKey: font, ligatureKey: 0])
    let typesetter = CTFramesetterCreateWithAttributedString(text as CFAttributedString)
    let area = CGPath(rect: bounds.insetBy(dx: 42, dy: 42), transform: nil)
    var index = 0
    while index < text.length {
        let frame = CTFramesetterCreateFrame(typesetter, CFRange(location: index, length: 0), area, nil)
        let range = CTFrameGetVisibleStringRange(frame)
        guard range.length > 0 else { throw OfficeIssue.output }
        context.beginPDFPage(nil)
        context.textMatrix = .identity
        CTFrameDraw(frame, context)
        context.endPDFPage()
        index = range.location + range.length
    }
    context.closePDF()
    return bytes as Data
}

func renderPDFPageImage(_ page: PDFPage, maxPixels: CGFloat = 1800) -> CGImage? {
    let box = page.bounds(for: .cropBox)
    guard box.width > 0, box.height > 0 else { return nil }
    let scale = min(2.0, maxPixels / max(box.width, box.height))
    let w = max(1, Int(ceil(box.width * scale)))
    let h = max(1, Int(ceil(box.height * scale)))
    guard let space = CGColorSpace(name: CGColorSpace.sRGB),
          let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return nil }
    ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
    ctx.fill(CGRect(x: 0, y: 0, width: w, height: h))
    ctx.scaleBy(x: scale, y: scale)
    page.draw(with: .cropBox, to: ctx)
    return ctx.makeImage()
}

func encodeJPEG(_ image: CGImage, quality: Double = 0.90) -> Data? {
    let data = NSMutableData()
    guard let dest = CGImageDestinationCreateWithData(data, UTType.jpeg.identifier as CFString, 1, nil) else { return nil }
    CGImageDestinationAddImage(dest, image, [kCGImageDestinationLossyCompressionQuality: quality] as CFDictionary)
    return CGImageDestinationFinalize(dest) ? (data as Data) : nil
}

func encodePNG(_ image: CGImage) -> Data? {
    let data = NSMutableData()
    guard let dest = CGImageDestinationCreateWithData(data, UTType.png.identifier as CFString, 1, nil) else { return nil }
    CGImageDestinationAddImage(dest, image, nil)
    return CGImageDestinationFinalize(dest) ? (data as Data) : nil
}

func makeImagesPdf(urls: [URL]) throws -> Data {
    let out = PDFDocument()
    for url in urls {
        let access = url.startAccessingSecurityScopedResource()
        defer { if access { url.stopAccessingSecurityScopedResource() } }
        let data = try Data(contentsOf: url)
        guard let src = CGImageSourceCreateWithData(data as CFData, nil),
              let cg = CGImageSourceCreateImageAtIndex(src, 0, nil) else { throw OfficeIssue.invalidWord }
        let page = makeImagePage(cg, margin: 24)
        out.insert(page, at: out.pageCount)
    }
    guard out.pageCount > 0, let bytes = out.dataRepresentation() else { throw OfficeIssue.output }
    return bytes
}

func makeImagePage(_ image: CGImage, pageSize: CGSize? = nil, margin: CGFloat = 0) -> PDFPage {
    let landscape = image.width > image.height
    let target = pageSize ?? (landscape ? CGSize(width: 842, height: 595) : CGSize(width: 595, height: 842))
    let rect = CGRect(origin: .zero, size: target)
    let scale = min((target.width - 2 * margin) / CGFloat(image.width), (target.height - 2 * margin) / CGFloat(image.height))
    let dw = CGFloat(image.width) * scale
    let dh = CGFloat(image.height) * scale
    let drawRect = CGRect(x: (target.width - dw) / 2, y: (target.height - dh) / 2, width: dw, height: dh)
    let buf = NSMutableData()
    var mediaBox = rect
    if let consumer = CGDataConsumer(data: buf as CFMutableData), let ctx = CGContext(consumer: consumer, mediaBox: &mediaBox, nil) {
        ctx.beginPDFPage(nil)
        ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
        ctx.fill(rect)
        ctx.draw(image, in: drawRect)
        ctx.endPDFPage()
        ctx.closePDF()
        if let doc = PDFDocument(data: buf as Data), let page = doc.page(at: 0) {
            return page
        }
    }
    return PDFPage()
}

/// Real on-device OCR using Apple Vision framework, adding an invisible selectable text layer.
func makeSearchablePdf(_ source: PDFDocument, requireText: Bool = true) throws -> Data {
    var mediaBox = CGRect(x: 0, y: 0, width: 595, height: 842)
    let out = NSMutableData()
    guard let sink = CGDataConsumer(data: out as CFMutableData),
          let ctx = CGContext(consumer: sink, mediaBox: &mediaBox, nil) else { throw OfficeIssue.output }
    var recognizedAny = false
    for i in 0..<source.pageCount {
        try Task.checkCancellation()
        guard let page = source.page(at: i) else { continue }
        var pageBox = page.bounds(for: .cropBox)
        ctx.beginPage(mediaBox: &pageBox)
        page.draw(with: .cropBox, to: ctx)
        if let existing = page.string, !existing.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty {
            recognizedAny = true
            ctx.endPage()
            continue
        }
        guard let cg = renderPDFPageImage(page, maxPixels: 2000) else { ctx.endPage(); continue }
        let request = VNRecognizeTextRequest()
        request.recognitionLevel = .accurate
        request.usesLanguageCorrection = true
        if let supported = try? request.supportedRecognitionLanguages() {
            let preferred = supported.filter { $0 == "en-US" || $0.hasPrefix("hi-") || $0 == "hi" }
            if !preferred.isEmpty { request.recognitionLanguages = preferred }
        }
        let handler = VNImageRequestHandler(cgImage: cg, options: [:])
        try handler.perform([request])
        if let observations = request.results {
            ctx.setTextDrawingMode(.invisible)
            for obs in observations {
                guard let candidate = obs.topCandidates(1).first else { continue }
                let bb = obs.boundingBox
                let x = bb.origin.x * pageBox.width
                let y = bb.origin.y * pageBox.height
                let fontSize = max(6, bb.height * pageBox.height * 0.85)
                let font = CTFontCreateWithName("Helvetica" as CFString, fontSize, nil)
                let line = CTLineCreateWithAttributedString(NSAttributedString(string: candidate.string, attributes: [
                    NSAttributedString.Key(kCTFontAttributeName as String): font,
                ]))
                ctx.textPosition = CGPoint(x: x, y: y)
                CTLineDraw(line, ctx)
                recognizedAny = true
            }
            ctx.setTextDrawingMode(.fill)
        }
        ctx.endPage()
    }
    ctx.closePDF()
    guard recognizedAny || !requireText else { throw OfficeIssue.unsupported("No recognizable text found in this PDF.") }
    return out as Data
}

func makeRedactedPdf(_ source: PDFDocument, pages: Set<Int>, region: PercentRegion) throws -> Data {
    let out = PDFDocument()
    for i in 0..<source.pageCount {
        guard let page = source.page(at: i), let cg = renderPDFPageImage(page, maxPixels: 1800) else { continue }
        let w = cg.width, h = cg.height
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let ctx = CGContext(data: nil, width: w, height: h, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { continue }
        ctx.draw(cg, in: CGRect(x: 0, y: 0, width: w, height: h))
        if pages.contains(i) {
            ctx.setFillColor(CGColor(red: 0, green: 0, blue: 0, alpha: 1))
            let rx = CGFloat(w) * CGFloat(region.left / 100.0)
            let ryTop = CGFloat(h) * CGFloat(region.top / 100.0)
            let rw = CGFloat(w) * CGFloat((region.right - region.left) / 100.0)
            let rh = CGFloat(h) * CGFloat((region.bottom - region.top) / 100.0)
            ctx.fill(CGRect(x: rx, y: CGFloat(h) - ryTop - rh, width: rw, height: rh))
        }
        guard let stamped = ctx.makeImage() else { continue }
        out.insert(makeImagePage(stamped, pageSize: page.bounds(for: .cropBox).size, margin: 0), at: out.pageCount)
    }
    guard out.pageCount > 0, let bytes = out.dataRepresentation() else { throw OfficeIssue.output }
    return bytes
}

func makeVisualComparisonPdf(first: PDFDocument, second: PDFDocument) throws -> Data {
    let count = max(first.pageCount, second.pageCount)
    let out = PDFDocument()
    let frameSize = CGSize(width: 720, height: 960)
    for i in 0..<count {
        guard let left = renderComparisonFrame(first, index: i, size: frameSize),
              let right = renderComparisonFrame(second, index: i, size: frameSize) else { continue }
        let combinedW = 1500, combinedH = 1040
        guard let space = CGColorSpace(name: CGColorSpace.sRGB),
              let ctx = CGContext(data: nil, width: combinedW, height: combinedH, bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { continue }
        ctx.setFillColor(CGColor(red: 0.94, green: 0.95, blue: 0.96, alpha: 1))
        ctx.fill(CGRect(x: 0, y: 0, width: combinedW, height: combinedH))
        ctx.draw(left, in: CGRect(x: 20, y: 24, width: 720, height: 960))
        ctx.draw(right, in: CGRect(x: 760, y: 24, width: 720, height: 960))
        ctx.setFillColor(CGColor(red: 1, green: 0.35, blue: 0.25, alpha: 0.35))
        if let lData = left.dataProvider?.data, let rData = right.dataProvider?.data,
           let lPtr = CFDataGetBytePtr(lData), let rPtr = CFDataGetBytePtr(rData) {
            let bpr = left.bytesPerRow
            let step = 24
            for y in stride(from: 0, to: 960, by: step) {
                for x in stride(from: 0, to: 720, by: step) {
                    var changes = 0
                    for dy in stride(from: 0, to: min(step, 960 - y), by: 4) {
                        for dx in stride(from: 0, to: min(step, 720 - x), by: 4) {
                            let off = (y + dy) * bpr + (x + dx) * 4
                            let diff = abs(Int(lPtr[off]) - Int(rPtr[off])) + abs(Int(lPtr[off+1]) - Int(rPtr[off+1])) + abs(Int(lPtr[off+2]) - Int(rPtr[off+2]))
                            if diff > 65 { changes += 1 }
                        }
                    }
                    if changes >= 2 {
                        ctx.fill(CGRect(x: 760 + x, y: 24 + (960 - y - step), width: step, height: step))
                    }
                }
            }
        }
        guard let merged = ctx.makeImage() else { continue }
        out.insert(makeImagePage(merged, pageSize: CGSize(width: 900, height: 624), margin: 0), at: out.pageCount)
    }
    guard out.pageCount > 0, let bytes = out.dataRepresentation() else { throw OfficeIssue.output }
    return bytes
}

private func renderComparisonFrame(_ doc: PDFDocument, index: Int, size: CGSize) -> CGImage? {
    guard let space = CGColorSpace(name: CGColorSpace.sRGB),
          let ctx = CGContext(data: nil, width: Int(size.width), height: Int(size.height), bitsPerComponent: 8, bytesPerRow: 0, space: space, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue) else { return nil }
    ctx.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
    ctx.fill(CGRect(origin: .zero, size: size))
    if index < doc.pageCount, let page = doc.page(at: index), let cg = renderPDFPageImage(page, maxPixels: 960) {
        let scale = min(size.width / CGFloat(cg.width), size.height / CGFloat(cg.height))
        let w = CGFloat(cg.width) * scale, h = CGFloat(cg.height) * scale
        ctx.draw(cg, in: CGRect(x: (size.width - w) / 2, y: (size.height - h) / 2, width: w, height: h))
    }
    return ctx.makeImage()
}

// ---- XML Helpers ----

private func extractEntry(_ archive: Archive, entry: Entry, maxBytes: Int) throws -> Data {
    guard entry.uncompressedSize <= UInt64(maxBytes) else { throw OfficeIssue.invalidWord }
    var data = Data()
    _ = try archive.extract(entry) { chunk in
        guard data.count + chunk.count <= maxBytes else { throw OfficeIssue.invalidWord }
        data.append(chunk)
    }
    return data
}

private func parseWordXML(_ data: Data, office: OfficeText) throws -> String {
    guard let sourceXML = String(data: data, encoding: .utf8),
          sourceXML.range(of: "<!DOCTYPE", options: .caseInsensitive) == nil else { throw OfficeIssue.invalidWord }
    let reader = WordTextReader()
    let parser = XMLParser(data: data)
    parser.shouldProcessNamespaces = true
    parser.shouldResolveExternalEntities = false
    parser.delegate = reader
    guard parser.parse() else { throw OfficeIssue.invalidWord }
    return reader.text
}

private func readOpenDocument(archive: Archive, entry: Entry, office: OfficeText) throws -> String {
    let data = try extractEntry(archive, entry: entry, maxBytes: Int(office.maximumExpandedPartBytes))
    let reader = OdfTextReader()
    let parser = XMLParser(data: data)
    parser.shouldProcessNamespaces = true
    parser.shouldResolveExternalEntities = false
    parser.delegate = reader
    guard parser.parse() else { throw OfficeIssue.invalidWord }
    return try office.requireText(text: reader.text)
}

private func readRels(archive: Archive, path: String, office: OfficeText) throws -> [String: String] {
    let dir = (path as NSString).deletingLastPathComponent
    let file = (path as NSString).lastPathComponent
    guard let entry = archive["\(dir)/_rels/\(file).rels"] else { return [:] }
    let data = try extractEntry(archive, entry: entry, maxBytes: 4 * 1024 * 1024)
    let reader = RelsReader()
    let parser = XMLParser(data: data)
    parser.shouldProcessNamespaces = true
    parser.shouldResolveExternalEntities = false
    parser.delegate = reader
    _ = parser.parse()
    return reader.map
}

private final class WordTextReader: NSObject, XMLParserDelegate {
    private var readingText = false
    var text = ""
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        switch element {
        case "t": readingText = true
        case "tab": text.append("\t")
        case "br", "cr": text.append("\n")
        default: break
        }
    }
    func parser(_ parser: XMLParser, foundCharacters string: String) { if readingText { text.append(string) } }
    func parser(_ parser: XMLParser, didEndElement element: String, namespaceURI: String?, qualifiedName: String?) {
        if element == "t" { readingText = false }
        if element == "p" { text.append("\n") }
    }
}

private final class OdfTextReader: NSObject, XMLParserDelegate {
    private var depth = 0
    private var paraDepth = -1
    var text = ""
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        depth += 1
        if (element == "p" || element == "h") && paraDepth == -1 { paraDepth = depth }
        else if element == "tab" && paraDepth >= 0 { text.append("\t") }
        else if element == "line-break" && paraDepth >= 0 { text.append("\n") }
    }
    func parser(_ parser: XMLParser, foundCharacters string: String) { if paraDepth >= 0 { text.append(string) } }
    func parser(_ parser: XMLParser, didEndElement element: String, namespaceURI: String?, qualifiedName: String?) {
        if depth == paraDepth { text.append("\n"); paraDepth = -1 }
        depth -= 1
    }
}

private final class RelsReader: NSObject, XMLParserDelegate {
    var map: [String: String] = [:]
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "Relationship", attributes["TargetMode"] != "External",
           let id = attributes["Id"], let target = attributes["Target"] { map[id] = target }
    }
}

private final class SharedStringsReader: NSObject, XMLParserDelegate {
    var strings: [String] = []
    private var inSi = false; private var inT = false; private var buf = ""
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "si" { inSi = true; buf = "" } else if element == "t" && inSi { inT = true }
    }
    func parser(_ parser: XMLParser, foundCharacters string: String) { if inT { buf.append(string) } }
    func parser(_ parser: XMLParser, didEndElement element: String, namespaceURI: String?, qualifiedName: String?) {
        if element == "t" { inT = false } else if element == "si" { strings.append(buf); inSi = false }
    }
}

private final class WorkbookSheetsReader: NSObject, XMLParserDelegate {
    var sheets: [(String, String)] = []
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "sheet", let name = attributes["name"] {
            let rId = attributes.first(where: { $0.key == "r:id" || $0.key == "id" })?.value ?? ""
            if !rId.isEmpty { sheets.append((name, rId)) }
        }
    }
}

private final class WorksheetReader: NSObject, XMLParserDelegate {
    let sharedStrings: [String]; let office: OfficeText
    var output = ""; private var prevCol = 0; private var cellType = ""; private var cellRef = ""; private var reading = false; private var buf = ""
    init(sharedStrings: [String], office: OfficeText) { self.sharedStrings = sharedStrings; self.office = office }
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "row" { prevCol = 0 }
        else if element == "c" { cellType = attributes["t"] ?? ""; cellRef = attributes["r"] ?? ""; buf = "" }
        else if element == "v" || element == "t" { reading = true }
    }
    func parser(_ parser: XMLParser, foundCharacters string: String) { if reading { buf.append(string) } }
    func parser(_ parser: XMLParser, didEndElement element: String, namespaceURI: String?, qualifiedName: String?) {
        if element == "v" || element == "t" { reading = false }
        else if element == "c" {
            let col = Int(office.excelColumnIndex(reference: cellRef))
            let actual = col > prevCol ? col : prevCol + 1
            let val: String = switch cellType {
            case "s": Int(buf).flatMap { $0 < sharedStrings.count ? sharedStrings[$0] : nil } ?? ""
            case "b": buf == "1" ? "TRUE" : "FALSE"
            default: buf
            }
            if actual - prevCol > 1 || actual > 50 { output += "  \(cellRef): " }
            else if prevCol > 0 { output += "  |  " }
            output += val.replacingOccurrences(of: "\n", with: " ")
            prevCol = actual
        } else if element == "row" { output += "\n" }
    }
}

private final class SlideOrderReader: NSObject, XMLParserDelegate {
    var relIds: [String] = []
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "sldId", let rId = attributes.first(where: { $0.key == "r:id" || $0.key == "id" })?.value {
            relIds.append(rId)
        }
    }
}

private final class EpubContainerReader: NSObject, XMLParserDelegate {
    var fullPath: String?
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "rootfile", fullPath == nil { fullPath = attributes["full-path"] }
    }
}

private final class EpubPackageReader: NSObject, XMLParserDelegate {
    var manifest: [String: String] = [:]
    var spine: [String] = []
    func parser(_ parser: XMLParser, didStartElement element: String, namespaceURI: String?, qualifiedName: String?, attributes: [String: String]) {
        if element == "item", let id = attributes["id"], let href = attributes["href"],
           let mime = attributes["media-type"], ["application/xhtml+xml", "text/html"].contains(mime) {
            manifest[id] = href
        } else if element == "itemref", let idref = attributes["idref"] {
            spine.append(idref)
        }
    }
}
