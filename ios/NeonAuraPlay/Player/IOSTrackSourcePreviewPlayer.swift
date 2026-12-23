import Foundation
import AVFoundation
import NeonAuraCore

/// Lightweight, isolated AVPlayer used exclusively for auditioning replacement audio candidates
/// inside the "换源" frosted sheet without disturbing the main `IOSMediaPlayerEngine` queue,
/// playback position, `MPNowPlayingInfoCenter`, or synced lyrics.
/// Lazily created on first audition and immediately torn down on stop or sheet dismissal.
@MainActor final class IOSTrackSourcePreviewPlayer: NSObject, TrackSourcePreviewEngine {
    private(set) var state = TrackSourcePreviewState() {
        didSet {
            if oldValue != state {
                onStateChange?(state)
            }
        }
    }
    var onStateChange: ((TrackSourcePreviewState) -> Void)?

    private var player: AVPlayer?
    private var statusObservation: NSKeyValueObservation?
    private var timeControlObservation: NSKeyValueObservation?
    private var endObserver: NSObjectProtocol?
    private var failObserver: NSObjectProtocol?
    private var sessionToken = UUID()

    func togglePreview(candidateKey: String, streamUrl: String, authHeader: String?) {
        let cleanKey = candidateKey.trimmed
        let cleanUrl = streamUrl.trimmed
        guard !cleanKey.isEmpty, let url = URL(string: cleanUrl) else { return }

        if state.activeCandidateKey == cleanKey && player != nil {
            stopAndRelease()
            return
        }

        releasePlayer()
        let currentToken = UUID()
        sessionToken = currentToken

        do {
            let session = AVAudioSession.sharedInstance()
            try session.setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetoothA2DP])
            try session.setActive(true)
        } catch {
            // Non-fatal: continue attempting playback on active audio route
        }

        var headers: [String: String] = [:]
        if let auth = authHeader?.trimmed, !auth.isEmpty {
            headers["Authorization"] = auth
        }
        let asset = AVURLAsset(
            url: url,
            options: headers.isEmpty ? nil : ["AVURLAssetHTTPHeaderFieldsKey": headers]
        )
        let item = AVPlayerItem(asset: asset)
        let avPlayer = AVPlayer(playerItem: item)
        avPlayer.automaticallyWaitsToMinimizeStalling = true
        self.player = avPlayer

        state = TrackSourcePreviewState(
            activeCandidateKey: cleanKey,
            isBuffering: true,
            isPlaying: false,
            errorMessage: nil
        )

        statusObservation = item.observe(\.status, options: [.new]) { [weak self] observedItem, _ in
            let itemStatus = observedItem.status
            Task { @MainActor [weak self] in
                guard let self, self.sessionToken == currentToken else { return }
                switch itemStatus {
                case .failed:
                    self.releasePlayer()
                    self.state = TrackSourcePreviewState(
                        activeCandidateKey: nil,
                        isBuffering: false,
                        isPlaying: false,
                        errorMessage: "试听流加载失败，可直接尝试其他候选源"
                    )
                case .readyToPlay:
                    let playing = self.player?.timeControlStatus == .playing
                    self.state = TrackSourcePreviewState(
                        activeCandidateKey: cleanKey,
                        isBuffering: !playing && self.player?.timeControlStatus == .waitingToPlayAtSpecifiedRate,
                        isPlaying: playing,
                        errorMessage: nil
                    )
                case .unknown:
                    break
                @unknown default:
                    break
                }
            }
        }

        timeControlObservation = avPlayer.observe(\.timeControlStatus, options: [.new]) { [weak self] observedPlayer, _ in
            let controlStatus = observedPlayer.timeControlStatus
            Task { @MainActor [weak self] in
                guard let self, self.sessionToken == currentToken else { return }
                switch controlStatus {
                case .waitingToPlayAtSpecifiedRate:
                    self.state = TrackSourcePreviewState(
                        activeCandidateKey: cleanKey,
                        isBuffering: true,
                        isPlaying: false,
                        errorMessage: nil
                    )
                case .playing:
                    self.state = TrackSourcePreviewState(
                        activeCandidateKey: cleanKey,
                        isBuffering: false,
                        isPlaying: true,
                        errorMessage: nil
                    )
                case .paused:
                    self.state = TrackSourcePreviewState(
                        activeCandidateKey: cleanKey,
                        isBuffering: false,
                        isPlaying: false,
                        errorMessage: nil
                    )
                @unknown default:
                    break
                }
            }
        }

        endObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemDidPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self, self.sessionToken == currentToken else { return }
                self.stopAndRelease()
            }
        }

        failObserver = NotificationCenter.default.addObserver(
            forName: .AVPlayerItemFailedToPlayToEndTime,
            object: item,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                guard let self, self.sessionToken == currentToken else { return }
                self.releasePlayer()
                self.state = TrackSourcePreviewState(
                    activeCandidateKey: nil,
                    isBuffering: false,
                    isPlaying: false,
                    errorMessage: "试听流加载失败，可直接尝试其他候选源"
                )
            }
        }

        avPlayer.play()
    }

    func stopAndRelease() {
        releasePlayer()
        state = TrackSourcePreviewState()
    }

    private func releasePlayer() {
        sessionToken = UUID()
        statusObservation?.invalidate()
        statusObservation = nil
        timeControlObservation?.invalidate()
        timeControlObservation = nil
        if let endObserver {
            NotificationCenter.default.removeObserver(endObserver)
            self.endObserver = nil
        }
        if let failObserver {
            NotificationCenter.default.removeObserver(failObserver)
            self.failObserver = nil
        }
        player?.pause()
        player?.replaceCurrentItem(with: nil)
        player = nil
    }

    deinit {
        statusObservation?.invalidate()
        timeControlObservation?.invalidate()
        if let endObserver { NotificationCenter.default.removeObserver(endObserver) }
        if let failObserver { NotificationCenter.default.removeObserver(failObserver) }
        player?.pause()
        player?.replaceCurrentItem(with: nil)
    }
}
