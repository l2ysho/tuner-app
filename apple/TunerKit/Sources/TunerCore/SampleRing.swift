import TunerDSPC

/// Lock-free ring between one audio thread and the analysis queue; the ring itself lives in the C++ core.
/// `write` is real-time safe: no locks, no allocation.
public final class SampleRing: @unchecked Sendable {
    let handle: OpaquePointer

    /// The default covers the analysis window at every sample rate.
    public init(capacity: Int = 1 << 15) {
        precondition(capacity > 0 && capacity & (capacity - 1) == 0, "capacity must be 2^n")
        guard let handle = tdsp_ring_create(capacity) else {
            fatalError("tdsp_ring_create failed: out of memory")
        }
        self.handle = handle
    }

    deinit { tdsp_ring_destroy(handle) }

    public func write(_ source: UnsafePointer<Float>, count: Int) {
        tdsp_ring_write(handle, source, count)
    }
}
