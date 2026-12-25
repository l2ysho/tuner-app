#pragma once

#include "microphone.hpp"
#include "tuner_dsp_c.h"

#include <memory>

namespace tuner::android {

struct RingDeleter {
    void operator()(tdsp_ring *ring) const { tdsp_ring_destroy(ring); }
};
struct AnalyzerDeleter {
    void operator()(tdsp_analyzer *analyzer) const { tdsp_analyzer_destroy(analyzer); }
};

// One run of the tuner: ring, analyzer and, unless samples are written by hand, the microphone.
class Session {
  public:
    enum class Poll { Nothing, Reading, Lost };

    // nullptr when the microphone cannot be opened or memory runs out.
    static std::unique_ptr<Session> openMicrophone(float minHz, bool unprocessed);
    // Fed through write(): demo mode and tests.
    static std::unique_ptr<Session> openManual(float minHz, float sampleRate);

    bool start() { return !microphone_ || microphone_->start(); }
    Poll poll(tdsp_reading &out);
    void write(const float *samples, size_t count) { tdsp_ring_write(ring_.get(), samples, count); }
    tdsp_analyzer *analyzer() { return analyzer_.get(); }

  private:
    Session() = default;

    // Destroyed bottom up: the microphone writes into the ring until it is closed.
    std::unique_ptr<tdsp_ring, RingDeleter> ring_;
    std::unique_ptr<tdsp_analyzer, AnalyzerDeleter> analyzer_;
    std::unique_ptr<Microphone> microphone_;
};

} // namespace tuner::android
