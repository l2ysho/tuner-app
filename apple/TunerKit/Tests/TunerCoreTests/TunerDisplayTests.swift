import Testing

@testable import TunerCore

private func reading(midi: Int = 45, string: Int = 1, cents: Float, locked: Bool = false) -> TunerReading {
    TunerReading(
        midi: midi, stringIndex: string, hz: 110, cents: cents, voiced: true, locked: locked, idle: false,
        rmsDb: -20)
}

private func display(_ r: TunerReading, manual: Int? = nil, accidentals: Accidentals = .sharps) -> TunerDisplay {
    TunerDisplay(reading: r, tuning: .standard, accidentals: accidentals, manualString: manual)
}

@Test func idleShowsDashAndNoLitTicks() {
    let d = display(.idle)
    #expect(d.state == .idle)
    #expect(d.letter == "–")
    #expect(d.octave.isEmpty)
    #expect(d.status == "PLAY A STRING")
    #expect(d.ticks.allSatisfy { !$0.lit })
    #expect(d.activeString == nil)
}

@Test func flatLightsTicksFromCentreToReading() {
    let d = display(reading(cents: -12))
    #expect(d.state == .flat)
    #expect(d.letter == "A")
    #expect(d.octave == "2")
    #expect(d.status == "−12¢  ▲")
    #expect(d.ticks.filter(\.lit).map(\.index) == [-2, -1])
    #expect(d.activeString == 1)
}

@Test func sharpLightsTicksOnTheRight() {
    let d = display(reading(cents: 18))
    #expect(d.state == .sharp)
    #expect(d.status == "+18¢  ▼")
    #expect(d.ticks.filter(\.lit).map(\.index) == [1, 2, 3, 4])
}

@Test func lockedLightsOnlyTheCentre() {
    let d = display(reading(cents: 1, locked: true))
    #expect(d.state == .inTune)
    #expect(d.status == "IN TUNE")
    #expect(d.ticks.filter(\.lit).map(\.index) == [0])
}

@Test func centsAreClampedToTheDial() {
    let d = display(reading(cents: -80))
    #expect(d.ticks.filter(\.lit).count == 10)
    #expect(d.status == ">50¢  ▲")
    #expect(d.accessibilityLabel == "A 2, more than 50 cents flat, tune up")
    #expect(display(reading(cents: 50)).status == "+50¢  ▼")
    #expect(display(reading(cents: 300)).status == ">50¢  ▼")
}

@Test func manualStringStaysActiveWhenIdle() {
    #expect(display(.idle, manual: 4).activeString == 4)
}

@Test func flatsSettingRenamesNotes() {
    #expect(display(reading(midi: 46, cents: 5), accidentals: .flats).letter == "B♭")
    #expect(display(reading(midi: 46, cents: 5), accidentals: .sharps).letter == "A♯")
}

@Test func flatTuningsAreSpelledTheSameEverywhere() throws {
    let halfDown = try #require(Tuning.with(id: "guitar.halfDown"))
    let d = TunerDisplay(
        reading: reading(midi: 44, cents: 5), tuning: halfDown, accidentals: .sharps, manualString: nil)
    #expect(d.letter == "A♭")
    #expect(halfDown.noteNames(halfDown.spelling(.sharps))[1].letter == "A♭")
    #expect(halfDown.compactLetters(.sharps) == "E♭A♭D♭G♭B♭E♭")
}

@Test func tickGeometryCoversEightyDegrees() {
    let d = display(.idle)
    #expect(d.ticks.count == TunerDisplay.tickCount)
    #expect(d.ticks.first?.degrees == -80)
    #expect(d.ticks.last?.degrees == 80)
}

@Test func layoutFollowsTheLargeScreenRule() {
    let phone = ScreenLayout(width: 390)
    #expect(phone.dialWidth == 350)
    #expect(phone.keysWidth == 350)
    let pad = ScreenLayout(width: 1194)
    #expect(pad.dialWidth == 520)
    #expect(pad.keysWidth == 620)
    let padPortrait = ScreenLayout(width: 834)
    #expect(abs(padPortrait.dialWidth - 834 * 0.62) < 0.01)
}

@Test func chromaticIdleAsksForANote() {
    let d = TunerDisplay(reading: .idle, tuning: .chromatic, accidentals: .sharps, manualString: nil)
    #expect(d.status == "PLAY A NOTE")
    #expect(d.activeString == nil)
}

@Test func chromaticNamesTheNearestNote() {
    let r = TunerReading(
        midi: 61, stringIndex: -1, hz: 277.2, cents: 4, voiced: true, locked: false, idle: false, rmsDb: -20)
    let d = TunerDisplay(reading: r, tuning: .chromatic, accidentals: .sharps, manualString: nil)
    #expect(d.letter == "C♯")
    #expect(d.octave == "4")
    #expect(d.activeString == nil)
}

@Test func allTunedShowsWhileIdleOnly() {
    let idle = TunerDisplay(reading: .idle, tuning: .standard, accidentals: .sharps, manualString: nil, allTuned: true)
    #expect(idle.status == "ALL TUNED")
    let playing = TunerDisplay(
        reading: reading(cents: -12), tuning: .standard, accidentals: .sharps, manualString: nil, allTuned: true)
    #expect(playing.status != "ALL TUNED")
}
