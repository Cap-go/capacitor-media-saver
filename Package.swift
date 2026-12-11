// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "CapgoCapacitorMediaSaver",
    platforms: [.iOS(.v16)],
    products: [
        .library(
            name: "CapgoCapacitorMediaSaver",
            targets: ["MediaSaverPlugin"])
    ],
    dependencies: [
        .package(url: "https://github.com/ionic-team/capacitor.git", from: "9.0.0")
    ],
    targets: [
        .target(
            name: "MediaSaverPlugin",
            dependencies: [
                .product(name: "Capacitor", package: "capacitor")
            ],
            path: "ios/Sources/MediaSaverPlugin"),
        .testTarget(
            name: "MediaSaverPluginTests",
            dependencies: ["MediaSaverPlugin"],
            path: "ios/Tests/MediaSaverPluginTests")
    ]
)
