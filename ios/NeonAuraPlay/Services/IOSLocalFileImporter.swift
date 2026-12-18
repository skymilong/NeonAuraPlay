import Foundation
import SwiftUI
import UniformTypeIdentifiers
import AVFoundation
import NeonAuraCore

@MainActor final class IOSLocalFileImporter {
    private let defaults: UserDefaults
    private var scopes: [String: URL] = [:]
    init(defaults: UserDefaults = .standard) { self.defaults = defaults }
    deinit { scopes.values.forEach { $0.stopAccessingSecurityScopedResource() } }
    func importVideos(_ urls: [URL]) async throws -> [LocalVideoEntity] {
        var videos: [LocalVideoEntity] = []
        for url in urls where MediaFileParser.isVideoFile(url.lastPathComponent) {
            let scoped = url.startAccessingSecurityScopedResource(); defer { if scoped { url.stopAccessingSecurityScopedResource() } }
            let bookmark = try url.bookmarkData(options: .minimalBookmark, includingResourceValuesForKeys: nil, relativeTo: nil)
            var bookmarks = defaults.dictionary(forKey: "NeonAuraLocalBookmarks") as? [String: Data] ?? [:]; bookmarks[url.absoluteString] = bookmark; defaults.set(bookmarks, forKey: "NeonAuraLocalBookmarks")
            let values = try url.resourceValues(forKeys: [.fileSizeKey]), duration = try? await AVURLAsset(url: url).load(.duration)
            videos.append(LocalVideoEntity(contentUri: url.absoluteString, title: MediaFileParser.parseTitleAndArtist(url.lastPathComponent).title, folderName: url.deletingLastPathComponent().lastPathComponent, sizeBytes: Int64(values.fileSize ?? 0), durationMs: duration.map { $0.seconds.isFinite ? Int64($0.seconds * 1000) : 0 } ?? 0))
        }
        return videos
    }
    /// Retains a security scope for the engine lifetime, including after app restart.
    func resolve(_ identifier: String) -> URL? {
        if let active = scopes[identifier] { return active }
        let bookmarks = defaults.dictionary(forKey: "NeonAuraLocalBookmarks") as? [String: Data] ?? [:]
        guard let bookmark = bookmarks[identifier] else { return URL(string: identifier) }
        var stale = false
        guard let url = try? URL(resolvingBookmarkData: bookmark, options: [], relativeTo: nil, bookmarkDataIsStale: &stale) else { return nil }
        if stale, let refreshed = try? url.bookmarkData(options: .minimalBookmark, includingResourceValuesForKeys: nil, relativeTo: nil) { var next = bookmarks; next[identifier] = refreshed; defaults.set(next, forKey: "NeonAuraLocalBookmarks") }
        if url.startAccessingSecurityScopedResource() { scopes[identifier] = url }; return url
    }
    func importFolder(_ folderURL: URL) async throws -> [LocalVideoEntity] {
        let scoped = folderURL.startAccessingSecurityScopedResource()
        defer { if scoped { folderURL.stopAccessingSecurityScopedResource() } }
        guard let enumerator = FileManager.default.enumerator(at: folderURL, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey], options: [.skipsHiddenFiles]) else { return [] }
        var urls: [URL] = []
        while let fileURL = enumerator.nextObject() as? URL {
            if MediaFileParser.isVideoFile(fileURL.lastPathComponent) { urls.append(fileURL) }
        }
        return try await importVideos(urls)
    }
    func readSubtitle(_ url: URL) throws -> (text: String, format: String) { let scoped = url.startAccessingSecurityScopedResource(); defer { if scoped { url.stopAccessingSecurityScopedResource() } }; let text = try String(contentsOf: url, encoding: .utf8); return (text, url.pathExtension.lowercased()) }
}
struct LocalFilePicker: UIViewControllerRepresentable {
    var subtitlesOnly = false
    var foldersOnly = false
    var onPick: ([URL]) -> Void
    var onCancel: () -> Void = {}
    func makeUIViewController(context: Context) -> UIDocumentPickerViewController {
        let types: [UTType] = foldersOnly ? [.folder] : subtitlesOnly ? [.plainText, .text, .data] : [.movie, .video, .audiovisualContent]
        let picker = UIDocumentPickerViewController(forOpeningContentTypes: types, asCopy: false); picker.allowsMultipleSelection = !subtitlesOnly && !foldersOnly; picker.delegate = context.coordinator; return picker
    }
    func updateUIViewController(_ view: UIDocumentPickerViewController, context: Context) {}
    func makeCoordinator() -> Coordinator { Coordinator(self) }
    final class Coordinator: NSObject, UIDocumentPickerDelegate {
        let parent: LocalFilePicker
        init(_ parent: LocalFilePicker) { self.parent = parent }
        func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) { parent.onPick(urls) }
        func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) { parent.onCancel() }
    }
}
