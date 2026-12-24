import Foundation

public enum Accidentals: String, CaseIterable, Codable, Sendable {
    case sharps, flats
}

public struct NoteName: Equatable, Sendable {
    /// Letter plus accidental, e.g. "C♯" or "E♭".
    public let letter: String
    public let octave: Int

    private static let sharpNames = ["C", "C♯", "D", "D♯", "E", "F", "F♯", "G", "G♯", "A", "A♯", "B"]
    private static let flatNames = ["C", "D♭", "D", "E♭", "E", "F", "G♭", "G", "A♭", "A", "B♭", "B"]

    public init(midi: Int, accidentals: Accidentals) {
        let pitchClass = ((midi % 12) + 12) % 12
        let names = accidentals == .sharps ? Self.sharpNames : Self.flatNames
        letter = names[pitchClass]
        octave = Int((Double(midi) / 12).rounded(.down)) - 1
    }
}

public func midiToHz(_ midi: Int, a4: Float = 440) -> Float {
    a4 * Float(pow(2.0, Double(midi - 69) / 12.0))
}

public enum Instrument: String, CaseIterable, Identifiable, Codable, Sendable {
    case guitar, bass, ukulele, chromatic

    public var id: String { rawValue }

    public var title: String {
        switch self {
        case .guitar: "Guitar"
        case .bass: "Bass"
        case .ukulele: "Ukulele"
        case .chromatic: "Chromatic"
        }
    }

    /// Bass needs a longer lag range; chromatic covers both. `Tuning.minHz` goes lower for custom tunings.
    var defaultMinHz: Float { self == .bass || self == .chromatic ? 28 : 50 }
}

public struct Tuning: Identifiable, Hashable, Codable, Sendable {
    public let id: String
    public let name: String
    public let instrument: Instrument
    /// MIDI notes, lowest-pitched string first (re-entrant ukulele keeps playing order).
    public let notes: [Int]
    /// Flat names read more naturally for down-tuned presets.
    public let accidentals: Accidentals

    public init(
        id: String, name: String, instrument: Instrument, notes: [Int],
        accidentals: Accidentals = .sharps
    ) {
        self.id = id
        self.name = name
        self.instrument = instrument
        self.notes = notes
        self.accidentals = accidentals
    }

    /// No strings: the tuner names the nearest note instead of matching a string.
    public var isChromatic: Bool { notes.isEmpty }

    public func frequencies(a4: Float) -> [Float] { notes.map { midiToHz($0, a4: a4) } }

    public func noteNames(_ accidentals: Accidentals) -> [NoteName] {
        notes.map { NoteName(midi: $0, accidentals: accidentals) }
    }

    /// Down-tuned presets are always spelled with flats (nobody calls E♭ tuning "D♯"); every other
    /// tuning follows the user's setting. One rule, so the dial, keys and labels agree.
    public func spelling(_ setting: Accidentals) -> Accidentals { accidentals == .flats ? .flats : setting }

    /// "E A D G B E" style label.
    public func spacedLetters(_ setting: Accidentals) -> String {
        noteNames(spelling(setting)).map(\.letter).joined(separator: " ")
    }
    /// "EADGBE" style label.
    public func compactLetters(_ setting: Accidentals) -> String {
        noteNames(spelling(setting)).map(\.letter).joined()
    }

    /// Lowest pitch the detector looks for: two semitones under the lowest string, so a slack string
    /// still reads.
    public func minHz(a4: Float) -> Float {
        guard let lowest = notes.min() else { return instrument.defaultMinHz }
        return min(instrument.defaultMinHz, midiToHz(lowest - 2, a4: a4))
    }

    /// A0. Below it the ~85 ms analysis window holds too few periods.
    public static let lowestNote = 21

    /// Notes the editor offers for one string: an octave around the instrument's own tuning, but
    /// nothing the detector cannot hear.
    public func editableRange(string index: Int) -> ClosedRange<Int> {
        let base = Tuning.presets(for: instrument).first { $0.notes.count == notes.count } ?? self
        let reference = base.notes[index]
        return max(Self.lowestNote, reference - 12)...(reference + 12)
    }
}

extension Tuning {
    public static let standard = Tuning(
        id: "guitar.standard", name: "Standard", instrument: .guitar,
        notes: [40, 45, 50, 55, 59, 64])

    public static let all: [Tuning] = [
        standard,
        Tuning(id: "guitar.dropD", name: "Drop D", instrument: .guitar, notes: [38, 45, 50, 55, 59, 64]),
        Tuning(
            id: "guitar.halfDown", name: "Half Step Down", instrument: .guitar,
            notes: [39, 44, 49, 54, 58, 63], accidentals: .flats),
        Tuning(id: "guitar.fullDown", name: "Full Step Down", instrument: .guitar, notes: [38, 43, 48, 53, 57, 62]),
        Tuning(id: "guitar.dropC", name: "Drop C", instrument: .guitar, notes: [36, 43, 48, 53, 57, 62]),
        Tuning(id: "guitar.dadgad", name: "DADGAD", instrument: .guitar, notes: [38, 45, 50, 55, 57, 62]),
        Tuning(id: "guitar.openG", name: "Open G", instrument: .guitar, notes: [38, 43, 50, 55, 59, 62]),

        Tuning(id: "bass.standard", name: "Standard", instrument: .bass, notes: [28, 33, 38, 43]),
        Tuning(id: "bass.dropD", name: "Drop D", instrument: .bass, notes: [26, 33, 38, 43]),
        Tuning(
            id: "bass.halfDown", name: "Half Step Down", instrument: .bass, notes: [27, 32, 37, 42],
            accidentals: .flats),
        Tuning(id: "bass.fiveString", name: "5-String", instrument: .bass, notes: [23, 28, 33, 38, 43]),

        Tuning(id: "ukulele.standard", name: "Standard", instrument: .ukulele, notes: [67, 60, 64, 69]),
        Tuning(id: "ukulele.lowG", name: "Low G", instrument: .ukulele, notes: [55, 60, 64, 69]),
        Tuning(id: "ukulele.baritone", name: "Baritone", instrument: .ukulele, notes: [50, 55, 59, 64]),

        chromatic,
    ]

    public static let chromatic = Tuning(id: "chromatic", name: "Chromatic", instrument: .chromatic, notes: [])

    /// A user tuning starts from the instrument's standard tuning.
    public static func custom(
        name: String, instrument: Instrument, notes: [Int], accidentals: Accidentals = .sharps
    ) -> Tuning {
        Tuning(
            id: "custom.\(UUID().uuidString)", name: name, instrument: instrument, notes: notes,
            accidentals: accidentals)
    }

    public var isCustom: Bool { id.hasPrefix("custom.") }

    public static func presets(for instrument: Instrument) -> [Tuning] {
        all.filter { $0.instrument == instrument }
    }

    public static func with(id: String) -> Tuning? { all.first { $0.id == id } }
}
