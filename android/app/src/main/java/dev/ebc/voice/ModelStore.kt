package dev.ebc.voice

import dev.ebc.Term
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * The speech model is ~41 MB, so it is fetched once on first run rather than bundled in the APK.
 * An already-unpacked model pushed into the same directory also works, for offline installs:
 * `adb push vosk-model-small-en-us-0.15 /data/data/dev.ebc/files/`
 */
object ModelStore {

    const val MODEL_DIR = "vosk-model-small-en-us-0.15"

    private const val MODEL_URL = "https://alphacephei.com/vosk/models/$MODEL_DIR.zip"
    private const val MIN_BYTES = 20_000_000L

    fun dir(filesDir: File): File = File(filesDir, MODEL_DIR)

    fun isReady(filesDir: File): Boolean = File(dir(filesDir), "am").isDirectory

    /** @return the model directory, or null if it could not be obtained. */
    fun ensure(filesDir: File, onProgress: (String) -> Unit): File? {
        val model = dir(filesDir)
        if (isReady(filesDir)) {
            onProgress("model present: $MODEL_DIR")
            return model
        }

        val archive = File(filesDir, "$MODEL_DIR.zip")
        return try {
            if (!archive.exists() || archive.length() < MIN_BYTES) {
                onProgress("downloading speech model (~41 MB, once)")
                download(MODEL_URL, archive, onProgress)
            }
            onProgress("unpacking model")
            unzip(archive, filesDir)
            archive.delete()
            if (isReady(filesDir)) model else null
        } catch (t: Throwable) {
            onProgress("model unavailable: ${t.javaClass.simpleName} ${t.message ?: ""}")
            Term.err("no speech model — push one with adb, or connect once to the internet")
            null
        }
    }

    private fun download(url: String, target: File, onProgress: (String) -> Unit) {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        connection.connect()
        val total = connection.contentLengthLong
        connection.inputStream.use { input ->
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                var written = 0L
                var lastPercent = -100
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    if (total > 0) {
                        val percent = (written * 100 / total).toInt()
                        if (percent - lastPercent >= 10) {
                            lastPercent = percent
                            onProgress("downloading model: $percent%")
                        }
                    }
                }
            }
        }
        connection.disconnect()
        if (target.length() < MIN_BYTES) throw IllegalStateException("short download")
    }

    private fun unzip(archive: File, targetDir: File) {
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.contains("..")) continue
                val out = File(targetDir, entry.name)
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    out.outputStream().use { output -> zip.copyTo(output) }
                }
                zip.closeEntry()
            }
        }
        Term.dim("model unpacked into ${targetDir.name}")
    }
}
