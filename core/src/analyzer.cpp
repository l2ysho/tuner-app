#include "tuner/analyzer.hpp"

#include <algorithm>
#include <cassert>

namespace tuner {

namespace {

// If the reader falls this many hops behind, it analyses only the newest audio.
constexpr std::int64_t kMaxBacklogHops = 4;

std::size_t rateFactor(float sampleRate) {
    return sampleRate <= 48000.0f ? 1 : sampleRate <= 96000.0f ? 2 : 4;
}

DetectorConfig detectorConfig(float sampleRate, float minHz) {
    DetectorConfig cfg;
    cfg.sampleRate = sampleRate;
    cfg.window = static_cast<int>(Analyzer::kWindow * rateFactor(sampleRate));
    cfg.minHz = minHz;
    return cfg;
}

HighPass makeHighPass(float sampleRate, float minHz) { return {sampleRate, minHz * 0.7f}; }

} // namespace

Analyzer::Analyzer(const SampleRing &ring, float sampleRate, float minHz)
    : ring_(ring), sampleRate_(sampleRate), minHz_(minHz), hop_(kHop * rateFactor(sampleRate)),
      raw_(kWindow * rateFactor(sampleRate)), filtered_(raw_.size()),
      detector_(detectorConfig(sampleRate, minHz)), highPass_(makeHighPass(sampleRate, minHz)) {
    assert(ring.capacity() >= 2 * raw_.size());
}

void Analyzer::setMinHz(float minHz) {
    if (minHz == minHz_) {
        return;
    }
    detector_ = PitchDetector(detectorConfig(sampleRate_, minHz));
    highPass_ = makeHighPass(sampleRate_, minHz);
    minHz_ = minHz;
}

std::optional<Reading> Analyzer::poll() noexcept {
    const auto hop = static_cast<std::int64_t>(hop_);
    const std::int64_t written = ring_.totalWritten();
    const bool behind = written - processedEnd_ > kMaxBacklogHops * hop;
    std::optional<Reading> latest;
    while (processedEnd_ + hop <= written) {
        processedEnd_ += hop;
        if (!appendHop()) {
            // Overwritten before it was read: start again with the newest window.
            processedEnd_ =
                std::max(processedEnd_, written - static_cast<std::int64_t>(raw_.size()));
            filled_ = 0;
            highPass_.reset();
            continue;
        }
        const bool newest = processedEnd_ + hop > written;
        if (filled_ == raw_.size() && (!behind || newest)) {
            latest = analyse();
        }
    }
    return latest;
}

bool Analyzer::appendHop() noexcept {
    const auto hop = static_cast<std::ptrdiff_t>(hop_);
    std::copy(raw_.begin() + hop, raw_.end(), raw_.begin());
    std::copy(filtered_.begin() + hop, filtered_.end(), filtered_.begin());
    if (!ring_.read(processedEnd_, hop_, &*(raw_.end() - hop))) {
        return false;
    }
    std::copy(raw_.end() - hop, raw_.end(), filtered_.end() - hop);
    highPass_.process(&*(filtered_.end() - hop), hop_);
    filled_ = std::min(filled_ + hop_, raw_.size());
    return true;
}

// The filter's own onset pulls strings below ~50 Hz flat for half a second, so with a low range it
// is only the fallback for a window that rumble has made unreadable.
Reading Analyzer::analyse() noexcept {
    const bool lowRange = minHz_ < 50.0f;
    const std::vector<float> &first = lowRange ? raw_ : filtered_;
    PitchResult pitch = detector_.process(first.data(), first.size());
    if (lowRange && !pitch.voiced) {
        pitch = detector_.process(filtered_.data(), filtered_.size());
    }
    const double time = static_cast<double>(processedEnd_) / sampleRate_;
    return {tuner_.push(pitch, time), pitch.rmsDb};
}

} // namespace tuner
