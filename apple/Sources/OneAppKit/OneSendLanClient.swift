import Foundation
import Network
import OneAppShared

struct OneSendLanResponse: Sendable {
    let status: Int
    let body: String
}

func requestOneSend(
    host: String, port: Int, method: String, path: String, body: Data,
    session: String? = nil, timeout: TimeInterval = 30
) async throws -> OneSendLanResponse {
    guard OneSendProtocol.shared.isLocalIPv4(value: host), let value = UInt16(exactly: port),
          let networkPort = NWEndpoint.Port(rawValue: value), value > 0 else {
        throw URLError(.badURL)
    }
    var headers = "\(method) \(path) HTTP/1.1\r\nHost: \(host):\(port)\r\nConnection: close\r\nContent-Length: \(body.count)\r\n"
    if let session { headers += "X-OneSend-Session: \(session)\r\n" }
    var request = Data((headers + "\r\n").utf8)
    request.append(body)
    let exchange = OneSendLanExchange(
        connection: NWConnection(host: NWEndpoint.Host(host), port: networkPort, using: .tcp),
        request: request
    )
    return try await withTaskCancellationHandler {
        try await withCheckedThrowingContinuation { exchange.start($0, timeout: timeout) }
    } onCancel: {
        exchange.cancel()
    }
}

// All mutable properties are accessed only on the exchange's serial queue.
private final class OneSendLanExchange: @unchecked Sendable {
    private let queue = DispatchQueue(label: "OneSend HTTP request")
    private let connection: NWConnection
    private let request: Data
    private var continuation: CheckedContinuation<OneSendLanResponse, Error>?
    private var received = Data()
    private var cancelled = false

    init(connection: NWConnection, request: Data) {
        self.connection = connection
        self.request = request
    }

    func start(_ reply: CheckedContinuation<OneSendLanResponse, Error>, timeout: TimeInterval) {
        queue.async {
            if self.cancelled {
                reply.resume(throwing: CancellationError())
                return
            }
            self.continuation = reply
            self.connection.stateUpdateHandler = { [self] state in
                switch state {
                case .ready:
                    connection.send(content: request, completion: .contentProcessed { [self] error in
                        if let error { finish(.failure(error)) } else { readNext() }
                    })
                case .failed(let error):
                    finish(.failure(error))
                case .cancelled:
                    finish(.failure(CancellationError()))
                default:
                    break
                }
            }
            self.connection.start(queue: self.queue)
            self.queue.asyncAfter(deadline: .now() + timeout) { [weak self] in
                self?.finish(.failure(URLError(.timedOut)))
            }
        }
    }

    func cancel() {
        queue.async {
            self.cancelled = true
            self.finish(.failure(CancellationError()))
        }
    }

    private func readNext() {
        guard continuation != nil else { return }
        connection.receive(minimumIncompleteLength: 1, maximumLength: 65_536) { [self] data, _, ended, error in
            if let error { finish(.failure(error)); return }
            if let data { received.append(data) }
            if let boundary = received.range(of: Data("\r\n\r\n".utf8)), boundary.lowerBound < 16_384 {
                let header = String(decoding: received.prefix(boundary.lowerBound), as: UTF8.self)
                let lines = header.components(separatedBy: "\r\n")
                let status = lines.first?.split(separator: " ").dropFirst().first.flatMap { Int($0) }
                let size = lines.first { $0.lowercased().hasPrefix("content-length:") }
                    .flatMap { Int($0.dropFirst("content-length:".count).trimmingCharacters(in: .whitespaces)) }
                guard let status, let size, (0...Int(OneSendProtocol.shared.MAX_CONTROL_BYTES)).contains(size) else {
                    finish(.failure(URLError(.badServerResponse)))
                    return
                }
                if received.count >= boundary.upperBound + size {
                    let body = String(decoding: received.dropFirst(boundary.upperBound).prefix(size), as: UTF8.self)
                    finish(.success(OneSendLanResponse(status: status, body: body)))
                    return
                }
            } else if received.count >= 16_384 {
                finish(.failure(URLError(.badServerResponse)))
                return
            }
            if ended {
                finish(.failure(URLError(.networkConnectionLost)))
            } else {
                readNext()
            }
        }
    }

    private func finish(_ result: Result<OneSendLanResponse, Error>) {
        guard let reply = continuation else { return }
        continuation = nil
        connection.stateUpdateHandler = nil
        connection.cancel()
        reply.resume(with: result)
    }
}
