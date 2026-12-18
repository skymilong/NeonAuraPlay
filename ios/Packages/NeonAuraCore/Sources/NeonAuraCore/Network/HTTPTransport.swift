import Foundation

public struct HTTPResult {
    public var data: Data
    public var status: Int
    public var headers: [String: String]
    public init(data: Data, status: Int = 200, headers: [String: String] = [:]) { self.data = data; self.status = status; self.headers = headers }
    public func requireSuccess() throws { guard (200..<300).contains(status) else { throw NeonError.http(status) } }
    public func json() throws -> [String: Any] { try JSONSerialization.jsonObject(with: data) as? [String: Any] ?? [:] }
}
public protocol HTTPTransport { func send(_ request: URLRequest) async throws -> HTTPResult }
public final class URLSessionTransport: HTTPTransport {
    private let session: URLSession
    public init(session: URLSession = .shared) { self.session = session }
    public func send(_ request: URLRequest) async throws -> HTTPResult {
        let (data, response) = try await session.data(for: request)
        guard let response = response as? HTTPURLResponse else { throw NeonError.invalid("无效 HTTP 响应") }
        return HTTPResult(data: data, status: response.statusCode, headers: Dictionary(response.allHeaderFields.compactMap { key, value in (key as? String).map { ($0.lowercased(), String(describing: value)) } }, uniquingKeysWith: { _, new in new }))
    }
}
public enum HTTPUtilities {
    public static func url(base: String, path: String, query: [String: String] = [:]) throws -> URL {
        guard var components = URLComponents(string: base.trimmed.trimmingCharacters(in: CharacterSet(charactersIn: "/"))), ["http", "https"].contains(components.scheme?.lowercased() ?? ""), components.host != nil else { throw NeonError.invalid("地址需以 http:// 或 https:// 开头") }
        components.path = components.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")).isEmpty ? path : "/" + components.path.trimmingCharacters(in: CharacterSet(charactersIn: "/")) + (path.hasPrefix("/") ? path : "/" + path)
        if !query.isEmpty { components.queryItems = query.keys.sorted().map { URLQueryItem(name: $0, value: query[$0]) } }
        guard let url = components.url else { throw NeonError.invalid("URL 无效") }
        return url
    }
    public static func request(url: URL, method: String = "GET", json: [String: Any]? = nil, headers: [String: String] = [:]) throws -> URLRequest {
        var request = URLRequest(url: url); request.httpMethod = method; request.timeoutInterval = 45
        for (key, value) in headers { request.setValue(value, forHTTPHeaderField: key) }
        if let json { request.httpBody = try JSONSerialization.data(withJSONObject: json); request.setValue("application/json", forHTTPHeaderField: "Content-Type") }
        return request
    }
}
extension Dictionary where Key == String, Value == Any {
    func string(_ key: String, _ fallback: String = "") -> String { self[key] as? String ?? fallback }
    func int(_ key: String) -> Int { (self[key] as? NSNumber)?.intValue ?? 0 }
    func int64(_ key: String) -> Int64 { (self[key] as? NSNumber)?.int64Value ?? 0 }
    func object(_ key: String) -> [String: Any] { self[key] as? [String: Any] ?? [:] }
    func array(_ key: String) -> [[String: Any]] { self[key] as? [[String: Any]] ?? [] }
}
