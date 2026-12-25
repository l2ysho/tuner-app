import SwiftUI
import TunerCore

struct TunerScreen: View {
    @Bindable var model: TunerModel
    @State private var sheet: Sheet?
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    enum Sheet: String, Identifiable {
        case tuning, settings
        var id: String { rawValue }
    }

    var body: some View {
        let display = model.display
        GeometryReader { proxy in
            // On an open iPhone Duo the status column insets one side only; balance it so the dial
            // sits in the middle of the display. A closed one has no room to spare.
            let inset = proxy.safeAreaInsets
            let skew = ScreenLayout(width: proxy.size.width).isWide ? inset.trailing - inset.leading : 0
            let layout = ScreenLayout(width: proxy.size.width - abs(skew))
            VStack(spacing: 0) {
                Spacer(minLength: 24)
                VStack(spacing: 16 * layout.dialScale) {
                    DialView(
                        display: display, width: layout.dialWidth, strobe: model.strobe && !reduceMotion,
                        frozen: model.frozen, accessibilityOverride: model.accessibilityStatusOverride)
                    statusLine(display, scale: layout.dialScale)
                }
                Spacer(minLength: 24)
                VStack(spacing: 18) {
                    if model.tuning.isChromatic {
                        Color.clear.frame(height: layout.keyHeight)
                    } else {
                        StringKeys(
                            names: model.tuning.noteNames(model.tuning.spelling(model.accidentals)),
                            active: display.activeString,
                            manual: model.manualString,
                            tuned: model.tunedStrings,
                            height: layout.keyHeight
                        ) { model.toggleManualString($0) }
                    }
                    ControlBar(
                        a4: model.a4, tuning: model.tuning, accidentals: model.accidentals,
                        onReference: { sheet = .settings },
                        onTuning: { sheet = .tuning },
                        onSettings: { sheet = .settings }
                    )
                    .padding(.horizontal, -4)
                }
                .frame(width: layout.keysWidth)
                .padding(.bottom, 8)
            }
            .frame(maxWidth: .infinity)
            .padding(.leading, max(0, skew))
            .padding(.trailing, max(0, -skew))
        }
        .background(Palette.screenTint(display.state).ignoresSafeArea())
        .animation(reduceMotion ? nil : .easeOut(duration: 0.25), value: display.state)
        .animation(reduceMotion ? nil : .easeOut(duration: 0.12), value: display.ticks)
        // VoiceOver users cannot watch the dial; tell them when a string reaches pitch.
        .onChange(of: display.state) { _, state in
            if state == .inTune { AccessibilityNotification.Announcement("In tune").post() }
        }
        .onChange(of: model.allTuned) { _, allTuned in
            if allTuned { AccessibilityNotification.Announcement("All strings tuned").post() }
        }
        .sheet(item: $sheet) { sheet in
            switch sheet {
            case .tuning: TuningPickerSheet(model: model)
            case .settings: SettingsSheet(model: model)
            }
        }
    }

    @ViewBuilder
    private func statusLine(_ display: TunerDisplay, scale: CGFloat) -> some View {
        if let override = model.statusOverride {
            Button {
                model.resolveMissingAudio()
            } label: {
                Text(override)
                    .font(Typeface.mono(18 * scale, .semibold, relativeTo: .headline))
                    .foregroundStyle(Palette.mutedText)
                    .underline()
                    .lineLimit(1)
                    .minimumScaleFactor(0.5)
                    .frame(minHeight: 44)
                    .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(model.accessibilityStatusOverride ?? override)
            .accessibilityHint(model.micAccess == .denied ? "Shows how to turn it on." : "Tries again.")
        } else {
            Text(display.status)
                .font(Typeface.mono(18 * scale, .semibold, relativeTo: .headline))
                .foregroundStyle(
                    display.state == .idle && model.allTuned ? Palette.inTuneText : Palette.text(display.state)
                )
                .contentTransition(.numericText())
                .accessibilityHidden(true)
        }
    }
}
