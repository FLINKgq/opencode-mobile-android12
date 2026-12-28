package ai.opencode.feature.composer

import ai.opencode.core.strings.localized
import androidx.annotation.Keep
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class WhisperDictation(private val file: File) {
    private val results = Channel<DictationResult>(Channel.BUFFERED)
    private val samples = FloatArray(SAMPLE_RATE * MAX_SECONDS)
    private val cancelled = AtomicBoolean()
    private var size = 0
    private var tooLong = false
    private var heardSignal = false
    private var inference: kotlinx.coroutines.Job? = null

    fun model() = DictationModel(
        start = { input, format ->
            input.connect(BufferConverter(format, DictationAudioFormat(SAMPLE_RATE, 1)), object : DictationInputSink {
                override fun yield(samples: ShortArray) {
                    if (samples.size > this@WhisperDictation.samples.size - size) {
                        tooLong = true
                        return
                    }
                    for (sample in samples) {
                        if (sample > 64 || sample < -64) heardSignal = true
                        this@WhisperDictation.samples[size++] = sample / 32768f
                    }
                }

                override fun finish() = Unit
            })
            results
        },
        finish = {
            inference = CoroutineScope(Dispatchers.Default).launch {
                try {
                    if (tooLong) error(localized(R.string.composer_whisper_too_long))
                    if (size >= SAMPLE_RATE / 5 && heardSignal) {
                        val text = decode.withLock {
                            if (cancelled.get()) return@launch
                            WhisperNative.transcribe(
                                file.absolutePath,
                                samples.copyOf(size),
                                Runtime.getRuntime().availableProcessors().coerceIn(1, 4),
                                cancelled,
                            )
                        }
                        if (!cancelled.get()) {
                            val words = text?.decodeToString()?.trim()
                                ?: error(localized(R.string.composer_whisper_failed))
                            if (words.isNotBlank()) results.send(DictationResult(words, isFinal = true))
                        }
                    }
                    results.close()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    results.close(error)
                } catch (_: LinkageError) {
                    results.close(IllegalStateException(localized(R.string.composer_whisper_failed)))
                }
            }
        },
        cancel = {
            cancelled.set(true)
            inference?.cancel()
            results.close()
        },
    )

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_SECONDS = 120
        val decode = Mutex()
    }
}

@Keep
internal object WhisperNative {
    init {
        System.loadLibrary("opencode_whisper")
    }

    external fun transcribe(path: String, audio: FloatArray, threads: Int, cancelled: AtomicBoolean): ByteArray?
}
