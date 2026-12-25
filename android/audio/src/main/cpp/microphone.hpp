#pragma once

#include "tuner_dsp_c.h"

#include <oboe/Oboe.h>

#include <atomic>
#include <memory>

namespace tuner::android {

// Microphone input through Oboe. The data callback runs on the real-time audio thread and only
// writes into the ring: no allocation, no locks, no JNI.
class Microphone : public oboe::AudioStreamDataCallback, public oboe::AudioStreamErrorCallback {
  public:
    // `ring` must outlive the microphone.
    explicit Microphone(tdsp_ring *ring) : ring_(ring) {}
    ~Microphone() override { close(); }
    Microphone(const Microphone &) = delete;
    Microphone &operator=(const Microphone &) = delete;

    // `unprocessed`: the device has an input without gain control and noise suppression, which
    // would bend the pitch.
    bool open(bool unprocessed);
    bool start() { return stream_ && stream_->requestStart() == oboe::Result::OK; }
    void close();

    int sampleRate() const { return stream_ ? stream_->getSampleRate() : 0; }
    // The device went away or the audio server restarted; open a new microphone.
    bool lost() const { return lost_.load(std::memory_order_acquire); }

    oboe::DataCallbackResult onAudioReady(oboe::AudioStream *stream, void *data,
                                          int32_t frames) override;
    void onErrorAfterClose(oboe::AudioStream *stream, oboe::Result error) override;

  private:
    tdsp_ring *ring_;
    std::shared_ptr<oboe::AudioStream> stream_;
    std::atomic<bool> lost_{false};
};

} // namespace tuner::android
