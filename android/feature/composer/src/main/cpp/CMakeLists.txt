cmake_minimum_required(VERSION 3.22.1)
project(opencode_dictation LANGUAGES C CXX)

include(FetchContent)
set(CMAKE_POSITION_INDEPENDENT_CODE ON)
set(BUILD_SHARED_LIBS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_TESTS OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_EXAMPLES OFF CACHE BOOL "" FORCE)
set(WHISPER_BUILD_SERVER OFF CACHE BOOL "" FORCE)
set(GGML_NATIVE OFF CACHE BOOL "" FORCE)
set(GGML_OPENMP OFF CACHE BOOL "" FORCE)
if(ANDROID_ABI STREQUAL "arm64-v8a")
    # Enable dot-product and FP16 SIMD instructions; generic armv8-a leaves them out.
    set(GGML_CPU_ARM_ARCH "armv8.2-a+dotprod+fp16" CACHE STRING "" FORCE)
endif()

# whisper.cpp v1.8.3, pinned to the release commit and archive digest.
FetchContent_Declare(whisper
    URL https://codeload.github.com/ggml-org/whisper.cpp/tar.gz/2eeeba56e9edd762b4b38467bab96c2517163158
    URL_HASH SHA256=089b898aa83b24a8321e0fd554eeb0967fb03dd687e27f6374c72d3363b5b429
)
FetchContent_MakeAvailable(whisper)

# Upstream sets exp_n_audio_ctx only after language auto-detection, so "auto" first encodes a
# full padded 30-second window on top of the real one. Apply the window limit beforehand.
set(WHISPER_CPP_SOURCE "${whisper_SOURCE_DIR}/src/whisper.cpp")
file(READ "${WHISPER_CPP_SOURCE}" WHISPER_CPP_CONTENT)
set(WHISPER_AUDIO_CTX_BLOCK "    // overwrite audio_ctx, max allowed is hparams.n_audio_ctx\n    if (params.audio_ctx > whisper_n_audio_ctx(ctx)) {\n        WHISPER_LOG_ERROR(\"%s: audio_ctx is larger than the maximum allowed (%d > %d)\\n\", __func__, params.audio_ctx, whisper_n_audio_ctx(ctx));\n        return -5;\n    }\n    state->exp_n_audio_ctx = params.audio_ctx;\n")
set(WHISPER_AUTO_DETECT_ANCHOR "    // auto-detect language if not specified\n")
string(FIND "${WHISPER_CPP_CONTENT}" "${WHISPER_AUDIO_CTX_BLOCK}" AUDIO_CTX_POS)
string(FIND "${WHISPER_CPP_CONTENT}" "${WHISPER_AUTO_DETECT_ANCHOR}" DETECT_POS)
if(AUDIO_CTX_POS EQUAL -1 OR DETECT_POS EQUAL -1)
    message(FATAL_ERROR "whisper.cpp audio_ctx patch anchors not found")
endif()
if(AUDIO_CTX_POS GREATER DETECT_POS)
    string(REPLACE "${WHISPER_AUDIO_CTX_BLOCK}" "" WHISPER_CPP_CONTENT "${WHISPER_CPP_CONTENT}")
    string(REPLACE "${WHISPER_AUTO_DETECT_ANCHOR}" "${WHISPER_AUDIO_CTX_BLOCK}\n${WHISPER_AUTO_DETECT_ANCHOR}" WHISPER_CPP_CONTENT "${WHISPER_CPP_CONTENT}")
    file(WRITE "${WHISPER_CPP_SOURCE}" "${WHISPER_CPP_CONTENT}")
endif()

add_library(opencode_whisper SHARED whisper_jni.cpp)
target_compile_features(opencode_whisper PRIVATE cxx_std_17)
target_link_libraries(opencode_whisper PRIVATE whisper)
