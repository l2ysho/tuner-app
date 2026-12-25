import SnapshotTesting
import SwiftUI
import Testing
import TunerUI

/// Reference images live in __Snapshots__ next to this file. Record new ones with
/// `just record-snapshots`; failure diffs land in artifacts/snapshots/.
@MainActor
@Suite
struct TunerSnapshotTests {
    @Test(arguments: TunerPreview.State.allCases, [UIUserInterfaceStyle.light, .dark])
    func mainScreen(_ state: TunerPreview.State, _ style: UIUserInterfaceStyle) {
        assertSnapshot(
            of: TunerPreview(state),
            as: .image(
                perceptualPrecision: 0.98, layout: .fixed(width: 402, height: 874),
                traits: UITraitCollection { traits in
                    traits.displayScale = 2
                    traits.userInterfaceStyle = style
                }),
            named: style == .dark ? "\(state.rawValue)-dark" : state.rawValue)
    }

    enum Size: String, CaseIterable, Sendable {
        case iPadPortrait, iPadLandscape, iPadSmallWindow

        var points: CGSize {
            switch self {
            case .iPadPortrait: CGSize(width: 1032, height: 1376)
            case .iPadLandscape: CGSize(width: 1376, height: 1032)
            case .iPadSmallWindow: CGSize(width: 375, height: 486)
            }
        }
    }

    @Test(arguments: Size.allCases)
    func largeScreens(_ size: Size) {
        assertSnapshot(
            of: TunerPreview(.flat),
            as: .image(
                perceptualPrecision: 0.98, layout: .fixed(width: size.points.width, height: size.points.height),
                traits: UITraitCollection(displayScale: 1)),
            named: size.rawValue)
    }

    @Test func largestText() {
        assertSnapshot(
            of: TunerPreview(.halfStepDown).dynamicTypeSize(.accessibility5),
            as: .image(
                perceptualPrecision: 0.98, layout: .fixed(width: 402, height: 874),
                traits: UITraitCollection(displayScale: 2)),
            named: "accessibility5")
    }
}
