import SwiftUI
import UIKit
import ImageIO
import CryptoKit
import NeonAuraCore

@MainActor
final class AuthenticatedArtworkCache {
    static let shared = AuthenticatedArtworkCache()

    private let memoryCache = NSCache<NSString, UIImage>()
    private var inFlightTasks: [String: Task<UIImage?, Never>] = [:]
    private let diskDirectory: URL
    private let maxDiskBytes: Int64 = 80 * 1024 * 1024
    private let session: URLSession
    private var memoryWarningObserver: NSObjectProtocol?
    private var writeCountSinceTrim: Int = 0

    private init() {
        memoryCache.countLimit = 220
        memoryCache.totalCostLimit = 64 * 1024 * 1024

        let cachesRoot = FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask).first
            ?? FileManager.default.temporaryDirectory
        let dir = cachesRoot.appendingPathComponent("NeonAuraArtworkCache", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        diskDirectory = dir

        let config = URLSessionConfiguration.default
        config.httpMaximumConnectionsPerHost = 12
        config.timeoutIntervalForRequest = 15
        config.timeoutIntervalForResource = 25
        config.urlCache = URLCache(memoryCapacity: 4 * 1024 * 1024, diskCapacity: 24 * 1024 * 1024)
        session = URLSession(configuration: config)

        memoryWarningObserver = NotificationCenter.default.addObserver(
            forName: UIApplication.didReceiveMemoryWarningNotification,
            object: nil,
            queue: .main
        ) { [weak self] _ in
            Task { @MainActor [weak self] in
                self?.memoryCache.removeAllObjects()
            }
        }
    }

    private func bucketedPixelSize(_ requested: Int) -> Int {
        let clamped = max(64, min(1024, requested))
        if clamped <= 160 { return 160 }
        if clamped <= 240 { return 240 }
        if clamped <= 360 { return 360 }
        if clamped <= 512 { return 512 }
        return 720
    }

    func memoryKey(urlString: String, maxPixelSize: Int) -> String {
        let stable = ImageCacheKeyHelper.stableImageCacheKey(urlString)
        return "\(stable)#\(bucketedPixelSize(maxPixelSize))"
    }

    func image(for key: String) -> UIImage? {
        memoryCache.object(forKey: key as NSString)
    }

    func store(_ image: UIImage, for key: String) {
        let cost = Int(image.size.width * image.size.height * image.scale * image.scale * 4)
        memoryCache.setObject(image, forKey: key as NSString, cost: max(1, cost))
    }

    func load(urlString: String, authHeader: String?, maxPixelSize: Int = 360) async -> UIImage? {
        let bucket = bucketedPixelSize(maxPixelSize)
        let stableUrl = ImageCacheKeyHelper.stableImageCacheKey(urlString)
        let memKey = "\(stableUrl)#\(bucket)"
        if let cached = image(for: memKey) {
            return cached
        }
        if let existingTask = inFlightTasks[memKey] {
            return await existingTask.value
        }

        let diskURL = diskFileURL(forStableUrl: stableUrl)
        let session = self.session
        let task = Task<UIImage?, Never> {
            // 1. Check persistent disk cache first (survives re-login & token rotation)
            if let diskData = await Task.detached(priority: .userInitiated, operation: {
                try? Data(contentsOf: diskURL)
            }).value {
                if let decoded = await Self.downsampleImage(data: diskData, maxPixelSize: bucket) {
                    return decoded
                }
            }

            // 2. Fetch from network using dedicated pooled URLSession
            guard let url = URL(string: urlString) else { return nil }
            var request = URLRequest(url: url, cachePolicy: .returnCacheDataElseLoad, timeoutInterval: 15)
            if let authHeader, !authHeader.isEmpty {
                request.setValue(authHeader, forHTTPHeaderField: "Authorization")
            }
            do {
                let (data, response) = try await session.data(for: request)
                if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                    return nil
                }
                guard let decoded = await Self.downsampleImage(data: data, maxPixelSize: bucket) else {
                    return nil
                }
                // Persist raw compressed bytes on disk asynchronously
                Task.detached(priority: .utility) {
                    try? data.write(to: diskURL, options: .atomic)
                }
                return decoded
            } catch {
                return nil
            }
        }

        inFlightTasks[memKey] = task
        let result = await task.value
        inFlightTasks.removeValue(forKey: memKey)

        if let result {
            store(result, for: memKey)
            writeCountSinceTrim += 1
            if writeCountSinceTrim >= 40 {
                writeCountSinceTrim = 0
                let dir = diskDirectory
                let limit = maxDiskBytes
                Task.detached(priority: .utility) {
                    Self.trimDiskCacheIfNeeded(directory: dir, maxBytes: limit)
                }
            }
        }
        return result
    }

    private func diskFileURL(forStableUrl stableUrl: String) -> URL {
        let digest = SHA256.hash(data: Data(stableUrl.utf8))
        let hex = digest.map { String(format: "%02x", $0) }.joined()
        return diskDirectory.appendingPathComponent(hex)
    }

    nonisolated private static func downsampleImage(data: Data, maxPixelSize: Int) async -> UIImage? {
        await Task.detached(priority: .userInitiated) {
            let sourceOptions: [CFString: Any] = [kCGImageSourceShouldCache: false]
            if let source = CGImageSourceCreateWithData(data as CFData, sourceOptions as CFDictionary) {
                let thumbOptions: [CFString: Any] = [
                    kCGImageSourceCreateThumbnailFromImageAlways: true,
                    kCGImageSourceShouldCacheImmediately: true,
                    kCGImageSourceCreateThumbnailWithTransform: true,
                    kCGImageSourceThumbnailMaxPixelSize: maxPixelSize
                ]
                if let cgImage = CGImageSourceCreateThumbnailAtIndex(source, 0, thumbOptions as CFDictionary) {
                    return UIImage(cgImage: cgImage)
                }
            }
            return UIImage(data: data)
        }.value
    }

    nonisolated private static func trimDiskCacheIfNeeded(directory: URL, maxBytes: Int64) {
        let fm = FileManager.default
        guard let urls = try? fm.contentsOfDirectory(
            at: directory,
            includingPropertiesForKeys: [.fileSizeKey, .contentModificationDateKey],
            options: [.skipsHiddenFiles]
        ) else { return }

        var entries: [(url: URL, size: Int64, date: Date)] = []
        var totalSize: Int64 = 0
        for url in urls {
            guard let values = try? url.resourceValues(forKeys: [.fileSizeKey, .contentModificationDateKey]),
                  let size = values.fileSize else { continue }
            let sz = Int64(size)
            totalSize += sz
            entries.append((url, sz, values.contentModificationDate ?? .distantPast))
        }
        guard totalSize > maxBytes else { return }
        let targetBytes = Int64(Double(maxBytes) * 0.78)
        for entry in entries.sorted(by: { $0.date < $1.date }) {
            if totalSize <= targetBytes { break }
            if (try? fm.removeItem(at: entry.url)) != nil {
                totalSize -= entry.size
            }
        }
    }
}

struct AsyncArtworkImage: View {
    @Environment(\.neonTheme) private var theme
    let urlString: String?
    var authHeader: String? = nil
    var cornerRadius: CGFloat = 12
    var placeholderIcon: String = "music.note"
    var contentMode: ContentMode = .fill
    var maxPixelSize: Int = 360

    @State private var loadedImage: UIImage?
    @State private var loadedKey: String = ""

    private var requestKey: String {
        guard let urlString, !urlString.isEmpty else { return "" }
        return AuthenticatedArtworkCache.shared.memoryKey(urlString: urlString, maxPixelSize: maxPixelSize)
    }

    var body: some View {
        ZStack {
            LinearGradient(
                colors: [
                    theme.surfaceElevated,
                    theme.accentSoft.opacity(theme.isDark ? 0.55 : 0.75),
                    theme.surfaceHighest
                ],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )

            if let loadedImage {
                Image(uiImage: loadedImage)
                    .resizable()
                    .aspectRatio(contentMode: contentMode)
                    .transition(.opacity.animation(.easeInOut(duration: 0.16)))
            } else {
                Image(systemName: placeholderIcon)
                    .font(.system(size: 22, weight: .light))
                    .foregroundStyle(theme.textMuted.opacity(0.85))
            }
        }
        .clipped()
        .clipShape(RoundedRectangle(cornerRadius: cornerRadius, style: .continuous))
        .task(id: requestKey) {
            guard let urlString, !urlString.isEmpty else {
                loadedImage = nil
                loadedKey = ""
                return
            }
            let key = requestKey
            if let cached = AuthenticatedArtworkCache.shared.image(for: key) {
                loadedImage = cached
                loadedKey = key
                return
            }
            if loadedKey != key {
                loadedImage = nil
            }
            let image = await AuthenticatedArtworkCache.shared.load(
                urlString: urlString,
                authHeader: authHeader,
                maxPixelSize: maxPixelSize
            )
            if !Task.isCancelled {
                loadedImage = image
                loadedKey = key
            }
        }
    }
}
