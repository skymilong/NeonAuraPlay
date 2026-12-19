import Foundation
import AVFoundation
import Speech
import NeonAuraCore

@MainActor final class IOSVoiceEngine: NSObject, VoiceEngine, AVSpeechSynthesizerDelegate {
    var onTranscript: ((String, Bool) -> Void)?
    var onState: ((VoiceAgentState) -> Void)?
    private var state = VoiceAgentState() { didSet { onState?(state) } }
    private let audio = AVAudioEngine()
    private let synthesizer = AVSpeechSynthesizer()
    private let recognizer = SFSpeechRecognizer(locale: Locale(identifier: "zh-CN"))
    private var recognition: SFSpeechAudioBufferRecognitionRequest?
    private var task: SFSpeechRecognitionTask?
    private var tapInstalled = false
    private var generation = UUID()
    private var lastPartial = ""
    override init() { super.init(); synthesizer.delegate = self }
    func startListening() async throws {
        interrupt(); stopListening()
        let status = await withCheckedContinuation { continuation in SFSpeechRecognizer.requestAuthorization { continuation.resume(returning: $0) } }
        guard status == .authorized else { throw NeonError.unavailable("请在设置中允许语音识别") }
        let allowed = await withCheckedContinuation { continuation in AVAudioSession.sharedInstance().requestRecordPermission { continuation.resume(returning: $0) } }
        guard allowed, let recognizer, recognizer.isAvailable else { throw NeonError.unavailable("麦克风或语音识别不可用") }
        #if compiler(>=6.2)
        let bluetoothOption: AVAudioSession.CategoryOptions = .allowBluetoothHFP
        #else
        let bluetoothOption: AVAudioSession.CategoryOptions = .allowBluetooth
        #endif
        let session = AVAudioSession.sharedInstance(); try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, bluetoothOption, .duckOthers]); try session.setActive(true)
        let id = UUID(); generation = id; let request = SFSpeechAudioBufferRecognitionRequest(); request.shouldReportPartialResults = true; recognition = request
        let input = audio.inputNode, format = input.outputFormat(forBus: 0)
        guard format.sampleRate > 0, format.channelCount > 0 else { throw NeonError.unavailable("麦克风音频格式不可用") }
        input.installTap(onBus: 0, bufferSize: 1024, format: format) { [weak self] buffer, _ in
            request.append(buffer)
            if let channel = buffer.floatChannelData?[0] {
                let count = Int(buffer.frameLength)
                if count > 0 {
                    var sum: Float = 0
                    for i in 0..<count { let s = channel[i]; sum += s * s }
                    let rms = min(1, sqrt(sum / Float(count)) * 5)
                    Task { @MainActor in
                        guard let self, self.generation == id else { return }
                        self.state.rmsLevel = rms
                    }
                }
            }
        }; tapInstalled = true
        audio.prepare(); do { try audio.start() } catch { stopListening(); throw error }
        state.isListening = true; state.transcript = ""; state.error = nil; state.rmsLevel = 0; lastPartial = ""
        task = recognizer.recognitionTask(with: request) { [weak self] result, error in
            let text = result?.bestTranscription.formattedString, final = result?.isFinal ?? false, failure = error?.localizedDescription
            Task { @MainActor in
                guard let self, self.generation == id else { return }
                if let text {
                    self.state.transcript = text
                    if text != self.lastPartial || final { self.lastPartial = text; self.onTranscript?(text, final) }
                    if final { self.stopListening() }
                }
                if let failure { self.state.error = failure; self.stopListening() }
            }
        }
    }
    func stopListening() {
        generation = UUID(); task?.cancel(); task = nil; recognition?.endAudio(); recognition = nil
        audio.stop(); if tapInstalled { audio.inputNode.removeTap(onBus: 0); tapInstalled = false }; state.isListening = false; state.rmsLevel = 0
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetoothA2DP])
    }
    func speak(_ text: String) {
        guard !text.trimmed.isEmpty else { return }; stopListening(); synthesizer.stopSpeaking(at: .immediate)
        try? AVAudioSession.sharedInstance().setCategory(.playback, mode: .spokenAudio, options: [.duckOthers]); try? AVAudioSession.sharedInstance().setActive(true)
        let utterance = AVSpeechUtterance(string: text); utterance.voice = AVSpeechSynthesisVoice(language: "zh-CN"); utterance.rate = AVSpeechUtteranceDefaultSpeechRate; state.isSpeaking = true; synthesizer.speak(utterance)
    }
    /// Foreground tap-to-interrupt immediately stops TTS; startListening performs barge-in recording.
    func interrupt() { synthesizer.stopSpeaking(at: .immediate); state.isSpeaking = false }
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didFinish utterance: AVSpeechUtterance) { Task { @MainActor in state.isSpeaking = false; try? AVAudioSession.sharedInstance().setCategory(.playback) } }
    nonisolated func speechSynthesizer(_ synthesizer: AVSpeechSynthesizer, didCancel utterance: AVSpeechUtterance) { Task { @MainActor in state.isSpeaking = false } }
}
