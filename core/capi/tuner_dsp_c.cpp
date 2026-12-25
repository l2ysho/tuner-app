#include "tuner_dsp_c.h"

#include "tuner/analyzer.hpp"
#include "tuner/detector.hpp"
#include "tuner/ring.hpp"

#include <new>
#include <variant>

struct tdsp_detector {
    std::variant<tuner::PitchDetector, tuner::YinDetector> impl;
};

struct tdsp_ring {
    tuner::SampleRing impl;
};

struct tdsp_analyzer {
    tuner::Analyzer impl;
};

namespace {

tuner::DetectorConfig toCpp(const tdsp_detector_config &c) {
    tuner::DetectorConfig out;
    out.sampleRate = c.sample_rate;
    out.window = c.window;
    out.minHz = c.min_hz;
    out.maxHz = c.max_hz;
    out.clarityThreshold = c.clarity_threshold;
    out.gateDb = c.gate_db;
    return out;
}

tdsp_pitch toC(const tuner::PitchResult &r) { return {r.hz, r.clarity, r.rmsDb, r.voiced}; }

tdsp_reading toC(const tuner::Reading &r) {
    const tuner::TunerState &s = r.state;
    return {s.midi, s.stringIndex, s.hz, s.cents, r.rmsDb, s.voiced, s.locked, s.idle};
}

} // namespace

extern "C" {

tdsp_detector_config tdsp_detector_config_default(void) {
    const tuner::DetectorConfig d;
    return {d.sampleRate, d.window, d.minHz, d.maxHz, d.clarityThreshold, d.gateDb};
}

tdsp_detector *tdsp_detector_create(tdsp_algorithm algorithm, const tdsp_detector_config *config) {
    const tuner::DetectorConfig cfg = config ? toCpp(*config) : tuner::DetectorConfig{};
    // The C ABI must not let bad_alloc escape into Swift or JNI.
    try {
        if (algorithm == TDSP_ALGORITHM_YIN) {
            return new tdsp_detector{tuner::YinDetector(cfg)};
        }
        return new tdsp_detector{tuner::PitchDetector(cfg)};
    } catch (const std::bad_alloc &) {
        return nullptr;
    }
}

void tdsp_detector_destroy(tdsp_detector *detector) { delete detector; }

tdsp_pitch tdsp_detector_process(tdsp_detector *detector, const float *samples, size_t count) {
    return std::visit([&](auto &d) { return toC(d.process(samples, count)); }, detector->impl);
}

tdsp_ring *tdsp_ring_create(size_t capacity) {
    try {
        return new tdsp_ring{tuner::SampleRing(capacity)};
    } catch (const std::bad_alloc &) {
        return nullptr;
    }
}

void tdsp_ring_destroy(tdsp_ring *ring) { delete ring; }

void tdsp_ring_write(tdsp_ring *ring, const float *samples, size_t count) {
    ring->impl.write(samples, count);
}

tdsp_analyzer *tdsp_analyzer_create(const tdsp_ring *ring, float sample_rate, float min_hz) {
    try {
        return new tdsp_analyzer{tuner::Analyzer(ring->impl, sample_rate, min_hz)};
    } catch (const std::bad_alloc &) {
        return nullptr;
    }
}

void tdsp_analyzer_destroy(tdsp_analyzer *analyzer) { delete analyzer; }

size_t tdsp_analyzer_hop(const tdsp_analyzer *analyzer) { return analyzer->impl.hop(); }

bool tdsp_analyzer_poll(tdsp_analyzer *analyzer, tdsp_reading *out) {
    const auto reading = analyzer->impl.poll();
    if (!reading) {
        return false;
    }
    *out = toC(*reading);
    return true;
}

bool tdsp_analyzer_set_min_hz(tdsp_analyzer *analyzer, float min_hz) {
    try {
        analyzer->impl.setMinHz(min_hz);
        return true;
    } catch (const std::bad_alloc &) {
        return false;
    }
}

void tdsp_analyzer_set_tuning(tdsp_analyzer *analyzer, const float *string_hz, size_t count) {
    analyzer->impl.tuner().setTuning(string_hz, string_hz ? count : 0);
}

void tdsp_analyzer_set_reference(tdsp_analyzer *analyzer, float a4_hz) {
    analyzer->impl.tuner().setReference(a4_hz);
}

void tdsp_analyzer_set_tolerance(tdsp_analyzer *analyzer, float cents) {
    analyzer->impl.tuner().setTolerance(cents);
}

void tdsp_analyzer_set_manual_string(tdsp_analyzer *analyzer, int index) {
    analyzer->impl.tuner().setManualString(index);
}

void tdsp_analyzer_reset(tdsp_analyzer *analyzer) { analyzer->impl.tuner().reset(); }

} // extern "C"
