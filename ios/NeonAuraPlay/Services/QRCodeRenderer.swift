import UIKit
import CoreImage.CIFilterBuiltins

struct QRCodeRenderer {
    static func image(for text: String, size: CGFloat = 256) -> UIImage? {
        let filter = CIFilter.qrCodeGenerator(); filter.message = Data(text.utf8); filter.correctionLevel = "M"
        guard let output = filter.outputImage else { return nil }
        let scale = max(1, floor(size / output.extent.width)), transformed = output.transformed(by: CGAffineTransform(scaleX: scale, y: scale))
        guard let image = CIContext().createCGImage(transformed, from: transformed.extent) else { return nil }; return UIImage(cgImage: image)
    }
}
