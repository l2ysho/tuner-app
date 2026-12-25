#include "tuner/ring.hpp"

#include <bit>
#include <cassert>

namespace tuner {

SampleRing::SampleRing(std::size_t capacity) : data_(capacity), mask_(capacity - 1) {
    assert(std::has_single_bit(capacity));
}

void SampleRing::write(const float *samples, std::size_t count) noexcept {
    const std::int64_t start = written_.load(std::memory_order_relaxed);
    const std::int64_t end = start + static_cast<std::int64_t>(count);
    reserved_.store(end, std::memory_order_relaxed);
    std::atomic_thread_fence(std::memory_order_release);
    for (std::size_t i = 0; i < count; ++i) {
        data_[(static_cast<std::size_t>(start) + i) & mask_].store(samples[i],
                                                                   std::memory_order_relaxed);
    }
    written_.store(end, std::memory_order_release);
}

bool SampleRing::read(std::int64_t end, std::size_t count, float *out) const noexcept {
    const std::int64_t begin = end - static_cast<std::int64_t>(count);
    const auto capacity = static_cast<std::int64_t>(data_.size());
    const std::int64_t written = totalWritten();
    if (begin < 0 || end > written || written - begin > capacity) {
        return false;
    }
    for (std::size_t i = 0; i < count; ++i) {
        out[i] =
            data_[(static_cast<std::size_t>(begin) + i) & mask_].load(std::memory_order_relaxed);
    }
    std::atomic_thread_fence(std::memory_order_acquire);
    return reserved_.load(std::memory_order_relaxed) - begin <= capacity;
}

} // namespace tuner
