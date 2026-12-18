import Foundation
import Network
import Darwin

// Only accessed on the serial listener queue; immutable snapshots cross to MainActor.
private final class LANRequestBuffer: @unchecked Sendable { var data = Data() }

public struct HTTPRequest: Sendable {
    public var method: String, path: String, query: [String: String], headers: [String: String], body: Data
    public static func parse(_ data: Data) throws -> HTTPRequest {
        guard data.count <= 1_048_576, let separator = data.range(of: Data("\r\n\r\n".utf8)), let text = String(data: data[..<separator.lowerBound], encoding: .utf8) else { throw NeonError.invalid("HTTP 请求头不完整或超限") }
        let lines = text.components(separatedBy: "\r\n"), first = lines[0].split(separator: " ")
        guard first.count == 3, first[2].hasPrefix("HTTP/1."), let components = URLComponents(string: String(first[1])) else { throw NeonError.invalid("HTTP 请求行无效") }
        var headers: [String: String] = [:]
        for line in lines.dropFirst() { guard let colon = line.firstIndex(of: ":") else { throw NeonError.invalid("HTTP 请求头无效") }; let key = String(line[..<colon]).lowercased(), value = String(line[line.index(after: colon)...]).trimmed; if headers[key] != nil && key == "content-length" { throw NeonError.invalid("重复 Content-Length") }; headers[key] = value }
        guard headers["transfer-encoding"] == nil else { throw NeonError.invalid("不支持分块请求") }
        let body = Data(data[separator.upperBound...]), length = headers["content-length"].flatMap(Int.init) ?? 0
        guard length >= 0, length <= 1_048_576, body.count == length else { throw NeonError.invalid("HTTP 正文长度不匹配") }
        return HTTPRequest(method: String(first[0]).uppercased(), path: components.path, query: Dictionary((components.queryItems ?? []).map { ($0.name, $0.value ?? "") }, uniquingKeysWith: { _, value in value }), headers: headers, body: body)
    }
    public var jsonBody: [String: Any] { (try? JSONSerialization.jsonObject(with: body)) as? [String: Any] ?? [:] }
}
public struct HTTPResponse: Sendable {
    public var status: Int, contentType: String, body: Data
    public init(status: Int = 200, json: [String: Any]) { self.status = status; contentType = "application/json; charset=utf-8"; body = (try? JSONSerialization.data(withJSONObject: json)) ?? Data("{}".utf8) }
    public init(status: Int = 200, html: String) { self.status = status; contentType = "text/html; charset=utf-8"; body = Data(html.utf8) }
    public var wireData: Data {
        let reason = [200: "OK", 204: "No Content", 400: "Bad Request", 401: "Unauthorized", 404: "Not Found", 405: "Method Not Allowed", 500: "Internal Server Error"][status] ?? "Error"
        return Data("HTTP/1.1 \(status) \(reason)\r\nContent-Type: \(contentType)\r\nContent-Length: \(body.count)\r\nConnection: close\r\nAccess-Control-Allow-Origin: *\r\nAccess-Control-Allow-Methods: GET, POST, OPTIONS\r\nAccess-Control-Allow-Headers: Content-Type, X-Room-Passcode\r\nCache-Control: no-store\r\n\r\n".utf8) + body
    }
}
@MainActor public final class LanHTTPRouter {
    private let passcode: () -> String
    private let handler: (HTTPRequest) async throws -> [String: Any]
    public init(passcode: @escaping () -> String, handler: @escaping (HTTPRequest) async throws -> [String: Any]) { self.passcode = passcode; self.handler = handler }
    public func route(_ request: HTTPRequest) async -> HTTPResponse {
        if request.method == "OPTIONS" { return HTTPResponse(status: 204, json: [:]) }
        if request.path == "/" || request.path == "/index.html" { return HTTPResponse(html: (try? String(contentsOf: Bundle.module.url(forResource: "mobile-ktv", withExtension: "html")!, encoding: .utf8)) ?? "NeonAuraPlay") }
        let expected = passcode(), supplied = request.headers["x-room-passcode"] ?? request.query["passcode"] ?? request.jsonBody["passcode"] as? String ?? ""
        if !expected.isEmpty && supplied != expected { return HTTPResponse(status: 401, json: ["ok": false, "error": "房间密码错误", "message": "请先输入正确房间密码"] ) }
        guard ["GET", "POST"].contains(request.method) else { return HTTPResponse(status: 405, json: ["error": "method not allowed"]) }
        let paths = ["/api/status", "/api/search", "/api/browse", "/api/queue", "/api/passcode", "/api/queue/add", "/api/queue/pin", "/api/queue/remove", "/api/control", "/api/singers", "/api/playlist/add", "/api/playlist/quick-order"]
        guard paths.contains(request.path) else { return HTTPResponse(status: 404, json: ["error": "not found"]) }
        do { return HTTPResponse(json: try await handler(request)) } catch { return HTTPResponse(status: 400, json: ["ok": false, "error": error.localizedDescription]) }
    }
}
@MainActor public protocol LanPlaybackBridge: AnyObject { func handleLANRequest(_ request: HTTPRequest) async throws -> [String: Any] }
@MainActor public final class LanWebKtvServer {
    public private(set) var state = LanServerState()
    public var onState: ((LanServerState) -> Void)?
    public weak var bridge: LanPlaybackBridge?
    private var listener: NWListener?
    private let queue = DispatchQueue(label: "NeonAura.LAN")
    private var guests: [String: Date] = [:]
    private var connections: [UUID: NWConnection] = [:]
    private var passcode = ""
    public init() {}
    public func updatePasscode(_ value: String) { passcode = value }
    public func start(port: Int = 8899, passcode: String = "") throws {
        stop(); self.passcode = passcode; guard let port = NWEndpoint.Port(rawValue: UInt16(clamping: port)) else { throw NeonError.invalid("LAN 端口无效") }
        let listener = try NWListener(using: .tcp, on: port); self.listener = listener
        let router = LanHTTPRouter(passcode: { [weak self] in self?.passcode ?? "" }, handler: { [weak self] request in guard let bridge = self?.bridge else { throw NeonError.unavailable("播放服务尚未就绪") }; return try await bridge.handleLANRequest(request) })
        listener.stateUpdateHandler = { [weak self] status in
            let server = self
            Task { @MainActor in
            guard let self = server else { return }
            switch status { case .ready: self.state.isRunning = true; self.state.port = Int(port.rawValue); self.state.hostIp = Self.localIPv4(); self.state.url = "http://\(self.state.hostIp):\(port.rawValue)"; self.state.statusMessage = "局域网点歌已启动"; case .failed(let error): self.state.isRunning = false; self.state.statusMessage = error.localizedDescription; default: break }; self.onState?(self.state)
        } }
        listener.newConnectionHandler = { [weak self] connection in
            let server = self
            Task { @MainActor in server?.accept(connection, router: router) }
        }
        listener.start(queue: queue)
    }
    private func accept(_ connection: NWConnection, router: LanHTTPRouter) {
        let id = UUID(); connections[id] = connection
        let buffer = LANRequestBuffer()
        let timeout = Task { @MainActor in
            do { try await Task.sleep(nanoseconds: 15_000_000_000) } catch { return }
            connection.cancel(); self.connections.removeValue(forKey: id)
        }
        @Sendable func receive() {
            connection.receive(minimumIncompleteLength: 1, maximumLength: 65536) { [weak self] bytes, _, complete, error in
                let server = self
                if let bytes { buffer.data.append(bytes) }
                let data = buffer.data
                if data.count > 1_048_576 { connection.cancel(); return }
                if let separator = data.range(of: Data("\r\n\r\n".utf8)), let header = String(data: data[..<separator.lowerBound], encoding: .utf8) {
                    let length = header.lowercased().matches("content-length:\\s*(\\d+)").first.flatMap { Int($0[1]) } ?? 0
                    if data.count >= separator.upperBound + length {
                        Task { @MainActor in
                            let response: HTTPResponse
                            do {
                                let request = try HTTPRequest.parse(data)
                                if let self = server {
                                    let name = request.query["user"] ?? request.jsonBody["user"] as? String ?? request.jsonBody["username"] as? String ?? String(describing: connection.endpoint)
                                    self.guests[name] = Date(); self.guests = self.guests.filter { Date().timeIntervalSince($0.value) < 1800 }; self.state.guestCount = self.guests.count; self.onState?(self.state)
                                }
                                response = await router.route(request)
                            } catch { response = HTTPResponse(status: 400, json: ["error": error.localizedDescription]) }
                            timeout.cancel(); connection.send(content: response.wireData, completion: .contentProcessed { _ in connection.cancel() }); server?.connections.removeValue(forKey: id)
                        }; return
                    }
                }
                if complete || error != nil { timeout.cancel(); connection.cancel(); Task { @MainActor in server?.connections.removeValue(forKey: id) } } else { receive() }
            }
        }
        connection.start(queue: queue); receive()
    }
    public func stop() { listener?.cancel(); listener = nil; connections.values.forEach { $0.cancel() }; connections.removeAll(); state.isRunning = false; onState?(state) }
    public static func localIPv4() -> String {
        var pointer: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&pointer) == 0 else { return "127.0.0.1" }; defer { freeifaddrs(pointer) }
        var current = pointer, fallback = "127.0.0.1"
        while let row = current {
            defer { current = row.pointee.ifa_next }
            guard let address = row.pointee.ifa_addr, address.pointee.sa_family == UInt8(AF_INET), row.pointee.ifa_flags & UInt32(IFF_LOOPBACK) == 0 else { continue }
            var host = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            if getnameinfo(address, socklen_t(address.pointee.sa_len), &host, socklen_t(host.count), nil, 0, NI_NUMERICHOST) == 0 {
                let ip = String(cString: host); if String(cString: row.pointee.ifa_name) == "en0" { return ip }; fallback = ip
            }
        }
        return fallback
    }
}
