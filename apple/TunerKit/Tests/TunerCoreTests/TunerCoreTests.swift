import Foundation
import Testing

@testable import TunerCore

private func sine(_ hz: Double, sampleRate: Double, count: Int) -> [Float] {
    (0..<count).map { Float(0.3 * sin(2 * .pi * hz * Double($0) / sampleRate)) }
}

@Test func noteNamesUseSharpsOrFlats() {
    #expect(NoteName(midi: 69, accidentals: .sharps) == NoteName(midi: 69, accidentals: .flats))
    #expect(NoteName(midi: 61, accidentals: .sharps).letter == "C♯")
    #expect(NoteName(midi: 61, accidentals: .flats).letter == "D♭")
    #expect(NoteName(midi: 40, accidentals: .sharps).octave == 2)
    #expect(NoteName(midi: 23, accidentals: .sharps).octave == 0)
}

@Test func presetsCoverEveryInstrument() {
    for instrument in Instrument.allCases {
        #expect(!Tuning.presets(for: instrument).isEmpty)
    }
    #expect(Set(Tuning.all.map(\.id)).count == Tuning.all.count)
    #expect(Tuning.standard.compactLetters(.sharps) == "EADGBE")
    #expect(Tuning.with(id: "guitar.halfDown")?.spacedLetters(.sharps) == "E♭ A♭ D♭ G♭ B♭ E♭")
}

@Test func frequenciesFollowReference() {
    let hz = Tuning.standard.frequencies(a4: 440)
    #expect(abs(hz[0] - 82.4069) < 0.001)
    #expect(abs(Tuning.standard.frequencies(a4: 432)[5] - 329.628 * 432 / 440) < 0.01)
}

/// The analysis itself is tested in core/tests; these check the Swift wrapper.
@Test func analyzerDetectsAString() throws {
    let ring = SampleRing()
    let analyzer = Analyzer(ring: ring, sampleRate: 48000)
    analyzer.setStrings(Tuning.standard.frequencies(a4: 440))
    #expect(analyzer.poll() == nil)
    let samples = sine(110 * pow(2, -10.0 / 1200), sampleRate: 48000, count: 24_000)
    samples.withUnsafeBufferPointer { ring.write($0.baseAddress!, count: $0.count) }
    let reading = try #require(analyzer.poll())
    #expect(reading.voiced)
    #expect(reading.stringIndex == 1)
    #expect(reading.midi == 45)
    #expect(abs(reading.cents + 10) < 0.5)
    #expect(reading.rmsDb < -10 && reading.rmsDb > -20)
}

@Test func silenceIsIdle() throws {
    let ring = SampleRing()
    let analyzer = Analyzer(ring: ring, sampleRate: 48000)
    let samples = [Float](repeating: 0, count: Analyzer.windowSize)
    samples.withUnsafeBufferPointer { ring.write($0.baseAddress!, count: $0.count) }
    let reading = try #require(analyzer.poll())
    #expect(!reading.voiced)
    #expect(reading.idle)
}

@Test func customTuningRoundTripsThroughJSON() throws {
    let tuning = Tuning.custom(name: "Open D", instrument: .guitar, notes: [38, 45, 50, 54, 57, 62])
    #expect(tuning.isCustom)
    #expect(!Tuning.standard.isCustom)
    let decoded = try JSONDecoder().decode([Tuning].self, from: JSONEncoder().encode([tuning]))
    #expect(decoded == [tuning])
    #expect(decoded[0].spacedLetters(.sharps) == "D A D F♯ A D")
    #expect(decoded[0].spacedLetters(.flats) == "D A D G♭ A D")
}
