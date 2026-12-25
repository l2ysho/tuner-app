#ifndef TUNER_DSP_C_H
#define TUNER_DSP_C_H

/* C ABI over the C++ core: the only surface Swift and JNI see. */

#include <stdbool.h>
#include <stddef.h>

#ifdef __cplusplus
extern "C" {
#endif

typedef enum { TDSP_ALGORITHM_MPM = 0, TDSP_ALGORITHM_YIN = 1 } tdsp_algorithm;

typedef struct {
    float sample_rate;
    int window;
    float min_hz;
    float max_hz;
    float clarity_threshold;
    float gate_db;
} tdsp_detector_config;

typedef struct {
    float hz;
    float clarity;
    float rms_db;
    bool voiced;
} tdsp_pitch;

/* One analysed hop. */
typedef struct {
    int midi;
    int string_index; /* -1 in chromatic mode */
    float hz;
    float cents;
    float rms_db;
    bool voiced;
    bool locked;
    bool idle;
} tdsp_reading;

typedef struct tdsp_detector tdsp_detector;
typedef struct tdsp_ring tdsp_ring;
typedef struct tdsp_analyzer tdsp_analyzer;

tdsp_detector_config tdsp_detector_config_default(void);
/* Returns NULL if allocation fails. */
tdsp_detector *tdsp_detector_create(tdsp_algorithm algorithm, const tdsp_detector_config *config);
void tdsp_detector_destroy(tdsp_detector *detector);
/* Real-time safe: no allocation, no locks. Analyses the last `window` samples. */
tdsp_pitch tdsp_detector_process(tdsp_detector *detector, const float *samples, size_t count);

/* Lock-free ring between one audio thread and one analysis thread. `capacity` must be a power of
 * two. Returns NULL if allocation fails. */
tdsp_ring *tdsp_ring_create(size_t capacity);
void tdsp_ring_destroy(tdsp_ring *ring);
/* Real-time safe. */
void tdsp_ring_write(tdsp_ring *ring, const float *samples, size_t count);

/* High-pass filter, detector and tuner state machine over the ring. Use from one thread. The ring
 * must outlive the analyzer and hold 32768 samples to cover every sample rate.
 * Returns NULL if allocation fails. */
tdsp_analyzer *tdsp_analyzer_create(const tdsp_ring *ring, float sample_rate, float min_hz);
void tdsp_analyzer_destroy(tdsp_analyzer *analyzer);
/* Samples between two readings at this sample rate. */
size_t tdsp_analyzer_hop(const tdsp_analyzer *analyzer);
/* Processes every complete hop and stores the newest reading. False when there is none. */
bool tdsp_analyzer_poll(tdsp_analyzer *analyzer, tdsp_reading *out);
/* Lowest pitch to look for. Allocates; false (and no change) if that fails. */
bool tdsp_analyzer_set_min_hz(tdsp_analyzer *analyzer, float min_hz);
/* Empty tuning = chromatic mode. */
void tdsp_analyzer_set_tuning(tdsp_analyzer *analyzer, const float *string_hz, size_t count);
void tdsp_analyzer_set_reference(tdsp_analyzer *analyzer, float a4_hz);
void tdsp_analyzer_set_tolerance(tdsp_analyzer *analyzer, float cents);
/* -1 = auto string detection. */
void tdsp_analyzer_set_manual_string(tdsp_analyzer *analyzer, int index);
/* Drops the smoothing history so the next note does not start from the last one. */
void tdsp_analyzer_reset(tdsp_analyzer *analyzer);

#ifdef __cplusplus
}
#endif

#endif
