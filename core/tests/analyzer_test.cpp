#include "support/synth.hpp"

#include "tuner/analyzer.hpp"

#include <catch2/catch_test_macros.hpp>
#include <catch2/generators/catch_generators.hpp>

#include <array>
#include <cmath>
#include <numeric>
#include <optional>
#include <thread>

using namespace tuner;

namespace {

constexpr std::size_t kRingCapacity = 1 << 15;
constexpr std::array<float, 6> kStandard = {82.4069f, 110.0f,   146.832f,
                                            195.998f, 246.942f, 329.628f};
constexpr std::array<float, 5> kFiveStringBass = {30.8677f, 41.2034f, 55.0f, 73.4162f, 97.9989f};

// A string at the level of a phone microphone, with optional rumble at the same level.
synth::Signal stringSignal(double hz, double sampleRate, std::size_t n, double rumbleHz = 0.0,
                           float dc = 0.0f) {
    auto s = synth::harmonics(hz, sampleRate, n, 1, 8, 1.0);
    if (rumbleHz > 0.0) {
        auto rumble = synth::sine(rumbleHz, sampleRate, n);
        for (float &v : rumble) {
            v *= 1.2f;
        }
        s = synth::mix(s, rumble);
    }
    for (float &v : s) {
        v = 0.02f * v + dc;
    }
    return s;
}

std::optional<Reading> feed(SampleRing &ring, Analyzer &analyzer, const synth::Signal &signal) {
    std::optional<Reading> latest;
    for (std::size_t i = 0; i + analyzer.hop() <= signal.size(); i += analyzer.hop()) {
        ring.write(signal.data() + i, analyzer.hop());
        if (const auto r = analyzer.poll()) {
            latest = r;
        }
    }
    return latest;
}

} // namespace

TEST_CASE("Ring: wraps, and rejects stale and future reads", "[ring]") {
    SampleRing ring(8);
    synth::Signal data(12);
    std::iota(data.begin(), data.end(), 0.0f);
    ring.write(data.data(), data.size());

    synth::Signal out(4, -1.0f);
    REQUIRE(ring.read(12, 4, out.data()));
    CHECK(out == synth::Signal{8, 9, 10, 11});
    CHECK_FALSE(ring.read(6, 4, out.data()));
    CHECK_FALSE(ring.read(13, 4, out.data()));
    CHECK_FALSE(ring.read(2, 4, out.data()));
}

TEST_CASE("Ring: a lapped reader never gets mixed samples", "[ring]") {
    constexpr std::size_t kBlock = 64;
    constexpr int kBlocks = 20000;
    SampleRing ring(256);
    std::thread writer([&ring] {
        synth::Signal block(kBlock);
        for (int b = 0; b < kBlocks; ++b) {
            std::fill(block.begin(), block.end(), static_cast<float>(b));
            ring.write(block.data(), kBlock);
        }
    });
    int torn = 0;
    synth::Signal out(kBlock);
    while (ring.totalWritten() < static_cast<std::int64_t>(kBlock) * kBlocks) {
        const std::int64_t end = ring.totalWritten();
        if (end > 0 && ring.read(end, kBlock, out.data())) {
            const auto expected = static_cast<float>(end / static_cast<std::int64_t>(kBlock) - 1);
            for (const float v : out) {
                torn += v != expected ? 1 : 0;
            }
        }
    }
    writer.join();
    CHECK(torn == 0);
}

TEST_CASE("Analyzer: one reading per hop once the window is full", "[analyzer]") {
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, 48000.0f, 50.0f);
    analyzer.tuner().setTuning(kStandard);
    CHECK_FALSE(analyzer.poll());

    const auto signal = stringSignal(195.998, 48000.0, 12 * Analyzer::kHop);
    int readings = 0;
    std::optional<Reading> last;
    for (std::size_t i = 0; i < signal.size(); i += Analyzer::kHop) {
        ring.write(signal.data() + i, Analyzer::kHop);
        if (const auto r = analyzer.poll()) {
            ++readings;
            last = r;
        }
    }
    CHECK(readings == 12 - static_cast<int>(Analyzer::kWindow / Analyzer::kHop) + 1);
    REQUIRE(last);
    CHECK(last->state.voiced);
    CHECK(last->state.midi == 55);
}

TEST_CASE("Analyzer: rumble and DC do not hide a string", "[analyzer][golden]") {
    const double rumbleHz = GENERATE(15.0, 25.0);
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, 48000.0f, 50.0f);
    analyzer.tuner().setTuning(kStandard);
    const auto r = feed(ring, analyzer, stringSignal(110.0, 48000.0, 48000, rumbleHz, 0.05f));
    REQUIRE(r);
    CHECK(r->state.voiced);
    CHECK(r->state.stringIndex == 1);
    CHECK(std::abs(r->state.cents) < 1.0f);
}

TEST_CASE("Analyzer: rumble falls back to the filter in the low range", "[analyzer][golden]") {
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, 48000.0f, 28.0f);
    analyzer.tuner().setTuning(kFiveStringBass);
    const auto r = feed(ring, analyzer, stringSignal(97.9989, 48000.0, 96000, 8.0, 0.05f));
    REQUIRE(r);
    CHECK(r->state.voiced);
    CHECK(r->state.stringIndex == 4);
    CHECK(std::abs(r->state.cents) < 1.0f);
}

TEST_CASE("Analyzer: low B reads at every sample rate", "[analyzer][golden]") {
    const float sampleRate = GENERATE(44100.0f, 48000.0f, 88200.0f, 96000.0f, 192000.0f);
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, sampleRate, 27.5f);
    analyzer.tuner().setTuning(kFiveStringBass);
    const auto n = static_cast<std::size_t>(sampleRate / 2.0f);
    const auto r = feed(ring, analyzer, stringSignal(30.8677, sampleRate, n));
    REQUIRE(r);
    CHECK(r->state.voiced);
    CHECK(r->state.stringIndex == 0);
    CHECK(std::abs(r->state.cents) < 1.0f);
}

TEST_CASE("Analyzer: a new note settles within 150 ms", "[analyzer][golden]") {
    const std::size_t index = GENERATE(0u, 1u, 2u, 3u, 4u);
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, 48000.0f, 27.5f);
    analyzer.tuner().setTuning(kFiveStringBass);
    analyzer.tuner().setManualString(static_cast<int>(index));

    constexpr std::size_t kOnset = 9600;
    synth::Signal signal(kOnset, 0.0f);
    const auto note = stringSignal(kFiveStringBass[index], 48000.0, 38400);
    signal.insert(signal.end(), note.begin(), note.end());
    std::size_t unsettled = 0;
    for (std::size_t i = 0; i + Analyzer::kHop <= signal.size(); i += Analyzer::kHop) {
        ring.write(signal.data() + i, Analyzer::kHop);
        const auto r = analyzer.poll();
        if (r && (!r->state.voiced || std::abs(r->state.cents) > 1.5f)) {
            unsettled = i + Analyzer::kHop;
        }
    }
    INFO("string " << index << " settled " << (unsettled - kOnset) / 48.0 << " ms after the onset");
    CHECK(unsettled <= kOnset + 7200);
}

TEST_CASE("Analyzer: a reader that falls behind skips to the newest audio", "[analyzer]") {
    const std::size_t count = GENERATE(12000u, 40000u); // backlog, and lapped by the writer
    SampleRing ring(kRingCapacity / 2);
    Analyzer analyzer(ring, 48000.0f, 50.0f);
    analyzer.tuner().setTuning(kStandard);
    const auto signal = stringSignal(195.998, 48000.0, count);
    ring.write(signal.data(), signal.size());
    const auto r = analyzer.poll();
    REQUIRE(r);
    CHECK(r->state.midi == 55);
    CHECK_FALSE(analyzer.poll());
}

TEST_CASE("Analyzer: setMinHz opens the low range for a running stream", "[analyzer]") {
    SampleRing ring(kRingCapacity);
    Analyzer analyzer(ring, 48000.0f, 50.0f);
    analyzer.tuner().setTuning(kFiveStringBass);
    analyzer.setMinHz(27.5f);
    const auto r = feed(ring, analyzer, stringSignal(30.8677, 48000.0, 24000));
    REQUIRE(r);
    CHECK(r->state.voiced);
    CHECK(r->state.stringIndex == 0);
}
