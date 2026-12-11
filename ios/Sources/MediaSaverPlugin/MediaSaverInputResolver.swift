import Foundation

public enum MediaSaverError: LocalizedError {
    case missingPath
    case invalidInput(String)
    case fileNotFound(String)
    case permissionDenied
    case albumNotFound(String)
    case missingAlbumName
    case saveFailed(String)

    public var errorDescription: String? {
        switch self {
        case .missingPath:
            return "Media path is required."
        case .invalidInput(let detail):
            return "Invalid media input: \(detail)"
        case .fileNotFound(let path):
            return "Media file not found at path: \(path)"
        case .permissionDenied:
            return "Photo library permission was denied."
        case .albumNotFound(let identifier):
            return "Photo album not found: \(identifier)"
        case .missingAlbumName:
            return "Album name is required."
        case .saveFailed(let detail):
            return "Failed to save media: \(detail)"
        }
    }
}

public struct SavedMediaInfo {
    public let identifier: String
    public let uri: String
    public let filePath: String
}

public struct MediaAlbumInfo {
    public let identifier: String
    public let name: String
}

public enum MediaKind {
    case photo
    case video
    case gif

    var defaultExtension: String {
        switch self {
        case .photo:
            return "jpg"
        case .video:
            return "mp4"
        case .gif:
            return "gif"
        }
    }
}

struct ResolvedSourceFile {
    let url: URL
    let isTemporary: Bool
    let resolvedName: String
}

enum MediaSaverInputResolver {
    private static let mimeToExtension: [String: String] = [
        "image/jpeg": "jpg",
        "image/jpg": "jpg",
        "image/png": "png",
        "image/gif": "gif",
        "image/webp": "webp",
        "image/heic": "heic",
        "image/heif": "heif",
        "video/mp4": "mp4",
        "video/quicktime": "mov",
        "video/webm": "webm"
    ]

    static func sanitizeFileName(_ requestedName: String?, defaultExtension: String) -> String {
        let cleaned = requestedName?
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .replacingOccurrences(of: "/", with: "_")
            .replacingOccurrences(of: "\\", with: "_")
            .replacingOccurrences(of: "..", with: "_") ?? ""

        if cleaned.isEmpty {
            return "media-\(UUID().uuidString.lowercased()).\(defaultExtension)"
        }

        if cleaned.contains(".") {
            return cleaned
        }

        return "\(cleaned).\(defaultExtension)"
    }

    static func decodeDataPayload(
        from rawPath: String,
        defaultExtension: String
    ) -> (data: Data, fileExtension: String)? {
        if rawPath.hasPrefix("data:") {
            guard let commaIndex = rawPath.firstIndex(of: ",") else {
                return nil
            }
            let headerStart = rawPath.index(rawPath.startIndex, offsetBy: 5)
            let header = String(rawPath[headerStart..<commaIndex])
            let mimeType = header.split(separator: ";").first.map(String.init)?.lowercased() ?? ""
            let payload = String(rawPath[rawPath.index(after: commaIndex)...])
            guard let data = Data(base64Encoded: payload, options: .ignoreUnknownCharacters), !data.isEmpty else {
                return nil
            }
            let ext = mimeToExtension[mimeType] ?? sniffExtension(from: data) ?? defaultExtension
            return (data, ext)
        }

        if !rawPath.hasPrefix("file://"), !rawPath.hasPrefix("/") {
            if let data = Data(base64Encoded: rawPath, options: .ignoreUnknownCharacters), !data.isEmpty {
                let ext = sniffExtension(from: data) ?? defaultExtension
                return (data, ext)
            }
        }

        return nil
    }

    static func sniffExtension(from data: Data) -> String? {
        let bytes = [UInt8](data.prefix(12))
        if hasPrefix(bytes, [0xFF, 0xD8, 0xFF]) {
            return "jpg"
        }
        if hasPrefix(bytes, [0x89, 0x50, 0x4E, 0x47]) {
            return "png"
        }
        if hasPrefix(bytes, [0x47, 0x49, 0x46, 0x38]) {
            return "gif"
        }
        if isWebP(bytes) {
            return "webp"
        }
        if bytes.count >= 8 && Array(bytes[4..<8]) == [0x66, 0x74, 0x79, 0x70] {
            return "mp4"
        }
        return nil
    }

    static func resolveSourceFile(
        rawPath: String,
        kind: MediaKind,
        fileName: String?
    ) throws -> ResolvedSourceFile {
        if let decoded = decodeDataPayload(from: rawPath, defaultExtension: kind.defaultExtension) {
            let ext = kind == .gif ? "gif" : decoded.fileExtension
            let resolvedName = sanitizeFileName(fileName, defaultExtension: ext)
            let tempUrl = try writeTempFile(data: decoded.data, fileName: resolvedName)
            return ResolvedSourceFile(url: tempUrl, isTemporary: true, resolvedName: resolvedName)
        }

        let sourceUrl = try resolveFileUrl(from: rawPath)
        guard FileManager.default.fileExists(atPath: sourceUrl.path) else {
            throw MediaSaverError.fileNotFound(sourceUrl.path)
        }

        let sourceExt = sourceUrl.pathExtension.isEmpty ? kind.defaultExtension : sourceUrl.pathExtension
        let customName = fileName?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""

        if !customName.isEmpty {
            let resolvedName = sanitizeFileName(customName, defaultExtension: sourceExt)
            let copiedUrl = try copyToTempFile(from: sourceUrl, fileName: resolvedName)
            return ResolvedSourceFile(url: copiedUrl, isTemporary: true, resolvedName: resolvedName)
        }

        return ResolvedSourceFile(url: sourceUrl, isTemporary: false, resolvedName: sourceUrl.lastPathComponent)
    }

    static func cleanupTempFile(_ resolved: ResolvedSourceFile) {
        guard resolved.isTemporary else { return }
        let parentDir = resolved.url.deletingLastPathComponent()
        try? FileManager.default.removeItem(at: parentDir)
    }

    private static func hasPrefix(_ bytes: [UInt8], _ signature: [UInt8]) -> Bool {
        guard bytes.count >= signature.count else { return false }
        return Array(bytes.prefix(signature.count)) == signature
    }

    private static func isWebP(_ bytes: [UInt8]) -> Bool {
        guard bytes.count >= 12 else { return false }
        let riff: [UInt8] = [0x52, 0x49, 0x46, 0x46]
        let webp: [UInt8] = [0x57, 0x45, 0x42, 0x50]
        return Array(bytes[0..<4]) == riff && Array(bytes[8..<12]) == webp
    }

    private static func resolveFileUrl(from rawPath: String) throws -> URL {
        if rawPath.hasPrefix("file://") {
            if let parsed = URL(string: rawPath), parsed.isFileURL {
                return parsed
            }
            let stripped = String(rawPath.dropFirst("file://".count))
            let unescaped = stripped.removingPercentEncoding ?? stripped
            return URL(fileURLWithPath: unescaped)
        }

        if rawPath.hasPrefix("/") {
            return URL(fileURLWithPath: rawPath)
        }

        throw MediaSaverError.invalidInput("Unsupported path or invalid base64 payload.")
    }

    private static func createTempDirectory() throws -> URL {
        let tempDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("capgo-media-saver-\(UUID().uuidString)", isDirectory: true)
        try FileManager.default.createDirectory(at: tempDir, withIntermediateDirectories: true)
        return tempDir
    }

    private static func writeTempFile(data: Data, fileName: String) throws -> URL {
        let tempDir = try createTempDirectory()
        let tempUrl = tempDir.appendingPathComponent(fileName)
        try data.write(to: tempUrl, options: .atomic)
        return tempUrl
    }

    private static func copyToTempFile(from sourceUrl: URL, fileName: String) throws -> URL {
        let tempDir = try createTempDirectory()
        let copiedUrl = tempDir.appendingPathComponent(fileName)
        try FileManager.default.copyItem(at: sourceUrl, to: copiedUrl)
        return copiedUrl
    }
}
