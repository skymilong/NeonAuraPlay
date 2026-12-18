import SwiftUI
import NeonAuraCore

@main @MainActor struct NeonAuraPlayApp: App {
    @Environment(\.scenePhase) private var scenePhase
    @StateObject private var store: NeonAuraStore
    private let engine: IOSMediaPlayerEngine
    private let importer = IOSLocalFileImporter()
    init() {
        let engine = IOSMediaPlayerEngine(); self.engine = engine
        let root = FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0].appendingPathComponent("NeonAuraPlay", isDirectory: true)
        do {
            let store = try NeonAuraStore(rootDirectory: root, playerEngine: engine)
            store.voiceEngine = IOSVoiceEngine(); store.notificationScheduler = IOSNotificationScheduler()
            let importer = self.importer; store.localURLResolver = { importer.resolve($0) }
            _store = StateObject(wrappedValue: store)
        } catch { fatalError("无法读取本地数据库，拒绝静默覆盖: \(error.localizedDescription)") }
    }
    var body: some Scene {
        WindowGroup {
            // Wave 2 replaces this placeholder with NeonAuraRootView, retaining the same environment store.
            VStack(spacing: 20) {
                Image("launcher").resizable().scaledToFit().frame(width: 120, height: 120).clipShape(RoundedRectangle(cornerRadius: 24))
                Text("NeonAuraPlay").font(.custom("Outfit", size: 32))
                Text("iPhone · iPad 原生影音与 KTV").foregroundStyle(.secondary)
                VideoSurfaceView(engine: engine).frame(height: 200)
                HStack { Button("播放 / 暂停") { store.togglePlayPause() }; AirPlayButton().frame(width: 36, height: 36) }
            }.padding().environmentObject(store).task { await store.bootstrap() }
                .onChange(of: scenePhase) { phase in if phase != .active { store.persistCurrentPlayback() } }
        }
    }
}
