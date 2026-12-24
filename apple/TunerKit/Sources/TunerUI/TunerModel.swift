import Observation
import SwiftUI
import TunerCore

typealias MicAccess = MicrophonePermissionStatus

enum Appearance: String, CaseIterable {
    case system, light, dark

    /// Set on the windows, not with `preferredColorScheme`: going back to `nil` there leaves open sheets
    /// in the old scheme.
    var interfaceStyle: UIUserInterfaceStyle {
        switch self {
        case .system: .unspecified
        case .light: .light
        case .dark: .dark
        }
    }
}

@MainActor
@Observable
public final class TunerModel {
    // MARK: Settings (persisted in UserDefaults)

    var tuningID: String {
        didSet {
            defaults.set(tuningID, forKey: Keys.tuning)
            manualString = nil
            tunedStrings = []
            pushConfig()
        }
    }
    var a4: Int {
        didSet {
            guard a4 != oldValue else { return }
            defaults.set(a4, forKey: Keys.a4)
            // Every target moved, so no string is tuned any more.
            tunedStrings = []
            pushConfig()
        }
    }
    var toleranceCents: Int {
        didSet {
            defaults.set(toleranceCents, forKey: Keys.tolerance)
            if toleranceCents < oldValue { tunedStrings = [] }
            pushConfig()
        }
    }
    var accidentals: Accidentals {
        didSet { defaults.set(accidentals.rawValue, forKey: Keys.accidentals) }
    }
    private(set) var customTunings: [Tuning] {
        didSet { defaults.set(try? JSONEncoder().encode(customTunings), forKey: Keys.customTunings) }
    }
    var strobe: Bool {
        didSet { defaults.set(strobe, forKey: Keys.strobe) }
    }
    var appearance: Appearance {
        didSet {
            defaults.set(appearance.rawValue, forKey: Keys.appearance)
            applyAppearance()
        }
    }
    var keepAwake: Bool {
        didSet {
            defaults.set(keepAwake, forKey: Keys.keepAwake)
            updateIdleTimer()
        }
    }

    static let a4Range = 415...466
    static let toleranceOptions = [1, 3, 5]

    // MARK: Runtime state

    /// Only reassigned when the screen would change: the analyzer delivers ~94 readings a second,
    /// and every observed write re-renders the tuner screen and its sheets, which cancels taps.
    private(set) var reading = TunerReading.idle
    @ObservationIgnored private var latest = TunerReading.idle
    private(set) var manualString: Int?
    private(set) var tunedStrings: Set<Int> = []
    /// Non-nil while the intonation check is open.
    private(set) var intonation: IntonationCheck.Status?
    @ObservationIgnored private var intonationCheck: IntonationCheck?
    /// The main screen's pin, given back when the intonation check closes.
    @ObservationIgnored private var pinnedBeforeIntonation: Int?
    private(set) var micAccess: MicAccess = .undetermined
    var micSkipped = false
    private(set) var audioUnavailable = false
    /// The system does not say when a busy input is free again, so a failed start is retried.
    @ObservationIgnored var audioRetryDelay = Duration.seconds(2)
    @ObservationIgnored private var audioRetry: Task<Void, Never>?
    @ObservationIgnored private var leftAt: Date?
    /// After this long away the strings have drifted and the green dots mean nothing.
    static let tunedStringsLifetime: TimeInterval = 10 * 60

    let demo: DemoSignal?
    /// Set by TunerPreview: no time-based animation, so snapshots match across machines.
    var frozen = false
    private var isActive = false
    private let defaults: UserDefaults
    @ObservationIgnored private var engine: TunerEngine!
    @ObservationIgnored private let permission: any MicrophonePermission
    @ObservationIgnored private let makeMicrophone: @MainActor () -> any AudioSource
    @ObservationIgnored private var microphone: (any AudioSource)?

    var tuning: Tuning { Tuning.with(id: tuningID) ?? customTunings.first { $0.id == tuningID } ?? .standard }

    var display: TunerDisplay { display(for: reading) }

    var allTuned: Bool { !tuning.isChromatic && tunedStrings.count == tuning.notes.count }

    private func display(for reading: TunerReading) -> TunerDisplay {
        TunerDisplay(
            reading: reading, tuning: tuning, accidentals: accidentals, manualString: manualString,
            allTuned: allTuned)
    }

    var showsTuner: Bool {
        demo != nil || micAccess == .granted || (micAccess == .denied && micSkipped)
    }

    /// `makeMicrophone` and `permission` come from TunerAudio in the app; `demo` replaces the
    /// microphone with a synthetic tone.
    public init(
        defaults: UserDefaults = .standard,
        demo: DemoSignal? = nil,
        permission: any MicrophonePermission,
        makeMicrophone: @escaping @MainActor () -> any AudioSource
    ) {
        self.defaults = defaults
        self.demo = demo
        self.permission = permission
        self.makeMicrophone = makeMicrophone
        defaults.register(defaults: [
            Keys.tuning: Tuning.standard.id,
            Keys.a4: 440,
            Keys.tolerance: 3,
            Keys.accidentals: Accidentals.sharps.rawValue,
            Keys.keepAwake: false,
            Keys.strobe: false,
        ])
        tuningID = defaults.string(forKey: Keys.tuning) ?? Tuning.standard.id
        a4 = defaults.integer(forKey: Keys.a4)
        toleranceCents = defaults.integer(forKey: Keys.tolerance)
        accidentals = Accidentals(rawValue: defaults.string(forKey: Keys.accidentals) ?? "") ?? .sharps
        keepAwake = defaults.bool(forKey: Keys.keepAwake)
        strobe = defaults.bool(forKey: Keys.strobe)
        appearance = Appearance(rawValue: defaults.string(forKey: Keys.appearance) ?? "") ?? .system
        customTunings =
            defaults.data(forKey: Keys.customTunings).flatMap { try? JSONDecoder().decode([Tuning].self, from: $0) }
            ?? []

        engine = TunerEngine { [weak self] reading, session in
            DispatchQueue.main.async {
                MainActor.assumeIsolated { self?.receive(reading, session: session) }
            }
        }
        refreshMicAccess()
        pushConfig()
    }

    // MARK: Actions

    func toggleManualString(_ index: Int) {
        manualString = manualString == index ? nil : index
        pushConfig()
    }

    func stepA4(_ delta: Int) {
        a4 = min(Self.a4Range.upperBound, max(Self.a4Range.lowerBound, a4 + delta))
    }

    func requestMicrophone() async {
        let granted = await permission.request()
        micAccess = granted ? .granted : .denied
        micSkipped = false
        if granted, isActive { startAudio() }
    }

    // MARK: Lifecycle

    /// Takes the app-wide phase: on iPad one window going to the background must not stop the
    /// microphone for a window that is still visible.
    public func appPhaseChanged(_ phase: ScenePhase) {
        if phase == .active { sceneBecameActive() } else { sceneLeftActive() }
    }

    func sceneBecameActive(now: Date = .now) {
        isActive = true
        if let leftAt, now.timeIntervalSince(leftAt) > Self.tunedStringsLifetime { tunedStrings = [] }
        leftAt = nil
        refreshMicAccess()
        startAudio()
        updateIdleTimer()
    }

    func sceneLeftActive(now: Date = .now) {
        isActive = false
        if leftAt == nil { leftAt = now }
        audioRetry?.cancel()
        engine.stop()
        interruptIntonation()
        resetReading()
        updateIdleTimer()
    }

    // MARK: Private

    private func startAudio() {
        if let demo {
            try? engine.start(SyntheticSource(demo))
            return
        }
        audioRetry?.cancel()
        guard micAccess == .granted else { return }
        do {
            try engine.start(microphoneSource())
            audioUnavailable = false
        } catch {
            audioUnavailable = true
            audioRetry = Task { [weak self, audioRetryDelay] in
                try? await Task.sleep(for: audioRetryDelay)
                guard !Task.isCancelled, let self, isActive else { return }
                startAudio()
            }
        }
    }

    private func microphoneSource() -> any AudioSource {
        if let microphone { return microphone }
        let source = makeMicrophone()
        source.onEvent = { [weak self] event in self?.handle(event) }
        microphone = source
        return source
    }

    private func handle(_ event: AudioSourceEvent) {
        switch event {
        case .interrupted:
            audioRetry?.cancel()
            engine.stop()
            interruptIntonation()
            resetReading()
        case .resumed, .lost:
            resetReading()
            if isActive { startAudio() }
        }
    }

    /// Shows a fixed reading without audio (previews and snapshot tests).
    func show(_ reading: TunerReading) {
        latest = reading
        self.reading = reading
        if reading.locked, reading.stringIndex >= 0 { tunedStrings.insert(reading.stringIndex) }
    }

    private func resetReading() {
        latest = .idle
        reading = .idle
    }

    private func receive(_ new: TunerReading, session: UInt64) {
        guard session == engine.session else { return }
        if var check = intonationCheck {
            let step = check.status.step
            check.push(
                cents: new.cents, midi: new.midi, voiced: new.voiced, time: ProcessInfo.processInfo.systemUptime)
            intonationCheck = check
            // The fretted note must not inherit the harmonic's smoothed value.
            if check.status.step != step { engine.resetSmoothing() }
            if check.status != intonation { intonation = check.status }
        }
        // A fretted note in the intonation check says nothing about the open string.
        if new.locked, !latest.locked, new.stringIndex >= 0, intonationCheck == nil {
            tunedStrings.insert(new.stringIndex)
        }
        latest = new
        if display(for: new) != display { reading = new }
    }

    private func refreshMicAccess() {
        micAccess = permission.status
    }

    private func pushConfig() {
        guard let engine else { return }
        let tuning = tuning
        engine.apply(
            PipelineConfig(
                strings: tuning.frequencies(a4: Float(a4)), a4: Float(a4),
                tolerance: Float(toleranceCents), manualString: manualString ?? -1,
                minHz: tuning.minHz(a4: Float(a4))))
    }

    private func updateIdleTimer() {
        UIApplication.shared.isIdleTimerDisabled = keepAwake && isActive
    }

    func applyAppearance() {
        for case let scene as UIWindowScene in UIApplication.shared.connectedScenes {
            for window in scene.windows { window.overrideUserInterfaceStyle = appearance.interfaceStyle }
        }
    }

    private enum Keys {
        static let tuning = "tuning"
        static let a4 = "a4"
        static let tolerance = "tolerance"
        static let accidentals = "accidentals"
        static let keepAwake = "keepAwake"
        static let strobe = "strobe"
        static let appearance = "appearance"
        static let customTunings = "customTunings"
    }
}

// MARK: Missing audio

extension TunerModel {
    /// Replaces the status line when no audio can arrive.
    var statusOverride: String? {
        if demo != nil { return nil }
        if micAccess == .denied { return "MICROPHONE OFF" }
        if audioUnavailable { return "NO MICROPHONE INPUT" }
        return nil
    }

    /// Spoken instead of "No note. Play a string." while no audio can arrive.
    var accessibilityStatusOverride: String? {
        guard statusOverride != nil else { return nil }
        return micAccess == .denied ? "Microphone is off" : "No microphone input"
    }

    /// Tap on the status line while it says why there is no audio.
    func resolveMissingAudio() {
        if micAccess == .denied { micSkipped = false } else { startAudio() }
    }

    func openSystemSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) {
            UIApplication.shared.open(url)
        }
    }
}

// MARK: Tools (custom tunings, intonation check)

extension TunerModel {
    func saveCustomTuning(_ tuning: Tuning) {
        if let index = customTunings.firstIndex(where: { $0.id == tuning.id }) {
            customTunings[index] = tuning
            if tuning.id == tuningID {
                manualString = nil
                tunedStrings = []
                pushConfig()
            }
        } else {
            customTunings.append(tuning)
        }
    }

    func deleteCustomTuning(_ tuning: Tuning) {
        customTunings.removeAll { $0.id == tuning.id }
        if tuningID == tuning.id { tuningID = Tuning.standard.id }
    }

    /// Pins `string` (nil in chromatic mode) so the harmonic and the fretted note share one target.
    func startIntonation(string: Int?) {
        if intonationCheck == nil { pinnedBeforeIntonation = manualString }
        let check = IntonationCheck()
        intonationCheck = check
        intonation = check.status
        manualString = string
        pushConfig()
    }

    private func interruptIntonation() {
        guard var check = intonationCheck else { return }
        check.interrupt()
        intonationCheck = check
        if check.status != intonation { intonation = check.status }
    }

    func endIntonation() {
        intonationCheck = nil
        intonation = nil
        manualString = pinnedBeforeIntonation
        pinnedBeforeIntonation = nil
        pushConfig()
    }
}
