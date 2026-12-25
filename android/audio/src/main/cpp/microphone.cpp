#include "microphone.hpp"

namespace tuner::android {

bool Microphone::open(bool unprocessed) {
    oboe::AudioStreamBuilder builder;
    // No sample rate: the native one avoids a resampler, and the analyzer takes any rate.
    builder.setDirection(oboe::Direction::Input)
        ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
        ->setSharingMode(oboe::SharingMode::Shared)
        ->setFormat(oboe::AudioFormat::Float)
        ->setFormatConversionAllowed(true)
        ->setChannelCount(oboe::ChannelCount::Mono)
        ->setChannelConversionAllowed(true)
        ->setInputPreset(unprocessed ? oboe::InputPreset::Unprocessed
                                     : oboe::InputPreset::VoiceRecognition)
        ->setDataCallback(this)
        ->setErrorCallback(this);
    return builder.openStream(stream_) == oboe::Result::OK;
}

void Microphone::close() {
    if (stream_) {
        stream_->stop();
        stream_->close();
        stream_.reset();
    }
}

oboe::DataCallbackResult Microphone::onAudioReady(oboe::AudioStream * /*stream*/, void *data,
                                                  int32_t frames) {
    tdsp_ring_write(ring_, static_cast<const float *>(data), static_cast<size_t>(frames));
    return oboe::DataCallbackResult::Continue;
}

void Microphone::onErrorAfterClose(oboe::AudioStream * /*stream*/, oboe::Result /*error*/) {
    lost_.store(true, std::memory_order_release);
}

} // namespace tuner::android
