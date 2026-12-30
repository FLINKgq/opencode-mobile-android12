#include <jni.h>
#include <tinyasr.h>
#include <tinylid.h>

#include <algorithm>
#include <fstream>
#include <iterator>
#include <memory>
#include <string>
#include <string_view>
#include <vector>

namespace {
std::string read_string(JNIEnv *env, jstring value) {
    const char *chars = env->GetStringUTFChars(value, nullptr);
    if (!chars) return {};
    std::string result(chars);
    env->ReleaseStringUTFChars(value, chars);
    return result;
}

std::string detect_language(const std::string &path, const float *audio, size_t count,
                            const std::string &fallback, uint32_t threads) {
    std::unique_ptr<TinylidModel, decltype(&tinylid_free)> model(nullptr, tinylid_free);
    {
        std::ifstream input(path, std::ios::binary);
        const std::vector<uint8_t> bytes((std::istreambuf_iterator<char>(input)), {});
        model.reset(tinylid_load(bytes.data(), bytes.size()));
    }
    if (!model) return fallback;
    tinylid_set_threads(model.get(), threads);
    char language[16] = {};
    float probability = 0;
    const auto sample_count = std::min(count, size_t{16'000 * 30});
    if (tinylid_detect(model.get(), audio, sample_count, "ru,en,uk", language, sizeof language, &probability) != 1) {
        return fallback;
    }
    return language;
}

void drain(tinyasr_file *file, std::string &words) {
    while (const char *chunk = tinyasr_file_next(file)) {
        const std::string_view array(chunk);
        if (array.size() <= 2) continue;
        if (words.size() > 1) words += ',';
        words.append(array.substr(1, array.size() - 2));
    }
}
} // namespace

extern "C" JNIEXPORT jbyteArray JNICALL
Java_ai_opencode_feature_composer_TinyAsrNative_transcribe(
    JNIEnv *env, jobject, jstring path, jfloatArray audio, jstring fallback_language,
    jint threads, jobject cancelled
) {
    const auto directory = read_string(env, path);
    const auto fallback = read_string(env, fallback_language);
    if (directory.empty() || fallback.empty()) return nullptr;

    const jclass cancellation_type = env->GetObjectClass(cancelled);
    const jmethodID is_cancelled = env->GetMethodID(cancellation_type, "get", "()Z");
    env->DeleteLocalRef(cancellation_type);
    if (!is_cancelled) return nullptr;
    const auto was_cancelled = [&] { return env->CallBooleanMethod(cancelled, is_cancelled) == JNI_TRUE; };
    if (was_cancelled()) return nullptr;

    const jsize count = env->GetArrayLength(audio);
    std::vector<float> samples(static_cast<size_t>(count));
    env->GetFloatArrayRegion(audio, 0, count, samples.data());
    if (env->ExceptionCheck()) return nullptr;
    // TinyLID can confuse Russian and Ukrainian, especially on short recordings.
    const auto language = fallback == "ru" || fallback == "uk"
        ? fallback
        : detect_language(directory + "/tinylid.bin", samples.data(), samples.size(), fallback, threads);
    if (was_cancelled()) return nullptr;

    const auto asr_path = directory + "/en-ru-uk.tzf";
    const auto vad_path = directory + "/silero_vad.onnx";
    std::unique_ptr<tinyasr_models, decltype(&tinyasr_free)> model(
        tinyasr_load_file(asr_path.c_str(), vad_path.c_str(), nullptr, 0), tinyasr_free);
    if (!model || was_cancelled()) return nullptr;
    tinyasr_set_threads(model.get(), threads);
    std::unique_ptr<tinyasr_file, decltype(&tinyasr_file_free)> file(
        tinyasr_file_new(model.get(), language.c_str(), 0, nullptr, 0), tinyasr_file_free);
    if (!file) return nullptr;

    std::string words = "[";
    constexpr size_t chunk_samples = 8'000;
    for (size_t offset = 0; offset < samples.size(); offset += chunk_samples) {
        if (was_cancelled()) return nullptr;
        tinyasr_file_push(file.get(), samples.data() + offset, std::min(chunk_samples, samples.size() - offset));
        drain(file.get(), words);
    }
    if (was_cancelled()) return nullptr;
    tinyasr_file_finish(file.get());
    drain(file.get(), words);
    words += ']';
    if (was_cancelled()) return nullptr;

    const auto length = static_cast<jsize>(words.size());
    const jbyteArray result = env->NewByteArray(length);
    if (result) env->SetByteArrayRegion(result, 0, length, reinterpret_cast<const jbyte *>(words.data()));
    return result;
}
