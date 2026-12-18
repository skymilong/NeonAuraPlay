// swift-tools-version: 5.10
import PackageDescription

let package = Package(
    name: "NeonAuraCore",
    platforms: [.macOS(.v13), .iOS(.v16)],
    products: [.library(name: "NeonAuraCore", targets: ["NeonAuraCore"]), .executable(name: "NeonAuraCoreVerification", targets: ["NeonAuraCoreVerification"])],
    targets: [
        .target(name: "CNeonSupport", linkerSettings: [.linkedLibrary("z")]),
        .target(name: "NeonAuraCore", dependencies: ["CNeonSupport"], resources: [.process("Resources")]),
        .executableTarget(name: "NeonAuraCoreVerification", dependencies: ["NeonAuraCore"]),
        .testTarget(name: "NeonAuraCoreTests", dependencies: ["NeonAuraCore"])
    ]
)
