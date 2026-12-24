/// Pulls hops from a `SampleRing`, filters them and runs the pipeline over the latest window.
/// Not thread-safe: call `poll()` and touch `pipeline` from one queue only.
public final class Analyzer {
    public let ring: SampleRing
    public let pipeline: PitchPipeline
    public let hop: Int
    /// The latest samples, newest last, before and after the high-pass filter. The filter needs a
    /// continuous stream, so it runs once per hop here and not once per overlapping window.
    private let raw: UnsafeMutableBufferPointer<Float>
    private let filtered: UnsafeMutableBufferPointer<Float>
    private var filled = 0
    private var processedEnd = 0

    /// If the reader falls this many hops behind, it analyses only the newest audio.
    private let maxBacklogHops = 4

    public init(ring: SampleRing, pipeline: PitchPipeline, hop: Int = 512) {
        precondition(ring.capacity >= pipeline.window * 2 && pipeline.window.isMultiple(of: hop))
        self.ring = ring
        self.pipeline = pipeline
        self.hop = hop
        raw = .allocate(capacity: pipeline.window)
        filtered = .allocate(capacity: pipeline.window)
        raw.initialize(repeating: 0)
        filtered.initialize(repeating: 0)
    }

    deinit {
        raw.deallocate()
        filtered.deallocate()
    }

    /// Processes every complete hop that is available and returns the newest reading.
    public func poll() -> TunerReading? {
        let written = ring.totalWritten
        let behind = written - processedEnd > maxBacklogHops * hop
        var latest: TunerReading?
        while processedEnd + hop <= written {
            processedEnd += hop
            guard appendHop() else {
                // Overwritten before it was read: start again with the newest window.
                processedEnd = max(processedEnd, written - pipeline.window)
                filled = 0
                pipeline.resetFilter()
                continue
            }
            guard filled == pipeline.window, !behind || processedEnd + hop > written else { continue }
            latest = pipeline.process(
                UnsafeBufferPointer(raw), filtered: UnsafeBufferPointer(filtered),
                timestamp: Double(processedEnd) / pipeline.sampleRate)
        }
        return latest
    }

    private func appendHop() -> Bool {
        guard let raw = raw.baseAddress, let filtered = filtered.baseAddress else { return false }
        let kept = pipeline.window - hop
        raw.update(from: raw + hop, count: kept)
        filtered.update(from: filtered + hop, count: kept)
        guard ring.read(endingAt: processedEnd, count: hop, into: raw + kept) else { return false }
        (filtered + kept).update(from: raw + kept, count: hop)
        pipeline.filter(UnsafeMutableBufferPointer(start: filtered + kept, count: hop))
        filled = min(filled + hop, pipeline.window)
        return true
    }
}
