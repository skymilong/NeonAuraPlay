import SwiftUI
import UIKit

@MainActor
final class AuthenticatedArtworkCache {
    static let shared = AuthenticatedArtworkCache()
    private let cache = NSCache<NSString, UIImage>()

    private init() {
        cache.countLimit = 180
        cache.totalCostLimit = 64 * 1024 * 1024
    }

    func image(for key: String) -> UIImage? {
        cache.object(forKey: key as NSString)
    }

    func store(_ image: UIImage, for key: String) {
        let cost = Int(image.size.width * image.size.height * image.scale * image.scale * 4)
        cache.setObject(image, forKey: key as NSString, cost: max(1, cost))
    }

    func load(urlString: String, authHeader: String?) async -> UIImage? {
        let key = "\(urlString)|\(authHeader ?? "")"
        if let cached = image(for: key) {
            return cached
        }
        guard let url = URL(string: urlString) else { return nil }
        var request = URLRequest(url: url, cachePolicy: .returnCacheDataElseLoad, timeoutInterval: 20)
        if let authHeader, !authHeader.isEmpty {
            request.setValue(authHeader, forHTTPHeaderField: "Authorization")
        }
        do {
            let (data, response) = try await URLSession.shared.data(for: request)
            if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
                return nil
            }
            guard let uiImage = UIImage(data: data) else { return nil }
            store(uiImage, for: key)
            return uiImage
        } catch {
            return nil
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

    @State private var loadedImage: UIImage?
    @State private var loadedKey: String = ""

    private var requestKey: String {
        "\(urlString ?? "")|\(authHeader ?? "")"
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
                    .transition(.opacity.animation(.easeInOut(duration: 0.22)))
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
            if let cached = AuthenticatedArtworkCache.shared.image(for: requestKey) {
                loadedImage = cached
                loadedKey = requestKey
                return
            }
            if loadedKey != requestKey {
                loadedImage = nil
            }
            let image = await AuthenticatedArtworkCache.shared.load(urlString: urlString, authHeader: authHeader)
            if !Task.isCancelled {
                loadedImage = image
                loadedKey = requestKey
            }
        }
    }
}
