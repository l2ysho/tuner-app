import Foundation

/// Phone: dial 350 pt, keys full width. Wider screens: dial ≈ 62 % (≤ 520), keys ≈ 74 % (≤ 620).
public struct ScreenLayout: Sendable, Equatable {
    public let dialWidth: CGFloat
    public let keysWidth: CGFloat
    public let keyHeight: CGFloat
    /// iPad and an open iPhone Duo.
    public let isWide: Bool
    public var dialScale: CGFloat { dialWidth / 350 }

    public init(width: CGFloat) {
        isWide = width >= 600
        if !isWide {
            // The first layout pass can propose zero width.
            keysWidth = max(0, width - 40)
            dialWidth = min(350, keysWidth)
            keyHeight = 64
        } else {
            dialWidth = min(width * 0.62, 520)
            keysWidth = min(width * 0.74, 620)
            keyHeight = 72
        }
    }
}
