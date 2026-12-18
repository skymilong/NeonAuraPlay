import SwiftUI
import UIKit

struct AlbumBloomPalette: Equatable {
    let baseTop: Color
    let baseBottom: Color
    let primaryGlow: Color
    let secondaryGlow: Color
    let accentGlow: Color
}

enum AlbumArtColorExtractor {
    private static let cache = NSCache<NSString, PaletteBox>()

    private final class PaletteBox: NSObject {
        let palette: AlbumBloomPalette
        init(_ palette: AlbumBloomPalette) { self.palette = palette }
    }

    static func loadPalette(urlString: String?, authHeader: String?) async -> (UIImage?, AlbumBloomPalette?) {
        guard let urlString, !urlString.isEmpty else { return (nil, nil) }
        let key = "\(urlString)|\(authHeader ?? "")" as NSString
        let image = await AuthenticatedArtworkCache.shared.load(urlString: urlString, authHeader: authHeader)
        if let cached = cache.object(forKey: key) {
            return (image, cached.palette)
        }
        guard let image else { return (nil, nil) }
        let palette = await Task.detached(priority: .userInitiated) {
            extractFromUIImage(image)
        }.value
        if let palette {
            cache.setObject(PaletteBox(palette), forKey: key)
        }
        return (image, palette)
    }

    static func extractFromUIImage(_ image: UIImage) -> AlbumBloomPalette? {
        guard let cgImage = image.cgImage else { return nil }
        let side = 32
        let bytesPerRow = side * 4
        var pixels = [UInt8](repeating: 0, count: side * bytesPerRow)
        let colorSpace = CGColorSpaceCreateDeviceRGB()
        guard let context = CGContext(
            data: &pixels,
            width: side,
            height: side,
            bitsPerComponent: 8,
            bytesPerRow: bytesPerRow,
            space: colorSpace,
            bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
        ) else {
            return nil
        }
        context.interpolationQuality = .low
        context.draw(cgImage, in: CGRect(x: 0, y: 0, width: side, height: side))

        let binCount = 24
        var binWeight = [Double](repeating: 0, count: binCount)
        var binR = [Double](repeating: 0, count: binCount)
        var binG = [Double](repeating: 0, count: binCount)
        var binB = [Double](repeating: 0, count: binCount)

        var totalPixels = 0
        var sumR = 0.0, sumG = 0.0, sumB = 0.0

        for y in 0..<side {
            for x in 0..<side {
                let offset = y * bytesPerRow + x * 4
                let a = Double(pixels[offset + 3]) / 255.0
                if a < 0.25 { continue }
                let r = Double(pixels[offset]) / 255.0
                let g = Double(pixels[offset + 1]) / 255.0
                let b = Double(pixels[offset + 2]) / 255.0
                totalPixels += 1
                sumR += r; sumG += g; sumB += b

                let (h, s, v) = rgbToHsv(r: r, g: g, b: b)
                if s >= 0.14 && v >= 0.10 && v <= 0.96 {
                    let bin = min(binCount - 1, max(0, Int((h / 360.0) * Double(binCount))))
                    let lumComfort = max(0.25, 1.0 - abs(v - 0.56) * 0.75)
                    let weight = (0.35 + s * s * 2.2) * lumComfort
                    binWeight[bin] += weight
                    binR[bin] += r * weight
                    binG[bin] += g * weight
                    binB[bin] += b * weight
                }
            }
        }

        guard totalPixels > 0 else { return nil }
        let avgRGB = (sumR / Double(totalPixels), sumG / Double(totalPixels), sumB / Double(totalPixels))

        var bestBin = -1
        var bestWeight = 0.0
        for i in 0..<binCount where binWeight[i] > bestWeight {
            bestWeight = binWeight[i]
            bestBin = i
        }

        let primaryRaw: (Double, Double, Double)
        if bestBin >= 0 && bestWeight > 0.25 {
            primaryRaw = (binR[bestBin] / bestWeight, binG[bestBin] / bestWeight, binB[bestBin] / bestWeight)
        } else {
            primaryRaw = avgRGB
        }

        var secondBin = -1
        var secondWeight = 0.0
        if bestBin >= 0 {
            for i in 0..<binCount {
                let dist = min(abs(i - bestBin), binCount - abs(i - bestBin))
                if dist >= 2 && binWeight[i] > secondWeight {
                    secondWeight = binWeight[i]
                    secondBin = i
                }
            }
        }

        let secondaryRaw: (Double, Double, Double)
        if secondBin >= 0 && secondWeight > bestWeight * 0.16 {
            secondaryRaw = (binR[secondBin] / secondWeight, binG[secondBin] / secondWeight, binB[secondBin] / secondWeight)
        } else {
            secondaryRaw = shiftHue(primaryRaw, deltaDeg: 32)
        }
        let accentRaw = shiftHue(secondaryRaw, deltaDeg: -22)

        return AlbumBloomPalette(
            baseTop: tuneAtmosphereColor(primaryRaw, minSat: 0.22, maxSat: 0.52, targetVal: 0.22),
            baseBottom: tuneAtmosphereColor(secondaryRaw, minSat: 0.20, maxSat: 0.45, targetVal: 0.10),
            primaryGlow: tuneAtmosphereColor(primaryRaw, minSat: 0.36, maxSat: 0.78, targetVal: 0.56),
            secondaryGlow: tuneAtmosphereColor(secondaryRaw, minSat: 0.34, maxSat: 0.74, targetVal: 0.48),
            accentGlow: tuneAtmosphereColor(accentRaw, minSat: 0.30, maxSat: 0.70, targetVal: 0.44)
        )
    }

    private static func rgbToHsv(r: Double, g: Double, b: Double) -> (Double, Double, Double) {
        let maxV = max(r, max(g, b))
        let minV = min(r, min(g, b))
        let delta = maxV - minV
        var h = 0.0
        if delta > 0.0001 {
            if maxV == r {
                h = 60.0 * (((g - b) / delta).truncatingRemainder(dividingBy: 6.0))
            } else if maxV == g {
                h = 60.0 * (((b - r) / delta) + 2.0)
            } else {
                h = 60.0 * (((r - g) / delta) + 4.0)
            }
            if h < 0 { h += 360.0 }
        }
        let s = maxV > 0.0001 ? (delta / maxV) : 0.0
        return (h, s, maxV)
    }

    private static func hsvToRgb(h: Double, s: Double, v: Double) -> (Double, Double, Double) {
        let c = v * s
        let hh = ((h.truncatingRemainder(dividingBy: 360.0)) + 360.0).truncatingRemainder(dividingBy: 360.0) / 60.0
        let x = c * (1.0 - abs(hh.truncatingRemainder(dividingBy: 2.0) - 1.0))
        let m = v - c
        let (r1, g1, b1): (Double, Double, Double)
        switch Int(hh) {
        case 0: (r1, g1, b1) = (c, x, 0)
        case 1: (r1, g1, b1) = (x, c, 0)
        case 2: (r1, g1, b1) = (0, c, x)
        case 3: (r1, g1, b1) = (0, x, c)
        case 4: (r1, g1, b1) = (x, 0, c)
        default: (r1, g1, b1) = (c, 0, x)
        }
        return (r1 + m, g1 + m, b1 + m)
    }

    private static func shiftHue(_ rgb: (Double, Double, Double), deltaDeg: Double) -> (Double, Double, Double) {
        let (h, s, v) = rgbToHsv(r: rgb.0, g: rgb.1, b: rgb.2)
        return hsvToRgb(h: h + deltaDeg, s: s, v: v)
    }

    private static func tuneAtmosphereColor(
        _ rgb: (Double, Double, Double),
        minSat: Double,
        maxSat: Double,
        targetVal: Double
    ) -> Color {
        let (h, s, v) = rgbToHsv(r: rgb.0, g: rgb.1, b: rgb.2)
        let tunedS = s < 0.08 ? min(s, 0.12) : min(maxSat, max(minSat, s * 1.15))
        let tunedV = min(targetVal * 1.18, max(targetVal * 0.72, v * 0.35 + targetVal * 0.65))
        let out = hsvToRgb(h: h, s: tunedS, v: tunedV)
        return Color(.sRGB, red: out.0, green: out.1, blue: out.2, opacity: 1.0)
    }
}

struct AlbumAmbientBloomBackdrop: View {
    @Environment(\.neonTheme) private var theme
    let imageUrl: String?
    var authHeader: String? = nil
    let isPlaying: Bool
    var onPaletteChanged: ((AlbumBloomPalette?) -> Void)? = nil

    @State private var artworkImage: UIImage?
    @State private var palette: AlbumBloomPalette?

    private var requestKey: String { "\(imageUrl ?? "")|\(authHeader ?? "")" }

    var body: some View {
        let baseTop = palette?.baseTop ?? Color(hex: "#191C28")
        let baseBottom = palette?.baseBottom ?? Color(hex: "#0D0F16")
        let primaryGlow = palette?.primaryGlow ?? theme.accent.opacity(0.65)
        let secondaryGlow = palette?.secondaryGlow ?? theme.secondary.opacity(0.55)
        let accentGlow = palette?.accentGlow ?? theme.tertiary.opacity(0.42)
        let hasBloom = palette != nil

        ZStack {
            LinearGradient(
                colors: [baseTop, baseBottom],
                startPoint: .top,
                endPoint: .bottom
            )
            .animation(.easeInOut(duration: 0.85), value: palette)

            if let artworkImage {
                Image(uiImage: artworkImage)
                    .resizable()
                    .scaledToFill()
                    .scaleEffect(1.32)
                    .blur(radius: 68)
                    .opacity(hasBloom ? 0.34 : 0.22)
                    .transition(.opacity.animation(.easeInOut(duration: 0.7)))
            }

            TimelineView(.animation(minimumInterval: 1.0 / 24.0, paused: !isPlaying)) { context in
                let t = context.date.timeIntervalSinceReferenceDate
                let angle = (t / 16.0) * 2.0 * .pi
                let amp: CGFloat = isPlaying ? 1.0 : 0.0

                Canvas { ctx, size in
                    let w = size.width
                    let h = size.height
                    let maxDim = max(w, h)
                    let dx = CGFloat(cos(angle)) * w * 0.055 * amp
                    let dy = CGFloat(sin(angle)) * h * 0.045 * amp

                    func drawOrb(center: CGPoint, radius: CGFloat, color: Color, alpha: Double) {
                        let rect = CGRect(x: center.x - radius, y: center.y - radius, width: radius * 2, height: radius * 2)
                        ctx.fill(
                            Path(ellipseIn: rect),
                            with: .radialGradient(
                                Gradient(colors: [
                                    color.opacity(alpha),
                                    color.opacity(alpha * 0.32),
                                    .clear
                                ]),
                                center: center,
                                startRadius: 0,
                                endRadius: radius
                            )
                        )
                    }

                    let bloomFactor = hasBloom ? 1.0 : 0.58
                    drawOrb(center: CGPoint(x: w * 0.22 + dx, y: h * 0.20 + dy), radius: maxDim * 0.72, color: primaryGlow, alpha: 0.68 * bloomFactor)
                    drawOrb(center: CGPoint(x: w * 0.82 - dx, y: h * 0.44 - dy), radius: maxDim * 0.68, color: secondaryGlow, alpha: 0.60 * bloomFactor)
                    drawOrb(center: CGPoint(x: w * 0.50 + dy * 0.5, y: h * 0.40 - dx * 0.5), radius: maxDim * 0.52, color: accentGlow, alpha: 0.40 * bloomFactor)
                    drawOrb(center: CGPoint(x: w * 0.26 - dx * 0.6, y: h * 0.86 + dy * 0.6), radius: maxDim * 0.58, color: primaryGlow, alpha: 0.38 * bloomFactor)
                }
            }

            LinearGradient(
                colors: [
                    Color.black.opacity(hasBloom ? 0.24 : 0.52),
                    Color.black.opacity(hasBloom ? 0.32 : 0.62),
                    Color.black.opacity(hasBloom ? 0.62 : 0.82)
                ],
                startPoint: .top,
                endPoint: .bottom
            )
        }
        .ignoresSafeArea()
        .task(id: requestKey) {
            let (img, extracted) = await AlbumArtColorExtractor.loadPalette(urlString: imageUrl, authHeader: authHeader)
            if !Task.isCancelled {
                withAnimation(.easeInOut(duration: 0.75)) {
                    artworkImage = img
                    palette = extracted
                }
                onPaletteChanged?(extracted)
            }
        }
    }
}
