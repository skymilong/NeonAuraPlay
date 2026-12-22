import Foundation
import SwiftUI
import AVFoundation
import AVKit
import MediaPlayer
import MediaToolbox
import Combine
import NeonAuraCore
#if canImport(KSPlayer)
import KSPlayer
#endif

private final class ChannelTapContext {
    let lock = NSLock()
    var mode: VocalChannelMode = .STEREO
    var format = AudioStreamBasicDescription()
    func set(_ mode: VocalChannelMode) { lock.lock(); self.mode = mode; lock.unlock() }
    func process(_ list: UnsafeMutablePointer<AudioBufferList>, frames: Int) {
        lock.lock(); let mode = self.mode, format = self.format; lock.unlock()
        guard mode != .STEREO, format.mChannelsPerFrame == 2, format.mFormatID == kAudioFormatLinearPCM else { return }
        let buffers = UnsafeMutableAudioBufferListPointer(list), planar = format.mFormatFlags & kAudioFormatFlagIsNonInterleaved != 0
        let source = mode == .LEFT_ONLY ? 0 : 1
        if format.mFormatFlags & kAudioFormatFlagIsFloat != 0 && format.mBitsPerChannel == 32 {
            if planar, buffers.count >= 2, let a = buffers[0].mData?.assumingMemoryBound(to: Float.self), let b = buffers[1].mData?.assumingMemoryBound(to: Float.self) {
                for i in 0..<frames { let sample = source == 0 ? a[i] : b[i]; a[i] = sample; b[i] = sample }
            } else if let data = buffers.first?.mData?.assumingMemoryBound(to: Float.self) { for i in 0..<frames { let sample = data[i * 2 + source]; data[i * 2] = sample; data[i * 2 + 1] = sample } }
        } else if format.mBitsPerChannel == 16 {
            if planar, buffers.count >= 2, let a = buffers[0].mData?.assumingMemoryBound(to: Int16.self), let b = buffers[1].mData?.assumingMemoryBound(to: Int16.self) { for i in 0..<frames { let sample = source == 0 ? a[i] : b[i]; a[i] = sample; b[i] = sample } }
            else if let data = buffers.first?.mData?.assumingMemoryBound(to: Int16.self) { for i in 0..<frames { let sample = data[i * 2 + source]; data[i * 2] = sample; data[i * 2 + 1] = sample } }
        }
    }
}
private func makeAudioTap(context: ChannelTapContext) -> MTAudioProcessingTap? {
    let retained = Unmanaged.passRetained(context).toOpaque()
    var callbacks = MTAudioProcessingTapCallbacks(version: kMTAudioProcessingTapCallbacksVersion_0, clientInfo: retained, init: { _, client, storage in storage.pointee = client }, finalize: { tap in Unmanaged<ChannelTapContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).release() }, prepare: { tap, _, format in
        let context = Unmanaged<ChannelTapContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue()
        context.lock.lock(); context.format = format.pointee; context.lock.unlock()
    }, unprepare: { _ in }, process: { tap, frames, _, list, outputFrames, flags in
        let status = MTAudioProcessingTapGetSourceAudio(tap, frames, list, flags, nil, outputFrames)
        if status == noErr { Unmanaged<ChannelTapContext>.fromOpaque(MTAudioProcessingTapGetStorage(tap)).takeUnretainedValue().process(list, frames: Int(outputFrames.pointee)) }
    })
    #if compiler(>=6.2)
    var tap: MTAudioProcessingTap?
    guard MTAudioProcessingTapCreate(kCFAllocatorDefault, &callbacks, kMTAudioProcessingTapCreationFlag_PreEffects, &tap) == noErr else { Unmanaged<ChannelTapContext>.fromOpaque(retained).release(); return nil }
    return tap
    #else
    var unmanagedTap: Unmanaged<MTAudioProcessingTap>?
    guard MTAudioProcessingTapCreate(kCFAllocatorDefault, &callbacks, kMTAudioProcessingTapCreationFlag_PreEffects, &unmanagedTap) == noErr else { Unmanaged<ChannelTapContext>.fromOpaque(retained).release(); return nil }
    return unmanagedTap?.takeRetainedValue()
    #endif
}

@MainActor final class IOSMediaPlayerEngine: NSObject, ObservableObject, MediaPlayerEngine {
    @Published private(set) var state = PlayerUiState()
    var statePublisher: AnyPublisher<PlayerUiState, Never> { $state.eraseToAnyPublisher() }
    var onEnded: (() -> Void)?, onNext: (() -> Void)?, onPrevious: (() -> Void)?
    let avPlayer = AVPlayer()
    let surface = PlayerSurfaceUIView()
    private var pip: AVPictureInPictureController?
    private var tapContext = ChannelTapContext()
    private var observations: [NSObjectProtocol] = []
    private var itemObservation: NSKeyValueObservation?
    private var ticker: Timer?
    private var request: MediaPlaybackRequest?
    private var commandTargets: [(MPRemoteCommand, Any)] = []
    private var loadID = UUID()
    private var artworkTask: Task<Void, Never>?
    private var lastMetadataKey: String = ""
    private var lastMetadataSecond: Int64 = -1
    private var audioOptions: [AVMediaSelectionOption] = [], subtitleOptions: [AVMediaSelectionOption] = []
    private var audioGroup: AVMediaSelectionGroup?, subtitleGroup: AVMediaSelectionGroup?
    private var failedPrimary = false
    private var hasPausedSnapshot = false
    #if canImport(KSPlayer)
    private var ksPlayer: KSMEPlayer?
    private var ksOptions: KSOptions?
    #endif
    override init() {
        super.init()
        surface.playerLayer.player = avPlayer
        pip = AVPictureInPictureController(playerLayer: surface.playerLayer)
        pip?.canStartPictureInPictureAutomaticallyFromInline = true
        observations.append(NotificationCenter.default.addObserver(forName: AVAudioSession.routeChangeNotification, object: nil, queue: .main) { [weak self] notification in
            let reason = notification.userInfo?[AVAudioSessionRouteChangeReasonKey] as? UInt
            if reason == AVAudioSession.RouteChangeReason.oldDeviceUnavailable.rawValue { Task { @MainActor in self?.pause() } }
        })
        observations.append(NotificationCenter.default.addObserver(forName: AVAudioSession.interruptionNotification, object: nil, queue: .main) { [weak self] notification in
            let type = notification.userInfo?[AVAudioSessionInterruptionTypeKey] as? UInt
            if type == AVAudioSession.InterruptionType.began.rawValue { Task { @MainActor in self?.pause() } }
        })
        observations.append(NotificationCenter.default.addObserver(forName: .AVPlayerItemDidPlayToEndTime, object: nil, queue: .main) { [weak self] notification in
            Task { @MainActor in guard let self, notification.object as? AVPlayerItem === self.avPlayer.currentItem, !self.usingKS else { return }; self.state.isPlaying = false; self.onEnded?() }
        })
        configureCommands()
        ticker = Timer.scheduledTimer(withTimeInterval: 0.25, repeats: true) { [weak self] _ in Task { @MainActor in self?.updateState() } }
    }
    deinit {
        ticker?.invalidate()
        ticker = nil
        artworkTask?.cancel()
        itemObservation?.invalidate()
        observations.forEach(NotificationCenter.default.removeObserver)
        commandTargets.forEach { $0.0.removeTarget($0.1) }
    }
    private var usingKS: Bool {
        #if canImport(KSPlayer)
        return ksPlayer != nil
        #else
        return false
        #endif
    }
    private func audioSession() throws { let session = AVAudioSession.sharedInstance(); try session.setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetoothA2DP]); try session.setActive(true) }
    func load(_ request: MediaPlaybackRequest) async throws {
        let previousState = state
        try audioSession(); stop(); self.request = request; failedPrimary = false
        state.volume = previousState.volume; state.isDucked = previousState.isDucked
        state.playbackSpeed = previousState.playbackSpeed; state.resizeMode = previousState.resizeMode
        state.vocalChannelMode = request.audioOnly ? .STEREO : previousState.vocalChannelMode
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
        state.loadedStreamUrl = request.url.absoluteString; state.loadedVideoPath = request.url.isFileURL ? request.url.path : nil; state.isAudioOnly = request.audioOnly; state.playbackState = 2
        #if canImport(KSPlayer)
        let options = KSOptions(); options.appendHeader(request.headers); options.videoDisable = request.audioOnly; options.startPlayTime = Double(request.startPositionMs) / 1000; options.autoSelectEmbedSubtitle = true
        // KSPlayer checks options.audioFilters on each decoded frame; replacing the pan graph does not reload or pause playback.
        ksOptions = options; let player = KSMEPlayer(url: request.url, options: options); ksPlayer = player; player.delegate = self
        surface.setBackendView(player.view); player.prepareToPlay(); player.play()
        #else
        try await loadAV(request)
        #endif
        updateMetadata(force: true)
        if let url = request.artworkURL {
            let id = loadID
            artworkTask?.cancel()
            artworkTask = Task { [weak self] in
                guard let (data, _) = try? await URLSession.shared.data(from: url), !Task.isCancelled, let image = UIImage(data: data), let self, self.loadID == id else { return }
                var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
                info[MPMediaItemPropertyArtwork] = MPMediaItemArtwork(boundsSize: image.size) { _ in image }
                MPNowPlayingInfoCenter.default().nowPlayingInfo = info
            }
        }
    }
    private func loadAV(_ request: MediaPlaybackRequest) async throws {
        surface.setBackendView(nil); surface.playerLayer.player = avPlayer
        let id = loadID, asset = AVURLAsset(url: request.url, options: ["AVURLAssetHTTPHeaderFieldsKey": request.headers])
        let item = AVPlayerItem(asset: asset); item.audioTimePitchAlgorithm = .timeDomain; avPlayer.replaceCurrentItem(with: item)
        itemObservation = item.observe(\.status, options: [.new]) { [weak self] item, _ in
            let error = item.error?.localizedDescription
            Task { @MainActor in if let error { self?.state.playbackError = error }; self?.updateState() }
        }
        let tracks = try await asset.loadTracks(withMediaType: .audio)
        guard id == loadID else { throw CancellationError() }
        if let track = tracks.first, let tap = makeAudioTap(context: tapContext) { let parameters = AVMutableAudioMixInputParameters(track: track); parameters.audioTapProcessor = tap; let mix = AVMutableAudioMix(); mix.inputParameters = [parameters]; item.audioMix = mix }
        else { state.audioWarning = "此流无法附加声道处理；建议启用 KSPlayer" }
        let audible = try? await asset.loadMediaSelectionGroup(for: .audible), legible = try? await asset.loadMediaSelectionGroup(for: .legible)
        guard id == loadID else { throw CancellationError() }
        audioGroup = audible; subtitleGroup = legible
        audioOptions = audible?.options ?? []; subtitleOptions = legible?.options ?? []
        state.audioTracks = audioOptions.enumerated().map { index, option in
            AudioTrackOption(trackIndex: index, label: option.displayName, language: option.extendedLanguageTag, isSelected: audible.map { item.currentMediaSelection.selectedMediaOption(in: $0) === option } ?? false)
        }
        state.subtitleTracks = subtitleOptions.enumerated().map { SubtitleTrackOption(trackIndex: $0.offset, label: $0.element.displayName, language: $0.element.extendedLanguageTag) }
        applyVolume(); tapContext.set(state.vocalChannelMode)
        seek(toMs: request.startPositionMs); play()
    }
    func play() {
        #if canImport(KSPlayer)
        if let player = ksPlayer { player.play() } else { avPlayer.playImmediately(atRate: Float(state.playbackSpeed)) }
        #else
        avPlayer.playImmediately(atRate: Float(state.playbackSpeed))
        #endif
        state.isPlaying = true; updateMetadata(force: true)
    }
    func pause() {
        #if canImport(KSPlayer)
        ksPlayer?.pause()
        #endif
        avPlayer.pause(); state.isPlaying = false; updateMetadata(force: true)
    }
    func stop() {
        loadID = UUID(); artworkTask?.cancel(); artworkTask = nil
        itemObservation?.invalidate(); itemObservation = nil
        audioGroup = nil; subtitleGroup = nil; hasPausedSnapshot = false
        lastMetadataKey = ""; lastMetadataSecond = -1
        audioOptions = []; subtitleOptions = []
        #if canImport(KSPlayer)
        ksPlayer?.shutdown(); ksPlayer = nil; ksOptions = nil
        #endif
        avPlayer.pause(); avPlayer.replaceCurrentItem(with: nil); surface.setBackendView(nil); request = nil
        let reset = PlayerUiState()
        if state != reset { state = reset }
    }
    func setPausedSnapshotPosition(positionMs: Int64, durationMs: Int64) {
        let safePos = max(0, positionMs)
        let safeDur = max(safePos, durationMs)
        hasPausedSnapshot = true
        state.isPlaying = false
        state.positionMs = safePos
        state.durationMs = safeDur
        state.playbackError = nil
    }
    func seek(toMs: Int64) {
        let seconds = Double(max(0, toMs)) / 1000
        #if canImport(KSPlayer)
        if let player = ksPlayer { player.seek(time: seconds) { _ in }; return }
        #endif
        avPlayer.seek(to: CMTime(seconds: seconds, preferredTimescale: 600), toleranceBefore: .zero, toleranceAfter: .zero)
    }
    func setVolume(_ volume: Double) { state.volume = min(1, max(0, volume)); applyVolume() }
    func setDucked(_ ducked: Bool) { state.isDucked = ducked; applyVolume() }
    private func applyVolume() { let value = Float(state.volume * (state.isDucked ? 0.25 : 1)); avPlayer.volume = value
        #if canImport(KSPlayer)
        ksPlayer?.playbackVolume = value
        #endif
    }
    func setSpeed(_ speed: Double) { state.playbackSpeed = min(2, max(0.5, speed))
        #if canImport(KSPlayer)
        ksPlayer?.playbackRate = Float(state.playbackSpeed)
        #endif
        if !usingKS && state.isPlaying { avPlayer.rate = Float(state.playbackSpeed) }; updateMetadata()
    }
    func setVocalChannel(_ mode: VocalChannelMode) {
        state.vocalChannelMode = mode; tapContext.set(mode)
        #if canImport(KSPlayer)
        if let options = ksOptions {
            var filters = options.audioFilters.filter { !$0.hasPrefix("pan=") }
            if mode != .STEREO { filters.append(mode == .LEFT_ONLY ? "pan=stereo|c0=c0|c1=c0" : "pan=stereo|c0=c1|c1=c1") }; options.audioFilters = filters
        }
        #endif
    }
    func setResizeMode(_ mode: VideoResizeMode) { state.resizeMode = mode; surface.playerLayer.videoGravity = mode == .FIT ? .resizeAspect : mode == .ZOOM ? .resizeAspectFill : .resize
        #if canImport(KSPlayer)
        ksPlayer?.contentMode = mode == .FIT ? .scaleAspectFit : mode == .ZOOM ? .scaleAspectFill : .scaleToFill
        #endif
    }
    func selectAudioTrack(id: String) {
        #if canImport(KSPlayer)
        if let player = ksPlayer, let track = player.tracks(mediaType: .audio).first(where: { "0:\($0.trackID)" == id }) { player.select(track: track); return }
        #endif
        guard let item = avPlayer.currentItem, let group = audioGroup, let index = Int(id.split(separator: ":").last ?? ""), audioOptions.indices.contains(index) else { return }; item.select(audioOptions[index], in: group)
    }
    func selectSubtitleTrack(id: String?) {
        #if canImport(KSPlayer)
        if let player = ksPlayer { let tracks = player.tracks(mediaType: .subtitle); if let id, let track = tracks.first(where: { "0:\($0.trackID)" == id }) { player.select(track: track) } else { tracks.forEach { $0.isEnabled = false } }; return }
        #endif
        guard let item = avPlayer.currentItem, let group = subtitleGroup else { return }
        let index = id.flatMap { Int($0.split(separator: ":").last ?? "") }; item.select(index.flatMap { subtitleOptions.indices.contains($0) ? subtitleOptions[$0] : nil }, in: group)
    }
    func startPictureInPicture() {
        #if canImport(KSPlayer)
        if let player = ksPlayer { player.pipController?.startPictureInPicture(); return }
        #endif
        if pip?.isPictureInPicturePossible == true { pip?.startPictureInPicture() }
    }
    private func updateState() {
        #if canImport(KSPlayer)
        if let player = ksPlayer {
            var next = state
            next.positionMs = Int64(max(0, player.currentPlaybackTime.isFinite ? player.currentPlaybackTime : 0) * 1000)
            next.durationMs = Int64(max(0, player.duration.isFinite ? player.duration : 0) * 1000)
            next.isPlaying = player.isPlaying
            next.playbackState = player.isReadyToPlay ? 3 : 2
            next.audioTracks = player.tracks(mediaType: .audio).map { AudioTrackOption(trackIndex: Int($0.trackID), label: $0.name, language: $0.languageCode, isSelected: $0.isEnabled) }
            next.subtitleTracks = player.tracks(mediaType: .subtitle).map { SubtitleTrackOption(trackIndex: Int($0.trackID), label: $0.name, language: $0.languageCode, isSelected: $0.isEnabled) }
            if next != state { state = next }
            let parts = player.subtitleDataSouce?.infos.filter(\.isEnabled).flatMap { $0.search(for: player.currentPlaybackTime) } ?? []
            surface.showEmbeddedSubtitles(text: parts.compactMap { $0.text?.string }.joined(separator: "\n"), image: parts.compactMap(\.image).first)
            updateMetadata(); return
        }
        #endif
        if avPlayer.currentItem == nil && hasPausedSnapshot {
            return
        }
        if avPlayer.currentItem == nil && !state.isPlaying && state.playbackState == 1 && state.positionMs == 0 && state.durationMs == 0 {
            return
        }
        let time = avPlayer.currentTime().seconds, duration = avPlayer.currentItem?.duration.seconds ?? 0
        var next = state
        next.positionMs = Int64(max(0, time.isFinite ? time : 0) * 1000)
        next.durationMs = Int64(max(0, duration.isFinite ? duration : 0) * 1000)
        next.isPlaying = avPlayer.rate > 0
        next.playbackState = avPlayer.currentItem?.status == .readyToPlay ? 3 : avPlayer.currentItem == nil ? 1 : 2
        if next != state {
            state = next
            updateMetadata()
        }
    }
    private func configureCommands() {
        let center = MPRemoteCommandCenter.shared()
        func add(_ command: MPRemoteCommand, _ handler: @escaping @MainActor (MPRemoteCommandEvent) -> Void) { command.isEnabled = true; let target = command.addTarget { event in Task { @MainActor in handler(event) }; return .success }; commandTargets.append((command, target)) }
        add(center.playCommand) { [weak self] _ in self?.play() }; add(center.pauseCommand) { [weak self] _ in self?.pause() }; add(center.togglePlayPauseCommand) { [weak self] _ in guard let self else { return }; self.state.isPlaying ? self.pause() : self.play() }
        add(center.nextTrackCommand) { [weak self] _ in self?.onNext?() }; add(center.previousTrackCommand) { [weak self] _ in self?.onPrevious?() }
        add(center.changePlaybackPositionCommand) { [weak self] event in if let event = event as? MPChangePlaybackPositionCommandEvent { self?.seek(toMs: Int64(event.positionTime * 1000)) } }
    }
    private func updateMetadata(force: Bool = false) {
        guard let request else { return }
        let sec = state.positionMs / 1000
        let metaKey = "\(request.url.absoluteString)|\(state.isPlaying)|\(state.durationMs)|\(state.playbackSpeed)"
        guard force || metaKey != lastMetadataKey || (state.isPlaying && sec != lastMetadataSecond) else { return }
        lastMetadataKey = metaKey
        lastMetadataSecond = sec
        var info = MPNowPlayingInfoCenter.default().nowPlayingInfo ?? [:]
        info[MPMediaItemPropertyTitle] = request.title
        info[MPMediaItemPropertyArtist] = request.artist
        info[MPMediaItemPropertyPlaybackDuration] = Double(state.durationMs) / 1000
        info[MPNowPlayingInfoPropertyElapsedPlaybackTime] = Double(state.positionMs) / 1000
        info[MPNowPlayingInfoPropertyPlaybackRate] = state.isPlaying ? state.playbackSpeed : 0
        MPNowPlayingInfoCenter.default().nowPlayingInfo = info
    }
}
#if canImport(KSPlayer)
extension IOSMediaPlayerEngine: MediaPlayerDelegate {
    private func isCurrent(_ player: some MediaPlayerProtocol) -> Bool { ksPlayer.map { ($0 as AnyObject) === (player as AnyObject) } ?? false }
    func readyToPlay(player: some MediaPlayerProtocol) { guard isCurrent(player) else { return }; state.playbackError = nil; applyVolume(); setSpeed(state.playbackSpeed); setVocalChannel(state.vocalChannelMode); setResizeMode(state.resizeMode); updateState() }
    func changeLoadState(player: some MediaPlayerProtocol) { guard isCurrent(player) else { return }; updateState() }
    func changeBuffering(player: some MediaPlayerProtocol, progress: Int) { guard isCurrent(player) else { return }; state.playbackState = progress < 100 ? 2 : 3 }
    func playBack(player: some MediaPlayerProtocol, loopCount: Int) {}
    func finish(player: some MediaPlayerProtocol, error: Error?) {
        guard isCurrent(player) else { return }
        if let error, !failedPrimary, let original = request {
            failedPrimary = true
            var fallback = original; fallback.startPositionMs = max(original.startPositionMs, state.positionMs)
            let old = ksPlayer; ksPlayer = nil; old?.shutdown()
            state.audioWarning = "KSPlayer: \(error.localizedDescription)，已尝试 AVPlayer"
            let id = loadID
            Task { guard id == loadID else { return }; do { try await loadAV(fallback) } catch is CancellationError {} catch { if id == loadID { state.playbackError = error.localizedDescription } } }
        } else if let error { state.playbackError = error.localizedDescription }
        else { state.isPlaying = false; onEnded?() }
    }
}
#endif
final class PlayerSurfaceUIView: UIView {
    override class var layerClass: AnyClass { AVPlayerLayer.self }
    var playerLayer: AVPlayerLayer { layer as! AVPlayerLayer }
    private var backendView: UIView?
    private let subtitleLabel = UILabel()
    private let subtitleImage = UIImageView()
    override init(frame: CGRect) {
        super.init(frame: frame)
        subtitleLabel.textColor = .white; subtitleLabel.font = .systemFont(ofSize: 22, weight: .semibold); subtitleLabel.textAlignment = .center; subtitleLabel.numberOfLines = 0; subtitleLabel.shadowColor = .black; subtitleLabel.shadowOffset = CGSize(width: 1, height: 1)
        subtitleImage.contentMode = .scaleAspectFit; addSubview(subtitleImage); addSubview(subtitleLabel)
    }
    required init?(coder: NSCoder) { fatalError("init(coder:) unsupported") }
    override func layoutSubviews() { super.layoutSubviews(); backendView?.frame = bounds; subtitleImage.frame = bounds; subtitleLabel.frame = CGRect(x: 16, y: max(0, bounds.height - 100), width: max(0, bounds.width - 32), height: 84) }
    func showEmbeddedSubtitles(text: String, image: UIImage?) { subtitleLabel.text = text; subtitleImage.image = image }
    func setBackendView(_ view: UIView?) { backendView?.removeFromSuperview(); backendView = view; subtitleLabel.text = nil; subtitleImage.image = nil; if let view { insertSubview(view, at: 0); view.frame = bounds; view.autoresizingMask = [.flexibleWidth, .flexibleHeight] } }
}
/// SwiftUI owns containers, never the shared player surface itself. During cover
/// transitions the old container can dismantle after the new one has attached.
@MainActor final class PlayerSurfaceHostView: UIView {
    private let surface: PlayerSurfaceUIView
    init(surface: PlayerSurfaceUIView) { self.surface = surface; super.init(frame: .zero) }
    required init?(coder: NSCoder) { fatalError("init(coder:) unsupported") }
    func attach() {
        guard surface.superview !== self else { return }
        surface.removeFromSuperview(); addSubview(surface)
        surface.frame = bounds; surface.autoresizingMask = [.flexibleWidth, .flexibleHeight]
    }
    override func didMoveToWindow() { super.didMoveToWindow(); if window != nil { attach() } }
    override func layoutSubviews() { super.layoutSubviews(); if surface.superview === self { surface.frame = bounds } }
    func detach() { if surface.superview === self { surface.removeFromSuperview() } }
}
@MainActor struct VideoSurfaceView: UIViewRepresentable {
    let engine: IOSMediaPlayerEngine
    func makeUIView(context: Context) -> PlayerSurfaceHostView { PlayerSurfaceHostView(surface: engine.surface) }
    func updateUIView(_ view: PlayerSurfaceHostView, context: Context) { view.attach() }
    static func dismantleUIView(_ view: PlayerSurfaceHostView, coordinator: ()) { view.detach() }
}
struct AirPlayButton: UIViewRepresentable {
    var tint: UIColor = .white
    func makeUIView(context: Context) -> AVRoutePickerView { let view = AVRoutePickerView(); view.prioritizesVideoDevices = false; view.tintColor = tint; return view }
    func updateUIView(_ view: AVRoutePickerView, context: Context) { view.tintColor = tint }
}
