import SwiftUI
import TunerCore

struct SettingsSheet: View {
    @Bindable var model: TunerModel
    @Environment(\.dismiss) private var dismiss

    /// App Review guideline 5.1.1 wants the policy reachable inside the app.
    private static let privacyPolicy = URL(string: "https://github.com/l2ysho/tuner-app/blob/main/PRIVACY.md")!

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 0) {
                    section("REFERENCE")
                    referenceRow

                    section("DETECTION")
                    labelled("In-tune range") {
                        Picker("In-tune range", selection: $model.toleranceCents) {
                            ForEach(TunerModel.toleranceOptions, id: \.self) { Text("±\($0)¢").tag($0) }
                        }
                        .pickerStyle(.segmented)
                    }
                    labelled("Note names") {
                        Picker("Note names", selection: $model.accidentals) {
                            Text("Sharps  C♯").tag(Accidentals.sharps)
                            Text("Flats  D♭").tag(Accidentals.flats)
                        }
                        .pickerStyle(.segmented)
                    }
                    section("TOOLS")
                    NavigationLink {
                        IntonationView(model: model)
                    } label: {
                        HStack {
                            Text("Intonation check").font(Typeface.ui(17, .medium, relativeTo: .body))
                            Spacer()
                            Image(systemName: "chevron.right")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Palette.mutedText)
                        }
                        .foregroundStyle(Palette.ink)
                        .frame(minHeight: 60)
                        .contentShape(.rect)
                        .overlay(alignment: .bottom) { hairline }
                    }
                    .buttonStyle(.plain)

                    section("SCREEN")
                    labelled("Appearance") {
                        Picker("Appearance", selection: $model.appearance) {
                            Text("System").tag(Appearance.system)
                            Text("Light").tag(Appearance.light)
                            Text("Dark").tag(Appearance.dark)
                        }
                        .pickerStyle(.segmented)
                    }
                    labelled("Meter") {
                        Picker("Meter", selection: $model.strobe) {
                            Text("Dial").tag(false)
                            Text("Strobe").tag(true)
                        }
                        .pickerStyle(.segmented)
                    }
                    toggleRow("Keep screen awake", isOn: $model.keepAwake)

                    section("ABOUT")
                    Link(destination: Self.privacyPolicy) {
                        HStack {
                            Text("Privacy policy").font(Typeface.ui(17, .medium, relativeTo: .body))
                            Spacer()
                            Image(systemName: "arrow.up.right")
                                .font(.system(size: 13, weight: .semibold))
                                .foregroundStyle(Palette.mutedText)
                                .accessibilityHidden(true)
                        }
                        .foregroundStyle(Palette.ink)
                        .frame(minHeight: 60)
                        .contentShape(.rect)
                        .overlay(alignment: .bottom) { hairline }
                    }
                    .buttonStyle(.plain)

                    CapsLabel(text: "NO ADS · NO TRACKING · NO ACCOUNT", size: 11)
                        .frame(maxWidth: .infinity)
                        .padding(.top, 40)
                        .padding(.bottom, 24)
                }
                .padding(.horizontal, 20)
            }
            .background(Palette.panel)
            .navigationTitle("Settings")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button(role: .confirm) {
                        dismiss()
                    } label: {
                        ConfirmLabel()
                    }
                }
            }
        }
    }

    private func section(_ title: String) -> some View {
        CapsLabel(text: title)
            .padding(.top, 26)
            .padding(.bottom, 2)
    }

    private var referenceRow: some View {
        AdaptiveRow(title: "A4 pitch") {
            HStack(spacing: 4) {
                stepButton("−", label: "Lower A4", delta: -1)
                Text("\(model.a4) Hz")
                    .font(Typeface.mono(16, .semibold, relativeTo: .callout))
                    .lineLimit(1)
                    .fixedSize()
                    .frame(minWidth: 76)
                    .contentTransition(.numericText())
                    .accessibilityHidden(true)
                stepButton("+", label: "Raise A4", delta: 1)
            }
        }
        .frame(minHeight: 64)
        .overlay(alignment: .bottom) { hairline }
        .accessibilityElement(children: .contain)
    }

    private func stepButton(_ symbol: String, label: String, delta: Int) -> some View {
        Button {
            model.stepA4(delta)
        } label: {
            Text(symbol)
                .font(.system(size: 20))
                .frame(width: 44, height: 44)
                .background(Palette.body, in: .circle)
        }
        .buttonStyle(.plain)
        .buttonRepeatBehavior(.enabled)
        .accessibilityLabel(label)
        .accessibilityValue("\(model.a4) hertz")
    }

    private func labelled<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Text(title).font(Typeface.ui(17, .medium, relativeTo: .body))
            content()
        }
        .padding(.vertical, 14)
        .overlay(alignment: .bottom) { hairline }
    }

    private func toggleRow(_ title: String, isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            Text(title).font(Typeface.ui(17, .medium, relativeTo: .body))
        }
        .frame(minHeight: 60)
        .overlay(alignment: .bottom) { hairline }
    }

    private var hairline: some View {
        Rectangle().fill(Palette.hairline).frame(height: 1)
    }
}

/// Ink checkmark on the tinted glass Done button, as on the canvas.
struct ConfirmLabel: View {
    var body: some View {
        Label("Done", systemImage: "checkmark")
            .labelStyle(.iconOnly)
            .foregroundStyle(Palette.ink)
    }
}
