#pragma once

#include "tuner/detector.hpp"
#include "tuner/filter.hpp"
#include "tuner/ring.hpp"
#include "tuner/tuner.hpp"

#include <cstddef>
#include <cstdint>
#include <optional>
#include <vector>

namespace tuner {

// One analysed hop: the tuner state plus the raw level.
struct Reading {
    TunerState state;
    float rmsDb = -120.0f;
};

// Everything between the sample ring and the UI: high-pass filter, detector and tuner state
// machine over overlapping windows. Not thread-safe: use one instance from one thread.
class Analyzer {
  public:
    // At 44.1 and 48 kHz. Both grow with the sample rate, so a window always spans ~85 ms;
    // otherwise a 96 kHz interface would lose the low bass strings.
    static constexpr std::size_t kWindow = 4096;
    static constexpr std::size_t kHop = 512;

    // `ring` must outlive the analyzer and hold at least two windows.
    Analyzer(const SampleRing &ring, float sampleRate, float minHz);

    // Processes every complete hop that is available and returns the newest reading, if any.
    // Does not allocate.
    std::optional<Reading> poll() noexcept;

    // Lowest pitch to look for. Allocates a new detector when the value changes.
    void setMinHz(float minHz);
    Tuner &tuner() noexcept { return tuner_; }

    std::size_t window() const noexcept { return raw_.size(); }
    std::size_t hop() const noexcept { return hop_; }

  private:
    bool appendHop() noexcept;
    Reading analyse() noexcept;

    const SampleRing &ring_;
    float sampleRate_;
    float minHz_;
    std::size_t hop_;
    // The latest samples, newest last, before and after the filter. The filter needs a continuous
    // stream, so it runs once per hop and not once per overlapping window.
    std::vector<float> raw_;
    std::vector<float> filtered_;
    PitchDetector detector_;
    HighPass highPass_;
    Tuner tuner_;
    std::size_t filled_ = 0;
    std::int64_t processedEnd_ = 0;
};

} // namespace tuner
