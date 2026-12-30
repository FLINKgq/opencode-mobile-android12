cmake_minimum_required(VERSION 3.22.1)
project(opencode_dictation LANGUAGES CXX)

find_package(Git REQUIRED)
find_program(CARGO_EXECUTABLE cargo REQUIRED HINTS "$ENV{USERPROFILE}/.cargo/bin" "$ENV{HOME}/.cargo/bin")
include(FetchContent)

set(TINYASR_REVISION c2e03f26442ab2e4b9e14c3919a85eede2f86d84)
FetchContent_Declare(tinyasr
    DOWNLOAD_COMMAND
        "${GIT_EXECUTABLE}" -C <SOURCE_DIR> init
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> config remote.origin.url https://github.com/dkaraush/tinyasr.git
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> config remote.origin.promisor true
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> config remote.origin.partialclonefilter blob:none
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> config http.version HTTP/1.1
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> sparse-checkout set --no-cone /Cargo.toml /LICENSE /src/ /include/
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> fetch --depth=1 --filter=blob:none --no-tags origin "${TINYASR_REVISION}"
        COMMAND "${GIT_EXECUTABLE}" -C <SOURCE_DIR> checkout --detach "${TINYASR_REVISION}"
)
FetchContent_MakeAvailable(tinyasr)

if(ANDROID_ABI STREQUAL "arm64-v8a")
    set(RUST_TARGET aarch64-linux-android)
elseif(ANDROID_ABI STREQUAL "x86_64")
    set(RUST_TARGET x86_64-linux-android)
else()
    message(FATAL_ERROR "TinyASR does not support Android ABI ${ANDROID_ABI}")
endif()

set(RUST_BUILD_DIR "${CMAKE_CURRENT_BINARY_DIR}/cargo")
set(TINYASR_ARCHIVE "${RUST_BUILD_DIR}/${RUST_TARGET}/release/libtinyasr.a")
file(GLOB_RECURSE TINYASR_SOURCES CONFIGURE_DEPENDS "${tinyasr_SOURCE_DIR}/src/*.rs")

add_custom_command(
    OUTPUT "${TINYASR_ARCHIVE}"
    COMMAND "${CARGO_EXECUTABLE}" +1.94.0 build --release --offline --features c-api
        --manifest-path "${tinyasr_SOURCE_DIR}/Cargo.toml"
        --target "${RUST_TARGET}" --target-dir "${RUST_BUILD_DIR}"
    DEPENDS "${tinyasr_SOURCE_DIR}/Cargo.toml" ${TINYASR_SOURCES}
    VERBATIM
)
add_custom_target(tinyasr_rust DEPENDS "${TINYASR_ARCHIVE}")

add_library(opencode_tinyasr SHARED tinyasr_jni.cpp)
add_dependencies(opencode_tinyasr tinyasr_rust)
target_compile_features(opencode_tinyasr PRIVATE cxx_std_17)
target_include_directories(opencode_tinyasr PRIVATE "${tinyasr_SOURCE_DIR}/include")
target_link_libraries(opencode_tinyasr PRIVATE "${TINYASR_ARCHIVE}" dl log m)
