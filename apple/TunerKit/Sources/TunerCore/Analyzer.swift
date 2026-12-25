import TunerDSPC

/// One analysed hop: the tuner state plus the raw level, ready for the UI.
public struct TunerReading: Sendable, Equatable {
    public var midi: Int
    /// Index into the active tuning, or -1 in chromatic mode.
    public var stringIndex: Int
    public var hz: Float
    public var cents: Float
    public var voiced: Bool
    public var locked: Bool
    public var idle: Bool
    public var rmsDb: Float

    public init(
        midi: Int, stringIndex: Int, hz: Float, cents: Float, voiced: Bool, locked: Bool, idle: Bool,
        rmsDb: Float
    ) {
        self.midi = midi
        self.stringIndex = stringIndex
        self.hz = hz
        self.cents = cents
        self.voiced = voiced
        self.locked = locked
        self.idle = idle
        self.rmsDb = rmsDb
    }

    public static let idle = TunerReading(
        midi: -1, stringIndex: -1, hz: 0, cents: 0, voiced: false, locked: false, idle: true,
        rmsDb: -120)
}

extension TunerReading {
    init(_ r: tdsp_reading) {
        self.init(
            midi: Int(r.midi), stringIndex: Int(r.string_index), hz: r.hz, cents: r.cents, voiced: r.voiced,
            locked: r.locked, idle: r.idle, rmsDb: r.rms_db)
    }
}

/// Filter, detector and tuner state machine over a `SampleRing`, all in the C++ core.
/// Not thread-safe: keep every call on one queue.
public final class Analyzer {
    /// At 44.1 and 48 kHz. Higher rates use a longer window, so it always spans ~85 ms.
    public static let windowSize = 4096

    /// Samples between two readings.
    public let hop: Int
    private let ring: SampleRing
    private let handle: OpaquePointer

    public init(ring: SampleRing, sampleRate: Double, minHz: Float = 50) {
        guard let handle = tdsp_analyzer_create(ring.handle, Float(sampleRate), minHz) else {
            fatalError("tdsp_analyzer_create failed: out of memory")
        }
        self.ring = ring
        self.handle = handle
        hop = tdsp_analyzer_hop(handle)
    }

    deinit { tdsp_analyzer_destroy(handle) }

    /// Processes every complete hop that is available and returns the newest reading.
    public func poll() -> TunerReading? {
        var reading = tdsp_reading()
        return tdsp_analyzer_poll(handle, &reading) ? TunerReading(reading) : nil
    }

    /// Allocates a new detector when the value changes.
    public func setMinHz(_ minHz: Float) {
        guard tdsp_analyzer_set_min_hz(handle, minHz) else {
            fatalError("tdsp_analyzer_set_min_hz failed: out of memory")
        }
    }

    public func setStrings(_ hz: [Float]) {
        hz.withUnsafeBufferPointer { tdsp_analyzer_set_tuning(handle, $0.baseAddress, $0.count) }
    }

    public func setReference(_ a4Hz: Float) { tdsp_analyzer_set_reference(handle, a4Hz) }
    public func setTolerance(_ cents: Float) { tdsp_analyzer_set_tolerance(handle, cents) }
    /// -1 = auto string detection.
    public func setManualString(_ index: Int) { tdsp_analyzer_set_manual_string(handle, Int32(index)) }
    public func reset() { tdsp_analyzer_reset(handle) }
}
