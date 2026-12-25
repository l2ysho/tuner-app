// JNI for NativeSession.kt. Every call for one session comes from the analysis thread.

#include "session.hpp"

#include <jni.h>

#include <array>

using tuner::android::Session;

namespace {

Session *session(jlong handle) { return reinterpret_cast<Session *>(handle); }

jlong release(std::unique_ptr<Session> s) { return reinterpret_cast<jlong>(s.release()); }

} // namespace

extern "C" {

JNIEXPORT jlong JNICALL Java_sk_riviatech_tuner_audio_NativeSession_openMicrophone(
    JNIEnv * /*env*/, jclass /*cls*/, jfloat minHz, jboolean unprocessed) {
    return release(Session::openMicrophone(minHz, unprocessed == JNI_TRUE));
}

JNIEXPORT jlong JNICALL Java_sk_riviatech_tuner_audio_NativeSession_openManual(JNIEnv * /*env*/,
                                                                               jclass /*cls*/,
                                                                               jfloat minHz,
                                                                               jfloat sampleRate) {
    return release(Session::openManual(minHz, sampleRate));
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_close(JNIEnv * /*env*/,
                                                                         jclass /*cls*/,
                                                                         jlong handle) {
    delete session(handle);
}

JNIEXPORT jboolean JNICALL Java_sk_riviatech_tuner_audio_NativeSession_start(JNIEnv * /*env*/,
                                                                             jclass /*cls*/,
                                                                             jlong handle) {
    return session(handle)->start() ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_write(
    JNIEnv *env, jclass /*cls*/, jlong handle, jfloatArray samples, jint count) {
    jfloat *data = env->GetFloatArrayElements(samples, nullptr);
    if (data == nullptr) {
        return;
    }
    session(handle)->write(data, static_cast<size_t>(count));
    env->ReleaseFloatArrayElements(samples, data, JNI_ABORT);
}

// Fills `out` in the order of NativeSession.toReading() and returns a Session::Poll value.
JNIEXPORT jint JNICALL Java_sk_riviatech_tuner_audio_NativeSession_poll(JNIEnv *env, jclass /*cls*/,
                                                                        jlong handle,
                                                                        jfloatArray out) {
    tdsp_reading r{};
    const Session::Poll result = session(handle)->poll(r);
    if (result == Session::Poll::Reading) {
        const std::array<jfloat, 8> values = {
            static_cast<jfloat>(r.midi),
            static_cast<jfloat>(r.string_index),
            r.hz,
            r.cents,
            r.rms_db,
            r.voiced ? 1.0f : 0.0f,
            r.locked ? 1.0f : 0.0f,
            r.idle ? 1.0f : 0.0f,
        };
        env->SetFloatArrayRegion(out, 0, static_cast<jsize>(values.size()), values.data());
    }
    return static_cast<jint>(result);
}

JNIEXPORT jboolean JNICALL Java_sk_riviatech_tuner_audio_NativeSession_setMinHz(JNIEnv * /*env*/,
                                                                                jclass /*cls*/,
                                                                                jlong handle,
                                                                                jfloat minHz) {
    return tdsp_analyzer_set_min_hz(session(handle)->analyzer(), minHz) ? JNI_TRUE : JNI_FALSE;
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_setTuning(JNIEnv *env,
                                                                             jclass /*cls*/,
                                                                             jlong handle,
                                                                             jfloatArray strings) {
    jfloat *hz = env->GetFloatArrayElements(strings, nullptr);
    if (hz == nullptr) {
        return;
    }
    tdsp_analyzer_set_tuning(session(handle)->analyzer(), hz,
                             static_cast<size_t>(env->GetArrayLength(strings)));
    env->ReleaseFloatArrayElements(strings, hz, JNI_ABORT);
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_setReference(JNIEnv * /*env*/,
                                                                                jclass /*cls*/,
                                                                                jlong handle,
                                                                                jfloat a4) {
    tdsp_analyzer_set_reference(session(handle)->analyzer(), a4);
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_setTolerance(JNIEnv * /*env*/,
                                                                                jclass /*cls*/,
                                                                                jlong handle,
                                                                                jfloat cents) {
    tdsp_analyzer_set_tolerance(session(handle)->analyzer(), cents);
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_setManualString(JNIEnv * /*env*/,
                                                                                   jclass /*cls*/,
                                                                                   jlong handle,
                                                                                   jint index) {
    tdsp_analyzer_set_manual_string(session(handle)->analyzer(), index);
}

JNIEXPORT void JNICALL Java_sk_riviatech_tuner_audio_NativeSession_reset(JNIEnv * /*env*/,
                                                                         jclass /*cls*/,
                                                                         jlong handle) {
    tdsp_analyzer_reset(session(handle)->analyzer());
}

} // extern "C"
