#include <jni.h>
#include <whisper.h>

#include <algorithm>
#include <memory>
#include <string>

namespace {
struct Cancellation {
    JavaVM * vm;
    jobject flag;
    jmethodID is_set;
};

bool cancelled(void * data) {
    const auto & cancellation = *static_cast<const Cancellation *>(data);
    JNIEnv * env = nullptr;
    const auto status = cancellation.vm->GetEnv(reinterpret_cast<void **>(&env), JNI_VERSION_1_6);
    const bool attach = status == JNI_EDETACHED;
    if (attach && cancellation.vm->AttachCurrentThread(&env, nullptr) != JNI_OK) {
        return true;
    }
    if (env == nullptr) {
        return true;
    }
    const bool result = env->CallBooleanMethod(cancellation.flag, cancellation.is_set);
    if (attach) {
        cancellation.vm->DetachCurrentThread();
    }
    return result;
}
}

extern "C" JNIEXPORT jbyteArray JNICALL
Java_ai_opencode_feature_composer_WhisperNative_transcribe(
        JNIEnv * env, jobject, jstring model_path, jfloatArray audio, jint threads, jobject flag) {
    const char * path = env->GetStringUTFChars(model_path, nullptr);
    if (path == nullptr) {
        return nullptr;
    }
    whisper_log_set([](ggml_log_level, const char *, void *) {}, nullptr);
    auto options = whisper_context_default_params();
    options.use_gpu = false;
    std::unique_ptr<whisper_context, decltype(&whisper_free)> context(
            whisper_init_from_file_with_params(path, options), whisper_free);
    env->ReleaseStringUTFChars(model_path, path);
    if (!context) {
        return nullptr;
    }

    Cancellation cancellation{};
    env->GetJavaVM(&cancellation.vm);
    cancellation.flag = env->NewGlobalRef(flag);
    const auto flag_class = env->GetObjectClass(flag);
    cancellation.is_set = env->GetMethodID(flag_class, "get", "()Z");
    if (cancellation.flag == nullptr || cancellation.is_set == nullptr) {
        if (cancellation.flag != nullptr) {
            env->DeleteGlobalRef(cancellation.flag);
        }
        return nullptr;
    }

    auto params = whisper_full_default_params(WHISPER_SAMPLING_GREEDY);
    params.n_threads = threads;
    params.language = "auto";
    params.translate = false;
    params.no_timestamps = true;
    params.print_progress = false;
    params.print_realtime = false;
    params.print_timestamps = false;
    params.suppress_nst = true;
    // Default temperature fallback can rerun a noisy recording six times; allow one retry at most.
    params.temperature_inc = 0.4f;
    params.abort_callback = cancelled;
    params.abort_callback_user_data = &cancellation;

    const auto length = env->GetArrayLength(audio);
    // The encoder has 50 positions per second. Avoid padding a short dictation
    // to the full 30-second window, while keeping two seconds of end padding.
    params.audio_ctx = std::min(whisper_n_audio_ctx(context.get()), (length + 319) / 320 + 100);
    auto * samples = env->GetFloatArrayElements(audio, nullptr);
    const auto result = samples != nullptr && !cancelled(&cancellation)
            ? whisper_full(context.get(), params, samples, length)
            : -1;
    if (samples != nullptr) {
        env->ReleaseFloatArrayElements(audio, samples, JNI_ABORT);
    }
    env->DeleteGlobalRef(cancellation.flag);
    if (result != 0) {
        return nullptr;
    }

    std::string text;
    for (int segment = 0; segment < whisper_full_n_segments(context.get()); ++segment) {
        text += whisper_full_get_segment_text(context.get(), segment);
    }
    const auto size = static_cast<jsize>(text.size());
    auto output = env->NewByteArray(size);
    if (output != nullptr && size > 0) {
        env->SetByteArrayRegion(output, 0, size, reinterpret_cast<const jbyte *>(text.data()));
    }
    return output;
}
