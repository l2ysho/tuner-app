#include "session.hpp"

namespace tuner::android {

namespace {
constexpr size_t kRingCapacity = 1 << 15;
}

std::unique_ptr<Session> Session::openManual(float minHz, float sampleRate) {
    std::unique_ptr<Session> session(new Session());
    session->ring_.reset(tdsp_ring_create(kRingCapacity));
    if (!session->ring_) {
        return nullptr;
    }
    session->analyzer_.reset(tdsp_analyzer_create(session->ring_.get(), sampleRate, minHz));
    return session->analyzer_ ? std::move(session) : nullptr;
}

std::unique_ptr<Session> Session::openMicrophone(float minHz, bool unprocessed) {
    std::unique_ptr<Session> session(new Session());
    session->ring_.reset(tdsp_ring_create(kRingCapacity));
    if (!session->ring_) {
        return nullptr;
    }
    session->microphone_ = std::make_unique<Microphone>(session->ring_.get());
    if (!session->microphone_->open(unprocessed)) {
        return nullptr;
    }
    const auto sampleRate = static_cast<float>(session->microphone_->sampleRate());
    session->analyzer_.reset(tdsp_analyzer_create(session->ring_.get(), sampleRate, minHz));
    return session->analyzer_ ? std::move(session) : nullptr;
}

Session::Poll Session::poll(tdsp_reading &out) {
    if (microphone_ && microphone_->lost()) {
        return Poll::Lost;
    }
    return tdsp_analyzer_poll(analyzer_.get(), &out) ? Poll::Reading : Poll::Nothing;
}

} // namespace tuner::android
