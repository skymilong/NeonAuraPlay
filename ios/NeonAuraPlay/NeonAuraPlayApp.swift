import SwiftUI
import NeonAuraCore

@main @MainActor struct NeonAuraPlayApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var store: NeonAuraStore
    @StateObject private var platform: IOSPlatformServices

    init() {
        let engine = IOSMediaPlayerEngine()
        let importer = IOSLocalFileImporter()
        let root = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("NeonAuraPlay", isDirectory: true)
        do {
            let store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
            store.voiceEngine = IOSVoiceEngine()
            store.trackSourcePreviewEngine = IOSTrackSourcePreviewPlayer()
            store.notificationScheduler = IOSNotificationScheduler()
            store.localURLResolver = { importer.resolve($0) }
            _store = StateObject(wrappedValue: store)
            _platform = StateObject(wrappedValue: IOSPlatformServices(engine: engine, importer: importer))
        } catch {
            fatalError("无法读取本地数据库，拒绝静默覆盖: \(error.localizedDescription)")
        }
    }

    var body: some Scene {
        WindowGroup {
            NeonAuraRootView()
                .environmentObject(store)
                .environmentObject(store.playbackObserver)
                .environmentObject(platform)
                .task { await store.bootstrap() }
                .onChange(of: scenePhase) { phase in
                    if phase != .active {
                        store.persistCurrentPlayback()
                    }
                }
        }
    }
}
