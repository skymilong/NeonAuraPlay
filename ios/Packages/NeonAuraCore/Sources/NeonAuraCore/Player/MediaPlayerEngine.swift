import Foundation
import Combine

extension AudioTrackOption: Identifiable { public var id: String { "\(groupIndex):\(trackIndex)" } }
extension SubtitleTrackOption: Identifiable { public var id: String { "\(groupIndex):\(trackIndex)" } }
public struct PlayerUiState: Equatable, Sendable {
    public var loadedVideoPath: String?, loadedStreamUrl: String?
    public var isAudioOnly = false, isPlaying = false
    public var playbackState = 1
    public var positionMs: Int64 = 0, durationMs: Int64 = 0
    public var volume: Double = 0.8
    public var isDucked = false, repeatOne = false
    public var resizeMode: VideoResizeMode = .FIT
    public var vocalChannelMode: VocalChannelMode = .STEREO
    public var audioTracks: [AudioTrackOption] = [], subtitleTracks: [SubtitleTrackOption] = []
    public var activeAudioLabel = "默认音轨"
    public var playbackSpeed: Double = 1
    public var audioWarning: String?, playbackError: String?
    public init() {}
}
public struct MediaPlaybackRequest: Sendable {
    public var url: URL, headers: [String: String], title: String, artist: String, artworkURL: URL?, audioOnly: Bool, startPositionMs: Int64
    public init(url: URL, headers: [String: String] = [:], title: String = "", artist: String = "", artworkURL: URL? = nil, audioOnly: Bool = false, startPositionMs: Int64 = 0) { self.url = url; self.headers = headers; self.title = title; self.artist = artist; self.artworkURL = artworkURL; self.audioOnly = audioOnly; self.startPositionMs = startPositionMs }
}
@MainActor public protocol MediaPlayerEngine: AnyObject {
    var state: PlayerUiState { get }
    var statePublisher: AnyPublisher<PlayerUiState, Never> { get }
    var onEnded: (() -> Void)? { get set }
    var onNext: (() -> Void)? { get set }
    var onPrevious: (() -> Void)? { get set }
    func load(_ request: MediaPlaybackRequest) async throws
    func play()
    func pause()
    func stop()
    func seek(toMs: Int64)
    func setVolume(_ volume: Double)
    func setDucked(_ ducked: Bool)
    func setSpeed(_ speed: Double)
    func setVocalChannel(_ mode: VocalChannelMode)
    func setResizeMode(_ mode: VideoResizeMode)
    func selectAudioTrack(id: String)
    func selectSubtitleTrack(id: String?)
    func startPictureInPicture()
    func setPausedSnapshotPosition(positionMs: Int64, durationMs: Int64)
}
@MainActor public final class MockMediaPlayerEngine: MediaPlayerEngine, ObservableObject {
    @Published public private(set) var state = PlayerUiState()
    public var statePublisher: AnyPublisher<PlayerUiState, Never> { $state.eraseToAnyPublisher() }
    public var onEnded: (() -> Void)?, onNext: (() -> Void)?, onPrevious: (() -> Void)?
    public init() {}
    public func load(_ request: MediaPlaybackRequest) async throws { state.loadedStreamUrl = request.url.absoluteString; state.loadedVideoPath = request.url.isFileURL ? request.url.path : nil; state.isAudioOnly = request.audioOnly; state.positionMs = request.startPositionMs; state.playbackState = 3; state.isPlaying = true }
    public func play() { state.isPlaying = true }
    public func pause() { state.isPlaying = false }
    public func stop() { state = PlayerUiState() }
    public func seek(toMs: Int64) { state.positionMs = max(0, toMs) }
    public func setVolume(_ volume: Double) { state.volume = min(1, max(0, volume)) }
    public func setDucked(_ ducked: Bool) { state.isDucked = ducked }
    public func setSpeed(_ speed: Double) { state.playbackSpeed = min(3, max(0.5, speed)) }
    public func setVocalChannel(_ mode: VocalChannelMode) { state.vocalChannelMode = mode }
    public func setResizeMode(_ mode: VideoResizeMode) { state.resizeMode = mode }
    public func selectAudioTrack(id: String) { for i in state.audioTracks.indices { state.audioTracks[i].isSelected = state.audioTracks[i].id == id } }
    public func selectSubtitleTrack(id: String?) { for i in state.subtitleTracks.indices { state.subtitleTracks[i].isSelected = state.subtitleTracks[i].id == id } }
    public func startPictureInPicture() {}
    public func setPausedSnapshotPosition(positionMs: Int64, durationMs: Int64) {
        let safePos = max(0, positionMs)
        let safeDur = max(safePos, durationMs)
        state.isPlaying = false
        state.positionMs = safePos
        state.durationMs = safeDur
        state.playbackError = nil
    }
}
