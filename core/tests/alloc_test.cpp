// Fails if process(), ring writes or poll() touch the heap: the audio path must not allocate.
// A separate binary because it replaces the global operator new.

#include "support/synth.hpp"
#include "tuner_dsp_c.h"

#include <cstdio>
#include <cstdlib>
#include <new>

namespace {
bool gCounting = false;
int gAllocations = 0;
} // namespace

// The nothrow form must be replaced too: ASan on Linux rejects its own new paired with our delete.
void *operator new(std::size_t size, const std::nothrow_t &) noexcept {
    if (gCounting) {
        ++gAllocations;
    }
    return std::malloc(size == 0 ? 1 : size);
}
void *operator new(std::size_t size) {
    if (void *p = operator new(size, std::nothrow)) {
        return p;
    }
    throw std::bad_alloc();
}
void operator delete(void *p) noexcept { std::free(p); }
void operator delete(void *p, std::size_t) noexcept { std::free(p); }

int main() {
    using namespace tuner;
    auto signal = synth::saw(110.0, 48000.0, 4096);
    synth::scaleToDb(signal, -20.0);
    const float strings[] = {82.4069f, 110.0f, 146.832f, 195.998f, 246.942f, 329.628f};

    int failures = 0;
    const auto check = [&failures](const char *what, auto &&body) {
        gAllocations = 0;
        gCounting = true;
        for (int i = 0; i < 20; ++i) {
            body();
        }
        gCounting = false;
        if (gAllocations != 0) {
            std::fprintf(stderr, "FAIL: %s allocated %d times\n", what, gAllocations);
            ++failures;
        }
    };

    for (const auto algorithm : {TDSP_ALGORITHM_MPM, TDSP_ALGORITHM_YIN}) {
        tdsp_detector *detector = tdsp_detector_create(algorithm, nullptr);
        check(algorithm == TDSP_ALGORITHM_MPM ? "MPM process()" : "YIN process()",
              [&] { tdsp_detector_process(detector, signal.data(), signal.size()); });
        tdsp_detector_destroy(detector);
    }

    tdsp_ring *ring = tdsp_ring_create(1 << 15);
    tdsp_analyzer *analyzer = tdsp_analyzer_create(ring, 48000.0f, 28.0f);
    tdsp_analyzer_set_tuning(analyzer, strings, 6);
    tdsp_reading reading{};
    check("ring write and analyzer poll()", [&] {
        tdsp_ring_write(ring, signal.data(), signal.size());
        tdsp_analyzer_poll(analyzer, &reading);
    });
    if (!reading.voiced) {
        std::fprintf(stderr, "FAIL: the analyzer never reached the detector\n");
        ++failures;
    }
    tdsp_analyzer_destroy(analyzer);
    tdsp_ring_destroy(ring);
    return failures == 0 ? EXIT_SUCCESS : EXIT_FAILURE;
}
