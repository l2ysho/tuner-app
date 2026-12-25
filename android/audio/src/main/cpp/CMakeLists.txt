cmake_minimum_required(VERSION 3.25)
project(tuner_android LANGUAGES C CXX)

add_subdirectory(${CMAKE_CURRENT_SOURCE_DIR}/../../../../../core core)
find_package(oboe REQUIRED CONFIG)

add_library(tuner_jni SHARED microphone.cpp session.cpp tuner_jni.cpp)
target_compile_options(tuner_jni PRIVATE -Wall -Wextra -Wpedantic -Werror)
target_link_libraries(tuner_jni PRIVATE tuner::dsp_c oboe::oboe)
