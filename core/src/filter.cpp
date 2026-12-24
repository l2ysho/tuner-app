#include "tuner/filter.hpp"

#include <cmath>
#include <numbers>

namespace tuner {

HighPass::HighPass(float sampleRate, float cutoffHz) noexcept {
    constexpr std::array<double, 2> kButterworthQ = {0.541196100146197, 1.306562964876377};
    const double w = 2.0 * std::numbers::pi * cutoffHz / sampleRate;
    const double cosW = std::cos(w);
    for (std::size_t i = 0; i < sections_.size(); ++i) {
        const double alpha = std::sin(w) / (2.0 * kButterworthQ[i]);
        const double a0 = 1.0 + alpha;
        const double b0 = (1.0 + cosW) / 2.0 / a0;
        sections_[i] = {b0, -2.0 * b0, b0, -2.0 * cosW / a0, (1.0 - alpha) / a0};
    }
}

void HighPass::process(float *samples, std::size_t count) noexcept {
    for (std::size_t i = 0; i < count; ++i) {
        double x = samples[i];
        for (Section &s : sections_) {
            const double y = s.b0 * x + s.z1;
            s.z1 = s.b1 * x - s.a1 * y + s.z2;
            s.z2 = s.b2 * x - s.a2 * y;
            x = y;
        }
        samples[i] = static_cast<float>(x);
    }
}

void HighPass::reset() noexcept {
    for (Section &s : sections_) {
        s.z1 = 0.0;
        s.z2 = 0.0;
    }
}

} // namespace tuner
