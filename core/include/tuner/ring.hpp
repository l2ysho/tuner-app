#pragma once

#include <atomic>
#include <cstddef>
#include <cstdint>
#include <vector>

namespace tuner {

// Single-producer / single-consumer ring of mono samples. Positions are absolute sample counts, so
// the reader can tell when the writer has lapped it. write() is real-time safe.
class SampleRing {
  public:
    // capacity must be a power of two.
    explicit SampleRing(std::size_t capacity);

    void write(const float *samples, std::size_t count) noexcept;

    // Copies `count` samples ending at `end`. False when they are not written yet or were
    // (possibly partly) overwritten; `out` is then undefined.
    bool read(std::int64_t end, std::size_t count, float *out) const noexcept;

    std::int64_t totalWritten() const noexcept { return written_.load(std::memory_order_acquire); }
    std::size_t capacity() const noexcept { return data_.size(); }

  private:
    static_assert(std::atomic<float>::is_always_lock_free);
    static_assert(std::atomic<std::int64_t>::is_always_lock_free);

    std::vector<std::atomic<float>> data_;
    std::size_t mask_;
    // Announced before the samples are stored, so a reader also notices a write in progress.
    std::atomic<std::int64_t> reserved_{0};
    std::atomic<std::int64_t> written_{0};
};

} // namespace tuner
