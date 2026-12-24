#include "support/synth.hpp"
#include "tuner/detector.hpp"
#include "tuner/filter.hpp"
#include "tuner/note.hpp"

#include <catch2/catch_test_macros.hpp>
#include <catch2/generators/catch_generators.hpp>

#include <cmath>

using namespace tuner;

namespace {

constexpr std::size_t kWindow = 4096;
constexpr std::size_t kLength = 48000;
constexpr float kCutoffHz = 35.0f;

PitchResult detectTail(const synth::Signal &s) {
    DetectorConfig cfg;
    cfg.gateDb = -80.0f;
    PitchDetector d(cfg);
    return d.process(s.data() + s.size() - kWindow, kWindow);
}

} // namespace

TEST_CASE("a quiet string is found under DC offset and rumble", "[filter]") {
    const double rumbleHz = GENERATE(0.0, 8.0, 15.0, 25.0);
    auto signal = synth::saw(110.0, 48000.0, kLength);
    synth::scaleToDb(signal, -40.0);
    if (rumbleHz > 0.0) {
        auto rumble = synth::sine(rumbleHz, 48000.0, kLength, 0.4);
        synth::scaleToDb(rumble, -40.0);
        signal = synth::mix(signal, rumble);
    } else {
        for (float &x : signal) {
            x += 0.05f;
        }
    }
    REQUIRE_FALSE(detectTail(signal).voiced);

    HighPass filter(48000.0f, kCutoffHz);
    filter.process(signal.data(), signal.size());
    const auto result = detectTail(signal);
    INFO("rumble=" << rumbleHz << " hz=" << result.hz << " clarity=" << result.clarity);
    REQUIRE(result.voiced);
    CHECK(std::abs(cents(result.hz, 110.0f)) <= 1.0f);
}

TEST_CASE("the filter does not shift the pitch of any string", "[filter]") {
    const int midi = GENERATE(35, 40, 45, 50, 55, 59, 64);
    const float hz = midiToHz(midi);
    auto signal = synth::saw(hz, 48000.0, kLength);
    synth::scaleToDb(signal, -20.0);
    const auto unfiltered = detectTail(signal);
    HighPass filter(48000.0f, kCutoffHz);
    filter.process(signal.data(), signal.size());
    const auto result = detectTail(signal);
    REQUIRE(result.voiced);
    CHECK(std::abs(cents(result.hz, unfiltered.hz)) <= 0.05f);
}

TEST_CASE("block size does not change the output and reset clears the state", "[filter]") {
    const auto input = synth::whiteNoise(2048, 7);
    auto whole = input;
    auto blocks = input;
    HighPass a(48000.0f, kCutoffHz);
    HighPass b(48000.0f, kCutoffHz);
    a.process(whole.data(), whole.size());
    for (std::size_t i = 0; i < blocks.size(); i += 256) {
        b.process(blocks.data() + i, 256);
    }
    CHECK(whole == blocks);

    auto again = input;
    a.reset();
    a.process(again.data(), again.size());
    CHECK(again == whole);
}
