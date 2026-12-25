#pragma once

#include <array>
#include <cstddef>

namespace tuner {

// Fourth-order Butterworth high-pass for a continuous stream. Handling noise and DC below the
// lowest string hide the zero crossings the detectors rely on. process() does not allocate.
class HighPass {
  public:
    HighPass(float sampleRate, float cutoffHz) noexcept;
    void process(float *samples, std::size_t count) noexcept; // in place
    void reset() noexcept;

  private:
    struct Section {
        double b0, b1, b2, a1, a2;
        double z1 = 0.0;
        double z2 = 0.0;
    };
    std::array<Section, 2> sections_{};
};

} // namespace tuner
