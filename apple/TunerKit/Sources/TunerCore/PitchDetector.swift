import TunerDSPC

public enum PitchAlgorithm: Sendable {
    case mpm, yin

    var c: tdsp_algorithm { self == .mpm ? TDSP_ALGORITHM_MPM : TDSP_ALGORITHM_YIN }
}

public struct PitchEstimate: Sendable, Equatable {
    public var hz: Float
    public var clarity: Float
    public var rmsDb: Float
    public var voiced: Bool
}

/// Owns one C detector. `process` does not allocate, so it is safe on the audio thread.
public final class PitchDetector {
    public let sampleRate: Double
    private let handle: OpaquePointer

    public init(
        algorithm: PitchAlgorithm = .mpm, sampleRate: Double, window: Int = Analyzer.windowSize, minHz: Float = 50
    ) {
        var config = tdsp_detector_config_default()
        config.sample_rate = Float(sampleRate)
        config.window = Int32(window)
        config.min_hz = minHz
        guard let handle = tdsp_detector_create(algorithm.c, &config) else {
            fatalError("tdsp_detector_create failed: out of memory")
        }
        self.sampleRate = sampleRate
        self.handle = handle
    }

    deinit { tdsp_detector_destroy(handle) }

    public func process(_ samples: UnsafeBufferPointer<Float>) -> PitchEstimate {
        let p = tdsp_detector_process(handle, samples.baseAddress, samples.count)
        return PitchEstimate(hz: p.hz, clarity: p.clarity, rmsDb: p.rms_db, voiced: p.voiced)
    }
}
