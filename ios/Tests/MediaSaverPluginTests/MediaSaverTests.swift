import XCTest
@testable import MediaSaverPlugin

class MediaSaverTests: XCTestCase {
    func testGetPluginVersion() {
        let implementation = MediaSaver()
        let result = implementation.getPluginVersion()

        XCTAssertEqual("9.0.0", result)
    }

    func testDecodeDataUrlGif() {
        let implementation = MediaSaver()
        let gifBase64 = "R0lGODlhAQABAIAAAAAAAP///yH5BAEAAAAALAAAAAABAAEAAAIBRAA7"
        let decoded = implementation.decodeDataPayload(
            from: "data:image/gif;base64,\(gifBase64)",
            defaultExtension: "gif"
        )

        XCTAssertNotNil(decoded)
        XCTAssertEqual(decoded?.fileExtension, "gif")
        XCTAssertGreaterThan(decoded?.data.count ?? 0, 0)
    }

    func testDecodePlainBase64PngSniffsExtension() {
        let implementation = MediaSaver()
        let pngBase64 = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII="
        let decoded = implementation.decodeDataPayload(
            from: pngBase64,
            defaultExtension: "jpg"
        )

        XCTAssertNotNil(decoded)
        XCTAssertEqual(decoded?.fileExtension, "png")
    }

    func testSanitizeFileNameAppendsDefaultExtension() {
        let implementation = MediaSaver()
        XCTAssertEqual(
            implementation.sanitizeFileName("holiday/photo", defaultExtension: "jpg"),
            "holiday_photo.jpg"
        )
        XCTAssertEqual(
            implementation.sanitizeFileName("clip.mp4", defaultExtension: "mp4"),
            "clip.mp4"
        )
    }
}
