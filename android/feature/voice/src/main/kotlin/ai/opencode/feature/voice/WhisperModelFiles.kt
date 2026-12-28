package ai.opencode.feature.voice

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import android.os.Process
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Phone-local, unquantized multilingual Whisper Small weights. */
class WhisperModelFiles(private val directory: File?) {
    val isSupported: Boolean get() = directory != null
    private val lock = Mutex()
    private val model get() = directory?.resolve("ggml-small.bin")

    fun installedModel(): File? = model?.takeIf { it.isFile && it.length() == MODEL_SIZE }

    suspend fun download(progress: suspend (Int) -> Unit) = withContext(Dispatchers.IO) {
        lock.withLock {
            if (installedModel() != null) return@withLock
            val target = checkNotNull(model)
            val parent = checkNotNull(target.parentFile)
            if (!parent.mkdirs() && !parent.isDirectory) throw IOException("Could not create model directory")
            val pending = parent.resolve("ggml-small.download")
            val connection = URL(MODEL_URL).openConnection() as HttpsURLConnection
            connection.connectTimeout = 15_000
            connection.readTimeout = 20_000
            val digest = MessageDigest.getInstance("SHA-256")
            try {
                if (connection.responseCode != 200) throw IOException("Model download failed")
                connection.inputStream.use { input ->
                    pending.outputStream().buffered().use { output ->
                        val buffer = ByteArray(128 * 1024)
                        var received = 0L
                        var reported = 0
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            received += count
                            if (received > MODEL_SIZE) throw IOException("Unexpected model size")
                            digest.update(buffer, 0, count)
                            output.write(buffer, 0, count)
                            val percent = (received * 100 / MODEL_SIZE).toInt().coerceAtMost(99)
                            if (percent > reported) {
                                progress(percent)
                                reported = percent
                            }
                        }
                        if (received != MODEL_SIZE) throw IOException("Incomplete model download")
                    }
                }
                val hash = digest.digest().joinToString("") { "%02x".format(it) }
                if (hash != MODEL_SHA256) throw IOException("Whisper model digest mismatch")
                currentCoroutineContext().ensureActive()
                if (!pending.renameTo(target)) throw IOException("Could not install model")
            } finally {
                connection.disconnect()
                pending.delete()
            }
        }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        lock.withLock {
            val target = model ?: return@withLock
            if (!target.delete() && target.exists()) throw IOException("Could not remove model")
        }
    }

    companion object Key : DependencyKey<WhisperModelFiles> {
        private const val MODEL_SIZE = 487_601_967L
        private const val MODEL_SHA256 = "1be3a9b2063867b937e64e2ec7483364a79917e157fa98c5d94b5c1fffea987b"
        private const val MODEL_URL = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-small.bin"

        override val liveValue: WhisperModelFiles by lazy {
            val directory = if (Process.is64Bit()) dependency(AppContext).noBackupFilesDir.resolve("whisper") else null
            WhisperModelFiles(directory)
        }
        override val testValue = WhisperModelFiles(null)
    }
}
