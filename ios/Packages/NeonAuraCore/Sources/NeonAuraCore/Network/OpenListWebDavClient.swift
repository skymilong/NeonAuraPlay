import Foundation
import CoreFoundation
#if canImport(FoundationXML)
import FoundationXML
#endif

public struct ServerConnectionResult: Sendable { public var success: Bool; public var message: String; public var detectedProtocol: String = ""; public var itemCount: Int = 0 }
public struct StreamEndpoint: Sendable { public var url: URL; public var headers: [String: String]; public init(url: URL, headers: [String: String] = [:]) { self.url = url; self.headers = headers } }
public final class OpenListWebDavClient {
    private let transport: HTTPTransport
    private let lock = NSLock()
    private var tokenCache: [String: String] = [:]
    public init(transport: HTTPTransport = URLSessionTransport()) { self.transport = transport }
    public func normalizePath(_ path: String) -> String { "/" + path.trimmed.replacingOccurrences(of: "\\", with: "/").trimmingCharacters(in: CharacterSet(charactersIn: "/")) }
    public func webDavURL(server: MediaServerEntity, remotePath: String) throws -> URL {
        let prefix = normalizePath(server.webDavPath), base = server.baseUrl.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/"))
        return try HTTPUtilities.url(base: base, path: (prefix == "/" || base.hasSuffix(prefix) ? "" : prefix) + normalizePath(remotePath))
    }
    private func cacheKey(_ server: MediaServerEntity) -> String { "\(server.id):\(server.baseUrl):\(server.username):\(server.password)" }
    private func cachedToken(_ server: MediaServerEntity) -> String? { lock.lock(); defer { lock.unlock() }; return tokenCache[cacheKey(server)] }
    private func storeToken(_ token: String, server: MediaServerEntity) { lock.lock(); defer { lock.unlock() }; tokenCache[cacheKey(server)] = token }
    public func ensureOpenListToken(_ server: MediaServerEntity) async throws -> String? {
        if !server.token.trimmed.isEmpty { return server.token.trimmed }
        if let token = cachedToken(server) { return token }
        guard !server.username.isEmpty else { return nil }
        let response = try await transport.send(HTTPUtilities.request(url: HTTPUtilities.url(base: server.baseUrl, path: "/api/auth/login"), method: "POST", json: ["username": server.username, "password": server.password]))
        try response.requireSuccess(); let json = try response.json()
        guard json.int("code") == 200, !json.object("data").string("token").isEmpty else { throw NeonError.invalid(json.string("message", "OpenList 登录失败")) }
        let token = json.object("data").string("token"); storeToken(token, server: server); return token
    }
    private func api(_ server: MediaServerEntity, path: String, body: [String: Any]) async throws -> [String: Any] {
        let token = try await ensureOpenListToken(server)
        let response = try await transport.send(HTTPUtilities.request(url: HTTPUtilities.url(base: server.baseUrl, path: path), method: "POST", json: body, headers: token.map { ["Authorization": $0] } ?? [:]))
        try response.requireSuccess(); let json = try response.json()
        guard json.int("code") == 200 else { throw NeonError.invalid(json.string("message", "OpenList API 失败")) }
        return json.object("data")
    }
    public func parseOpenListItems(_ data: Data, server: MediaServerEntity, parentPath: String, videosOnly: Bool = false) throws -> [RemoteMediaItem] {
        let root = try JSONSerialization.jsonObject(with: data) as? [String: Any] ?? [:]
        let content = root["code"] == nil ? root.array("content") : root.object("data").array("content")
        return content.compactMap { row in
            let name = row.string("name"), parent = normalizePath(row.string("parent", parentPath)), directory = row["is_dir"] as? Bool ?? false
            guard !name.isEmpty else { return nil }
            let item = remote(server: server, path: (parent == "/" ? "" : parent) + "/" + name, name: name, directory: directory, size: row.int64("size"))
            return videosOnly && !item.isVideo ? nil : item
        }.sorted { $0.isDirectory == $1.isDirectory ? $0.name.lowercased() < $1.name.lowercased() : $0.isDirectory }
    }
    fileprivate func remote(server: MediaServerEntity, path: String, name: String, directory: Bool, size: Int64) -> RemoteMediaItem {
        let parsed = MediaFileParser.parseTitleAndArtist(name)
        return RemoteMediaItem(serverId: server.id, remotePath: path, name: name, isDirectory: directory, sizeBytes: size, title: parsed.title, artist: parsed.artist, parentPath: (path as NSString).deletingLastPathComponent, isVideo: !directory && MediaFileParser.isVideoFile(name), isSubtitle: !directory && MediaFileParser.isSubtitleFile(name))
    }
    public func listDirectory(server: MediaServerEntity, path: String) async throws -> [RemoteMediaItem] {
        if ProtocolMode.fromStorage(server.protocolMode) == .OPENLIST_AUTO {
            do {
                var result: [RemoteMediaItem] = [], page = 1
                while page <= 1000 {
                    try Task.checkCancellation()
                    let data = try await api(server, path: "/api/fs/list", body: ["path": normalizePath(path), "password": "", "page": page, "per_page": 200, "refresh": false])
                    let batch = try parseOpenListItems(JSONSerialization.data(withJSONObject: data), server: server, parentPath: path)
                    result += batch
                    if batch.count < 200 || result.count >= data.int("total") && data.int("total") > 0 { break }; page += 1
                }
                return result
            } catch is CancellationError { throw CancellationError() } catch { /* Standard WebDAV fallback. */ }
        }
        var request = URLRequest(url: try webDavURL(server: server, remotePath: path)); request.httpMethod = "PROPFIND"
        request.httpBody = Data("<?xml version=\"1.0\"?><D:propfind xmlns:D=\"DAV:\"><D:prop><D:displayname/><D:getcontentlength/><D:resourcetype/></D:prop></D:propfind>".utf8)
        request.setValue("1", forHTTPHeaderField: "Depth"); request.setValue("application/xml", forHTTPHeaderField: "Content-Type")
        if let auth = basicAuth(server) { request.setValue(auth, forHTTPHeaderField: "Authorization") }
        let response = try await transport.send(request); try response.requireSuccess()
        return try parseWebDavPropfind(response.data, server: server, requestedPath: path)
    }
    public func parseWebDavPropfind(_ data: Data, server: MediaServerEntity, requestedPath: String) throws -> [RemoteMediaItem] {
        let delegate = WebDavParser(client: self, server: server, requested: normalizePath(requestedPath))
        let parser = XMLParser(data: data); parser.shouldProcessNamespaces = true; parser.shouldResolveExternalEntities = false; parser.delegate = delegate
        guard parser.parse() else { throw parser.parserError ?? NeonError.invalid("WebDAV XML 无效") }
        return delegate.items.sorted { $0.isDirectory == $1.isDirectory ? $0.name < $1.name : $0.isDirectory }
    }
    public func testConnection(_ server: MediaServerEntity) async -> ServerConnectionResult {
        do { let rows = try await listDirectory(server: server, path: server.rootFolder); return ServerConnectionResult(success: true, message: "已连接，发现 \(rows.count) 项", detectedProtocol: server.protocolMode, itemCount: rows.count) }
        catch { return ServerConnectionResult(success: false, message: error.localizedDescription) }
    }
    public func searchMedia(server: MediaServerEntity, keyword: String, parentPath: String? = nil, videosOnly: Bool = true) async throws -> [RemoteMediaItem] {
        let root = parentPath ?? server.rootFolder
        guard !keyword.trimmed.isEmpty else { return try await listDirectory(server: server, path: root) }
        if ProtocolMode.fromStorage(server.protocolMode) == .OPENLIST_AUTO {
            do { let data = try await api(server, path: "/api/fs/search", body: ["parent": root, "keywords": keyword.trimmed, "scope": 0, "page": 1, "per_page": 80, "password": ""]); return try parseOpenListItems(JSONSerialization.data(withJSONObject: data), server: server, parentPath: root, videosOnly: videosOnly) }
            catch is CancellationError { throw CancellationError() } catch { }
        }
        let terms = keyword.lowercased().split(whereSeparator: \.isWhitespace).map(String.init)
        var pending = [(root, 0)], visited: Set<String> = [], results: [RemoteMediaItem] = []
        while !pending.isEmpty && visited.count < 25 && results.count < 60 {
            try Task.checkCancellation(); let (path, depth) = pending.removeFirst()
            guard visited.insert(path).inserted else { continue }
            for row in try await listDirectory(server: server, path: path) {
                if row.isDirectory && depth < 2 { pending.append((row.remotePath, depth + 1)) }
                else if !row.isDirectory && (!videosOnly || row.isVideo), terms.allSatisfy((row.name + " " + row.title + " " + row.artist).lowercased().contains) { results.append(row) }
            }
        }
        return results
    }
    public func indexRecursively(server: MediaServerEntity, progress: @escaping (LibraryIndexStatus) async -> Void) async throws -> [IndexedMediaEntity] {
        var paths = [server.rootFolder], visited: Set<String> = [], rows: [IndexedMediaEntity] = []
        while !paths.isEmpty {
            try Task.checkCancellation(); let path = paths.removeFirst(); guard visited.insert(path).inserted else { continue }
            for row in try await listDirectory(server: server, path: path) {
                if row.isDirectory { paths.append(row.remotePath) }
                else if row.isVideo { rows.append(IndexedMediaEntity(serverId: row.serverId, remotePath: row.remotePath, name: row.name, parentPath: row.parentPath, sizeBytes: row.sizeBytes, title: row.title, artist: row.artist, searchText: (row.name + " " + row.title + " " + row.artist).lowercased())) }
            }
            await progress(LibraryIndexStatus(isIndexing: true, indexedCount: rows.count, scannedDirs: visited.count))
        }
        await progress(LibraryIndexStatus(indexedCount: rows.count, scannedDirs: visited.count, lastIndexedAt: Date.nowMilliseconds))
        return rows
    }
    private func basicAuth(_ server: MediaServerEntity) -> String? { server.username.isEmpty && server.password.isEmpty ? nil : "Basic " + Data("\(server.username):\(server.password)".utf8).base64EncodedString() }
    public func resolveStreamEndpoint(server: MediaServerEntity, remotePath: String) async throws -> StreamEndpoint {
        if ProtocolMode.fromStorage(server.protocolMode) == .OPENLIST_AUTO, let data = try? await api(server, path: "/api/fs/get", body: ["path": normalizePath(remotePath), "password": ""]), let url = URL(string: data.string("raw_url")), ["http", "https"].contains(url.scheme ?? "") { return StreamEndpoint(url: url) }
        return StreamEndpoint(url: try webDavURL(server: server, remotePath: remotePath), headers: basicAuth(server).map { ["Authorization": $0] } ?? [:])
    }
    public func downloadFile(server: MediaServerEntity, remotePath: String, target: URL, allowedRoot: URL, onProgress: @escaping (Int, Int64, Int64, Int64) async -> Void) async throws -> URL {
        let root = allowedRoot.resolvingSymlinksInPath().standardizedFileURL, file = target.resolvingSymlinksInPath().standardizedFileURL
        guard file.path.hasPrefix(root.path + "/") else { throw NeonError.invalid("缓存路径安全校验失败") }
        try FileManager.default.createDirectory(at: file.deletingLastPathComponent(), withIntermediateDirectories: true)
        let endpoint = try await resolveStreamEndpoint(server: server, remotePath: remotePath)
        var request = try HTTPUtilities.request(url: endpoint.url, headers: endpoint.headers)
        let part = file.appendingPathExtension("part")
        var downloaded = (try? FileManager.default.attributesOfItem(atPath: part.path)[.size] as? NSNumber)?.int64Value ?? 0
        if downloaded > 0 { request.setValue("bytes=\(downloaded)-", forHTTPHeaderField: "Range") }
        let (bytes, response) = try await URLSession.shared.bytes(for: request)
        guard let response = response as? HTTPURLResponse, [200, 206].contains(response.statusCode) else { throw NeonError.invalid("缓存下载响应失败") }
        if response.statusCode != 206 { downloaded = 0; try Data().write(to: part) }
        if !FileManager.default.fileExists(atPath: part.path) { FileManager.default.createFile(atPath: part.path, contents: nil) }
        let handle = try FileHandle(forWritingTo: part); defer { try? handle.close() }
        try handle.seekToEnd()
        let total = max(0, response.expectedContentLength) + downloaded
        var buffer = Data(), tick = Date(), tickBytes = downloaded
        for try await byte in bytes {
            try Task.checkCancellation(); buffer.append(byte)
            if buffer.count >= 64 * 1024 {
                try handle.write(contentsOf: buffer); downloaded += Int64(buffer.count); buffer.removeAll(keepingCapacity: true)
                if Date().timeIntervalSince(tick) >= 0.4 {
                    let speed = Int64(Double(downloaded - tickBytes) / max(0.001, Date().timeIntervalSince(tick)))
                    await onProgress(total > 0 ? Int(min(99, downloaded * 100 / total)) : 1, downloaded, total, speed); tick = Date(); tickBytes = downloaded
                }
            }
        }
        try handle.write(contentsOf: buffer); downloaded += Int64(buffer.count); try handle.synchronize()
        guard total <= 0 || downloaded == total else { throw NeonError.invalid("下载内容被截断") }
        if FileManager.default.fileExists(atPath: file.path) { _ = try FileManager.default.replaceItemAt(file, withItemAt: part) } else { try FileManager.default.moveItem(at: part, to: file) }
        await onProgress(100, downloaded, downloaded, 0); return file
    }
    public func downloadSubtitleText(server: MediaServerEntity, remotePath: String) async throws -> String {
        let endpoint = try await resolveStreamEndpoint(server: server, remotePath: remotePath), response = try await transport.send(HTTPUtilities.request(url: endpoint.url, headers: endpoint.headers))
        try response.requireSuccess()
        if let text = String(data: response.data, encoding: .utf8) { return text.replacingOccurrences(of: "\u{FEFF}", with: "") }
        let gb = String.Encoding(rawValue: CFStringConvertEncodingToNSStringEncoding(CFStringEncoding(CFStringEncodings.GB_18030_2000.rawValue)))
        guard let text = String(data: response.data, encoding: gb) else { throw NeonError.invalid("字幕编码不受支持") }; return text
    }
}
private final class WebDavParser: NSObject, XMLParserDelegate {
    let client: OpenListWebDavClient, server: MediaServerEntity, requested: String
    var items: [RemoteMediaItem] = [], current = "", values: [String: String] = [:], collection = false
    init(client: OpenListWebDavClient, server: MediaServerEntity, requested: String) { self.client = client; self.server = server; self.requested = requested }
    func parser(_ parser: XMLParser, didStartElement name: String, namespaceURI: String?, qualifiedName: String?, attributes attributeDict: [String: String] = [:]) {
        current = name.lowercased(); if current == "response" { values = [:]; collection = false }; if current == "collection" { collection = true }
    }
    func parser(_ parser: XMLParser, foundCharacters string: String) { values[current, default: ""] += string }
    func parser(_ parser: XMLParser, didEndElement name: String, namespaceURI: String?, qualifiedName: String?) {
        defer { current = "" }
        guard name.lowercased() == "response" else { return }
        let href = (values["href"] ?? "").trimmed
        var path = href.hasPrefix("http") ? URLComponents(string: href)?.percentEncodedPath ?? href : href
        path = path.removingPercentEncoding ?? path
        let prefix = client.normalizePath(server.webDavPath)
        if prefix != "/" && (path == prefix || path.hasPrefix(prefix + "/")) { path = String(path.dropFirst(prefix.count)) }
        path = client.normalizePath(path)
        guard path != requested else { return }
        let name = (values["displayname"] ?? "").trimmed.isEmpty ? (path as NSString).lastPathComponent : values["displayname"]!.trimmed
        guard !name.isEmpty else { return }
        items.append(client.remote(server: server, path: path, name: name, directory: collection, size: Int64((values["getcontentlength"] ?? "").trimmed) ?? 0))
    }
}
