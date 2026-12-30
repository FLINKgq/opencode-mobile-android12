package ai.opencode.feature.voice

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import android.os.Process
import java.io.File
import java.io.IOException
import java.net.URL
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class TinyAsrModelFiles(private val directory: File?) {
    val isSupported: Boolean get() = directory != null
    private val lock = Mutex()

    fun installedModel(): File? = directory?.takeIf { folder ->
        assets.all { folder.resolve(it.name).let { file -> file.isFile && file.length() == it.expandedSize } }
    }

    suspend fun download(progress: suspend (Int) -> Unit): Unit = withContext(Dispatchers.IO) {
        lock.withLock {
            if (installedModel() != null) return@withLock
            val target = checkNotNull(directory)
            if (!target.mkdirs() && !target.isDirectory) throw IOException("Could not create model directory")
            var previousBytes = 0L
            val totalBytes = assets.sumOf { it.size }
            var lastPercent = 0
            try {
                for (asset in assets) {
                    downloadAsset(target, asset) { bytes ->
                        val percent = ((previousBytes + bytes) * 100 / totalBytes).toInt().coerceAtMost(99)
                        if (percent > lastPercent) {
                            progress(percent)
                            lastPercent = percent
                        }
                    }
                    previousBytes += asset.size
                }
            } finally {
                if (installedModel() == null) assets.forEach { target.resolve(it.name).delete() }
            }
            target.parentFile?.resolve("whisper/ggml-small.bin")?.delete()
        }
    }

    private suspend fun downloadAsset(folder: File, asset: Asset, progress: suspend (Long) -> Unit) {
        val archive = folder.resolve("model.download")
        val pending = folder.resolve("model.unpack")
        val connection = URL("$MODEL_BASE/${asset.name}.gz").openConnection() as HttpsURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 30_000
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(128 * 1024)
        try {
            if (connection.responseCode != 200) throw IOException("Model download failed")
            connection.inputStream.use { input ->
                archive.outputStream().buffered().use { output ->
                    var received = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        received += count
                        if (received > asset.size) throw IOException("Unexpected model size")
                        digest.update(buffer, 0, count)
                        output.write(buffer, 0, count)
                        progress(received)
                    }
                    if (received != asset.size) throw IOException("Incomplete model download")
                }
            }
            if (digest.digest().joinToString("") { "%02x".format(it) } != asset.sha256) {
                throw IOException("TinyASR model digest mismatch")
            }
            GZIPInputStream(archive.inputStream().buffered()).use { input ->
                pending.outputStream().buffered().use { output ->
                    var expanded = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        expanded += count
                        if (expanded > asset.expandedSize) throw IOException("Unexpected expanded model size")
                        output.write(buffer, 0, count)
                    }
                    if (expanded != asset.expandedSize) throw IOException("Incomplete expanded model")
                }
            }
            currentCoroutineContext().ensureActive()
            if (!pending.renameTo(folder.resolve(asset.name))) throw IOException("Could not install model")
        } finally {
            connection.disconnect()
            archive.delete()
            pending.delete()
        }
    }

    suspend fun remove() = withContext(Dispatchers.IO) {
        lock.withLock {
            val folder = directory ?: return@withLock
            for (asset in assets) {
                val target = folder.resolve(asset.name)
                if (!target.delete() && target.exists()) throw IOException("Could not remove model")
            }
        }
    }

    private data class Asset(val name: String, val size: Long, val sha256: String, val expandedSize: Long)

    companion object Key : DependencyKey<TinyAsrModelFiles> {
        private const val MODEL_BASE =
            "https://huggingface.co/TelegramMessenger/TinyASR/resolve/0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239/models"
        private val assets = listOf(
            Asset("en-ru-uk.tzf", 33_400_935, "5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53", 38_257_705),
            Asset("silero_vad.onnx", 1_936_861, "4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13", 2_204_103),
            Asset("tinylid.bin", 3_877_996, "40237963d6012b31ac8a62a3efe887f0a1a1a07ed6dd99bf0b3e48b739029876", 4_443_098),
        )

        override val liveValue: TinyAsrModelFiles by lazy {
            val directory = if (Process.is64Bit()) dependency(AppContext).noBackupFilesDir.resolve("tinyasr-v10") else null
            TinyAsrModelFiles(directory)
        }
        override val testValue = TinyAsrModelFiles(null)
    }
}
