package ai.opencode.feature.composer

import ai.opencode.core.strings.localized
import androidx.annotation.Keep
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

internal class TinyAsrDictation(private val file: File) {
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
                    if (samples.size > this@TinyAsrDictation.samples.size - size) {
                        tooLong = true
                        return
                    }
                    for (sample in samples) {
                        if (sample > 64 || sample < -64) heardSignal = true
                        this@TinyAsrDictation.samples[size++] = sample / 32768f
                    }
                }

                override fun finish() = Unit
            })
            results
        },
        finish = {
            inference = CoroutineScope(Dispatchers.Default).launch {
                try {
                    if (tooLong) error(localized(R.string.composer_tinyasr_too_long))
                    if (size >= SAMPLE_RATE / 5 && heardSignal) {
                        val text = decode.withLock {
                            if (cancelled.get()) return@launch
                            TinyAsrNative.transcribe(
                                file.absolutePath,
                                samples.copyOf(size),
                                when (val language = Locale.getDefault().language) {
                                    "ru", "uk" -> language
                                    else -> "en"
                                },
                                Runtime.getRuntime().availableProcessors().coerceIn(1, 2),
                                cancelled,
                            )
                        }
                        if (!cancelled.get()) {
                            val words = text?.let(::transcript)
                                ?: error(localized(R.string.composer_tinyasr_failed))
                            if (words.isNotBlank()) results.send(DictationResult(words, isFinal = true))
                        }
                    }
                    results.close()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    results.close(error)
                } catch (_: LinkageError) {
                    results.close(IllegalStateException(localized(R.string.composer_tinyasr_failed)))
                }
            }
        },
        cancel = {
            cancelled.set(true)
            inference?.cancel()
            results.close()
        },
    )

    private fun transcript(bytes: ByteArray): String = buildString {
        val words = JSONArray(bytes.decodeToString())
        for (index in 0 until words.length()) {
            val word = words.getJSONObject(index)
            val text = word.getString("text")
            if (text.isEmpty()) continue
            if (isNotEmpty() && !word.optBoolean("join")) append(' ')
            append(text)
        }
    }.trim()

    private companion object {
        const val SAMPLE_RATE = 16_000
        const val MAX_SECONDS = 120
        val decode = Mutex()
    }
}

@Keep
internal object TinyAsrNative {
    init {
        System.loadLibrary("opencode_tinyasr")
    }

    external fun transcribe(path: String, audio: FloatArray, fallbackLanguage: String, threads: Int, cancelled: AtomicBoolean): ByteArray?
}
