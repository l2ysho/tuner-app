import Foundation
import Testing

@testable import TunerCore

/// A saw-like string plus optional low-frequency rumble, both at the same level.
private func string(_ hz: Double, sampleRate: Double, count: Int, rumbleHz: Double? = nil, dc: Double = 0) -> [Float] {
    (0..<count).map { i in
        let t = Double(i) / sampleRate
        var s = 0.0
        for k in 1...8 { s += sin(2 * .pi * hz * Double(k) * t) / Double(k) }
        if let rumbleHz { s += 1.2 * sin(2 * .pi * rumbleHz * t) }
        return Float(0.02 * s + dc)
    }
}

private func lastReading(_ samples: [Float], sampleRate: Double, tuning: Tuning, a4: Float = 440) -> TunerReading? {
    let ring = SampleRing(capacity: 1 << 15)
    let pipeline = PitchPipeline(sampleRate: sampleRate, minHz: tuning.minHz(a4: a4))
    pipeline.setReference(a4)
    pipeline.setStrings(tuning.frequencies(a4: a4))
    let hop = TunerEngine.hop * PitchPipeline.rateFactor(sampleRate)
    let analyzer = Analyzer(ring: ring, pipeline: pipeline, hop: hop)
    var latest: TunerReading?
    samples.withUnsafeBufferPointer { all in
        for start in stride(from: 0, to: all.count - hop + 1, by: hop) {
            ring.write(all.baseAddress! + start, count: hop)
            latest = analyzer.poll() ?? latest
        }
    }
    return latest
}

@Test(arguments: [15.0, 25.0])
func rumbleDoesNotHideAString(_ rumbleHz: Double) throws {
    let samples = string(110, sampleRate: 48_000, count: 48_000, rumbleHz: rumbleHz, dc: 0.05)
    let r = try #require(lastReading(samples, sampleRate: 48_000, tuning: .standard))
    #expect(r.voiced)
    #expect(r.stringIndex == 1)
    #expect(abs(r.cents) < 1)
}

/// The filter must not slow down the bass: 150 ms is the budget for every string.
@Test(arguments: ["guitar.standard", "bass.fiveString", "ukulele.standard"])
func aNewNoteSettlesWithin150Milliseconds(_ id: String) throws {
    let tuning = try #require(Tuning.with(id: id))
    for (index, note) in tuning.notes.enumerated() {
        let ring = SampleRing(capacity: 1 << 15)
        let pipeline = PitchPipeline(sampleRate: 48_000, minHz: tuning.minHz(a4: 440))
        pipeline.setStrings(tuning.frequencies(a4: 440))
        pipeline.setManualString(index)
        let analyzer = Analyzer(ring: ring, pipeline: pipeline)
        let samples =
            [Float](repeating: 0, count: 9600) + string(Double(midiToHz(note)), sampleRate: 48_000, count: 38_400)
        var unsettled = 0
        samples.withUnsafeBufferPointer { all in
            for start in stride(from: 0, to: all.count - 511, by: 512) {
                ring.write(all.baseAddress! + start, count: 512)
                guard let r = analyzer.poll() else { continue }
                if !r.voiced || abs(r.cents) > 1.5 { unsettled = start + 512 }
            }
        }
        #expect(Double(unsettled - 9600) / 48_000 <= 0.15, "\(id) string \(index)")
    }
}

@Test(arguments: [Tuning.standard, .chromatic])
func brownNoiseIsNotANote(_ tuning: Tuning) {
    var state: UInt64 = 42
    var level = 0.0
    let samples: [Float] = (0..<96_000).map { _ in
        state = state &* 6_364_136_223_846_793_005 &+ 1_442_695_040_888_963_407
        level = 0.997 * level + Double(state >> 33) / Double(1 << 31) * 2 - 1
        return Float(level * 0.005)
    }
    #expect(lastReading(samples, sampleRate: 48_000, tuning: tuning)?.idle == true)
}

@Test(arguments: [44_100.0, 48_000, 88_200, 96_000, 192_000])
func lowBassReadsAtEverySampleRate(_ sampleRate: Double) throws {
    let tuning = try #require(Tuning.with(id: "bass.fiveString"))
    let samples = string(Double(midiToHz(23)), sampleRate: sampleRate, count: Int(sampleRate / 2))
    let r = try #require(lastReading(samples, sampleRate: sampleRate, tuning: tuning))
    #expect(r.voiced)
    #expect(r.stringIndex == 0)
    #expect(abs(r.cents) < 1)
}

/// The editor must never offer a string that the detector cannot hear.
@Test(arguments: Tuning.all.filter { !$0.isChromatic }, [Float(415), 466])
func everyNoteTheEditorOffersIsDetected(_ tuning: Tuning, _ a4: Float) throws {
    for index in tuning.notes.indices {
        let range = tuning.editableRange(string: index)
        for note in [range.lowerBound, range.upperBound] {
            var notes = tuning.notes
            notes[index] = note
            let custom = Tuning.custom(name: "", instrument: tuning.instrument, notes: notes)
            // 48 kHz is the worst case: the 4096-sample window is shortest in time there.
            let samples = string(Double(midiToHz(note, a4: a4)), sampleRate: 48_000, count: 12_000)
            let r = try #require(lastReading(samples, sampleRate: 48_000, tuning: custom, a4: a4))
            #expect(r.voiced && r.midi == note && abs(r.cents) < 2, "\(tuning.id) \(note) at \(a4) Hz: \(r)")
        }
    }
}

@Test func editableRangeDoesNotDriftWithEdits() {
    let edited = Tuning.custom(name: "", instrument: .bass, notes: [21, 28, 33, 38, 45])
    #expect(edited.editableRange(string: 0) == 21...35)
    #expect(edited.editableRange(string: 4) == 31...55)
}

@Test func anOverrunReaderRecovers() {
    let ring = SampleRing(capacity: 16384)
    let pipeline = PitchPipeline(sampleRate: 48_000)
    pipeline.setStrings(Tuning.standard.frequencies(a4: 440))
    let analyzer = Analyzer(ring: ring, pipeline: pipeline)
    let samples = string(196, sampleRate: 48_000, count: 40_000)
    samples.withUnsafeBufferPointer { ring.write($0.baseAddress!, count: $0.count) }
    #expect(analyzer.poll()?.midi == 55)
}
