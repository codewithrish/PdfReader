// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "OneAppKit",
    defaultLocalization: "en",
    platforms: [.iOS(.v17), .macOS(.v14)],
    products: [.library(name: "OneAppKit", targets: ["OneAppKit"])],
    dependencies: [.package(url: "https://github.com/weichsel/ZIPFoundation.git", exact: "0.9.20")],
    targets: [
        .binaryTarget(name: "OneAppShared", path: "Frameworks/OneAppShared.xcframework"),
        .target(
            name: "OneAppKit",
            dependencies: [
                "OneAppShared",
                .product(name: "ZIPFoundation", package: "ZIPFoundation"),
            ],
            resources: [.process("Fonts"), .process("Resources")]
        ),
        .testTarget(
            name: "OneAppKitTests",
            dependencies: ["OneAppKit", "OneAppShared"]
        ),
    ]
)
