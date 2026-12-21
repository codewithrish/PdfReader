#if os(iOS)
import AVFoundation
import Foundation
import Speech

@MainActor
final class KajuSpeechEngine: ObservableObject {
    @Published var listening = false
    @Published var available = false
    @Published var partialText = ""
    @Published var rmsLevel: Float = 0
    @Published var errorCode: String?

    private var recognizer: SFSpeechRecognizer?
    private let audioEngine = AVAudioEngine()
    private var request: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?

    init() {
        recognizer = SFSpeechRecognizer(locale: Locale(identifier: "en-IN"))
        available = recognizer?.isAvailable ?? false
    }

    func start(localeIdentifier: String, onFinal: @escaping (String) -> Void) {
        stop()
        errorCode = nil
        partialText = ""

        recognizer = SFSpeechRecognizer(locale: Locale(identifier: localeIdentifier))
            ?? SFSpeechRecognizer(locale: Locale(identifier: "en-US"))

        SFSpeechRecognizer.requestAuthorization { [weak self] status in
            Task { @MainActor in
                guard let self else { return }
                guard status == .authorized else {
                    self.errorCode = "permission"
                    self.available = false
                    return
                }
                AVAudioApplication.requestRecordPermission { granted in
                    Task { @MainActor in
                        guard granted else {
                            self.errorCode = "permission"
                            return
                        }
                        self.beginRecording(onFinal: onFinal)
                    }
                }
            }
        }
    }

    private func beginRecording(onFinal: @escaping (String) -> Void) {
        guard let recognizer, recognizer.isAvailable else {
            available = false
            errorCode = "unavailable"
            return
        }
        available = true
        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.record, mode: .measurement, options: .duckOthers)
            try session.setActive(true, options: .notifyOthersOnDeactivation)

            let req = SFSpeechAudioBufferRecognitionRequest()
            req.shouldReportPartialResults = true
            if recognizer.supportsOnDeviceRecognition {
                req.requiresOnDeviceRecognition = true
            }
            request = req

            let input = audioEngine.inputNode
            let format = input.outputFormat(forBus: 0)
            input.removeTap(onBus: 0)
            input.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
                req.append(buffer)
                let level = Self.computeRms(buffer)
                Task { @MainActor in
                    self?.rmsLevel = level
                }
            }
            audioEngine.prepare()
            try audioEngine.start()
            listening = true

            task = recognizer.recognitionTask(with: req) { [weak self] result, error in
                Task { @MainActor in
                    guard let self else { return }
                    if let result {
                        let text = result.bestTranscription.formattedString
                        self.partialText = text
                        if result.isFinal {
                            self.stop()
                            let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
                            if !trimmed.isEmpty { onFinal(trimmed) }
                        }
                    } else if error != nil {
                        self.stop()
                    }
                }
            }
        } catch {
            stop()
            errorCode = "unavailable"
        }
    }

    func stop() {
        if audioEngine.isRunning {
            audioEngine.stop()
            audioEngine.inputNode.removeTap(onBus: 0)
        }
        request?.endAudio()
        request = nil
        task?.cancel()
        task = nil
        listening = false
        rmsLevel = 0
        try? AVAudioSession.sharedInstance().setActive(false, options: .notifyOthersOnDeactivation)
    }

    nonisolated private static func computeRms(_ buffer: AVAudioPCMBuffer) -> Float {
        guard let data = buffer.floatChannelData?[0] else { return 0 }
        let frames = Int(buffer.frameLength)
        guard frames > 0 else { return 0 }
        var sum: Float = 0
        for i in 0..<frames {
            let v = data[i]
            sum += v * v
        }
        let rms = sqrt(sum / Float(frames))
        return min(1, max(0, rms * 14))
    }
}
#endif
