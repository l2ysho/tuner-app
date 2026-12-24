import SwiftUI

/// Title on the left and a control on the right; at accessibility text sizes the control goes below,
/// where its value fits on one line.
struct AdaptiveRow<Control: View>: View {
    let title: String
    @ViewBuilder let control: Control
    @Environment(\.dynamicTypeSize) private var typeSize

    var body: some View {
        let stacked = typeSize.isAccessibilitySize
        let layout =
            stacked ? AnyLayout(VStackLayout(alignment: .leading, spacing: 4)) : AnyLayout(HStackLayout())
        layout {
            Text(title)
                .font(Typeface.ui(17, .medium, relativeTo: .body))
                .frame(maxWidth: .infinity, alignment: .leading)
            control
        }
        .padding(.vertical, stacked ? 12 : 0)
    }
}
