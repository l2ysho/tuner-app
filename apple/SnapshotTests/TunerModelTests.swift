import Foundation
import Testing
import TunerCore

@testable import TunerUI

/// Fails to start on demand, like an input held by a phone call.
@MainActor
private final class BusySource: AudioSource {
    struct Busy: Error {}
    var onEvent: (@MainActor (AudioSourceEvent) -> Void)?
    var busy = false
    func start(into ring: SampleRing) throws -> Double {
        if busy { throw Busy() }
        return 48_000
    }
    func stop() {}
    nonisolated func pump(into ring: SampleRing) {}
}

@MainActor
@Suite
struct TunerModelTests {
    private let suite = "TunerModelTests.\(UUID().uuidString)"

    private func makeModel() -> TunerModel {
        TunerModel(
            defaults: UserDefaults(suiteName: suite)!, permission: GrantedMicrophonePermission(),
            makeMicrophone: { SyntheticSource(DemoSignal(hz: 0, silent: true)) })
    }

    private func lock(_ model: TunerModel, string: Int) {
        model.show(
            TunerReading(
                midi: model.tuning.notes[string], stringIndex: string, hz: 0, cents: 0, voiced: true, locked: true,
                idle: false, rmsDb: -20))
    }

    @Test func settingsSurviveARelaunch() {
        let model = makeModel()
        model.a4 = 442
        model.toleranceCents = 1
        model.accidentals = .flats
        model.strobe = true
        model.keepAwake = true
        model.appearance = .dark
        model.tuningID = Tuning.presets(for: .guitar)[1].id
        model.saveCustomTuning(.custom(name: "Open D", instrument: .guitar, notes: [38, 45, 50, 54, 57, 62]))

        let relaunched = makeModel()
        #expect(relaunched.a4 == 442)
        #expect(relaunched.toleranceCents == 1)
        #expect(relaunched.accidentals == .flats)
        #expect(relaunched.strobe)
        #expect(relaunched.keepAwake)
        #expect(relaunched.appearance == .dark)
        #expect(relaunched.tuningID == model.tuningID)
        #expect(relaunched.customTunings.map(\.name) == ["Open D"])
    }

    @Test func changingTheTuningClearsTunedStringsAndThePin() {
        let model = makeModel()
        lock(model, string: 0)
        model.toggleManualString(2)
        model.tuningID = Tuning.chromatic.id
        #expect(model.tunedStrings.isEmpty)
        #expect(model.manualString == nil)
    }

    @Test func editingTheActiveCustomTuningClearsTunedStringsAndThePin() {
        let model = makeModel()
        let tuning = Tuning.custom(name: "Mine", instrument: .guitar, notes: Tuning.standard.notes)
        model.saveCustomTuning(tuning)
        model.tuningID = tuning.id
        lock(model, string: 5)
        model.toggleManualString(5)

        var notes = tuning.notes
        notes[5] += 2
        model.saveCustomTuning(Tuning(id: tuning.id, name: tuning.name, instrument: .guitar, notes: notes))
        #expect(model.tunedStrings.isEmpty)
        #expect(model.manualString == nil)
        #expect(model.tuning.notes[5] == notes[5])
    }

    @Test func deletingTheSelectedCustomTuningFallsBackToStandard() {
        let model = makeModel()
        let tuning = Tuning.custom(name: "Gone", instrument: .guitar, notes: Tuning.standard.notes)
        model.saveCustomTuning(tuning)
        model.tuningID = tuning.id
        model.deleteCustomTuning(tuning)
        #expect(model.tuningID == Tuning.standard.id)
        #expect(model.customTunings.isEmpty)
    }

    @Test func closingTheIntonationCheckGivesBackThePinnedString() {
        let model = makeModel()
        model.toggleManualString(2)
        model.startIntonation(string: 0)
        model.startIntonation(string: 4)
        #expect(model.manualString == 4)
        model.endIntonation()
        #expect(model.manualString == 2)
    }

    @Test func allTunedNeedsEveryString() {
        let model = makeModel()
        for string in 0..<5 { lock(model, string: string) }
        #expect(!model.allTuned)
        lock(model, string: 5)
        #expect(model.allTuned)
    }

    private func allTunedModel() -> TunerModel {
        let model = makeModel()
        for string in 0..<6 { lock(model, string: string) }
        return model
    }

    @Test func aNewReferencePitchClearsTunedStrings() {
        let model = allTunedModel()
        model.stepA4(1)
        #expect(model.tunedStrings.isEmpty)
    }

    @Test func steppingPastTheLimitKeepsTunedStrings() {
        let model = makeModel()
        model.a4 = TunerModel.a4Range.upperBound
        lock(model, string: 0)
        model.stepA4(1)
        #expect(model.tunedStrings == [0])
    }

    @Test func onlyATighterToleranceClearsTunedStrings() {
        let model = allTunedModel()
        model.toleranceCents = 5
        #expect(model.allTuned)
        model.toleranceCents = 1
        #expect(model.tunedStrings.isEmpty)
    }

    @Test func tunedStringsSurviveAShortBreakOnly() {
        let model = allTunedModel()
        let start = Date.now
        model.sceneLeftActive(now: start)
        model.sceneBecameActive(now: start + 60)
        #expect(model.allTuned)
        model.sceneLeftActive(now: start + 60)
        model.sceneBecameActive(now: start + 60 + TunerModel.tunedStringsLifetime + 1)
        #expect(model.tunedStrings.isEmpty)
        model.sceneLeftActive()
    }

    @Test func aBusyMicrophoneIsRetried() async throws {
        let source = BusySource()
        let model = TunerModel(
            defaults: UserDefaults(suiteName: suite)!, permission: GrantedMicrophonePermission(),
            makeMicrophone: { source })
        model.audioRetryDelay = .milliseconds(20)
        source.busy = true
        model.sceneBecameActive()
        #expect(model.statusOverride == "NO MICROPHONE INPUT")
        #expect(model.accessibilityStatusOverride == "No microphone input")

        source.busy = false
        for _ in 0..<100 where model.audioUnavailable { try await Task.sleep(for: .milliseconds(20)) }
        #expect(model.statusOverride == nil)
        model.sceneLeftActive()
    }

    @Test func tappingTheStatusLineRetriesAtOnce() {
        let source = BusySource()
        let model = TunerModel(
            defaults: UserDefaults(suiteName: suite)!, permission: GrantedMicrophonePermission(),
            makeMicrophone: { source })
        source.busy = true
        model.sceneBecameActive()
        source.busy = false
        model.resolveMissingAudio()
        #expect(!model.audioUnavailable)
        model.sceneLeftActive()
    }
}
