package app.sonable.tts

import android.content.Context
import app.sonable.BuildConfig
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/** Where voice packs live on disk, and how optional ones are downloaded. */
class VoiceStore(private val ctx: Context) {
    val espeakDir: File get() = File(ctx.filesDir, "espeak-ng-data")

    fun dir(p: VoicePack) = File(ctx.filesDir, "voices/${p.id}")

    fun isInstalled(p: VoicePack) = p.bundled || File(dir(p), READY).exists()

    fun installedPacks(): Set<String> = Voices.packs.filter { isInstalled(it) }.map { it.id }.toSet()

    /** espeak-ng (pronunciation rules) needs real files, so the small data folder is copied out of the APK once. */
    @Synchronized
    fun ensureEspeak() {
        val marker = File(espeakDir, ".ready-v2")
        if (marker.exists()) return
        espeakDir.deleteRecursively()
        copyAssetDir("espeak-ng-data", espeakDir)
        marker.writeText("ok")
    }

    private fun copyAssetDir(assetPath: String, dest: File) {
        val children = ctx.assets.list(assetPath) ?: emptyArray()
        if (children.isEmpty()) {
            dest.parentFile?.mkdirs()
            ctx.assets.open(assetPath).use { i -> dest.outputStream().use { o -> i.copyTo(o) } }
        } else {
            dest.mkdirs()
            for (c in children) copyAssetDir("$assetPath/$c", File(dest, c))
        }
    }

    fun delete(p: VoicePack) {
        if (!p.bundled) dir(p).deleteRecursively()
    }

    fun download(p: VoicePack, onProgress: (Float) -> Unit) {
        val base = BuildConfig.VOICE_BASE_URL
        if (base.isBlank()) throw IOException("This build has no voice download address configured.")
        val needed = p.approxMb * 3L * 1024 * 1024 // zip + unpacked copy + margin
        if (ctx.filesDir.usableSpace < needed) {
            throw IOException("Not enough free storage. About ${p.approxMb * 3} MB is needed.")
        }
        val part = File(ctx.cacheDir, "${p.id}.zip.part")
        val conn = URL("$base/${p.id}.zip").openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 15_000
            conn.readTimeout = 30_000
            conn.instanceFollowRedirects = true
            if (conn.responseCode != 200) throw IOException("Download failed (HTTP ${conn.responseCode}).")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) onProgress(done.toFloat() / total * 0.9f)
                    }
                }
            }
        } catch (e: IOException) {
            part.delete()
            throw e
        } finally {
            conn.disconnect()
        }

        val staging = File(ctx.filesDir, "voices/${p.id}.tmp")
        staging.deleteRecursively()
        staging.mkdirs()
        try {
            ZipInputStream(part.inputStream().buffered()).use { z ->
                var e = z.nextEntry
                while (e != null) {
                    // Flatten paths: never write outside the staging folder.
                    val name = e.name.substringAfterLast('/')
                    if (!e.isDirectory && name.isNotEmpty() && !name.startsWith(".")) {
                        File(staging, name).outputStream().use { z.copyTo(it) }
                    }
                    e = z.nextEntry
                }
            }
            val missing = required(p).filterNot { File(staging, it).exists() }
            if (missing.isNotEmpty()) throw IOException("The voice package is incomplete (${missing.first()} missing).")
            File(staging, READY).writeText("ok")
            val dest = dir(p)
            dest.deleteRecursively()
            if (!staging.renameTo(dest)) throw IOException("Could not save the voices.")
        } catch (e: Exception) {
            staging.deleteRecursively()
            throw e
        } finally {
            part.delete()
        }
        onProgress(1f)
    }

    companion object {
        private const val READY = ".ready"

        val SUPERTONIC_FILES = listOf(
            "duration_predictor.int8.onnx", "text_encoder.int8.onnx", "vector_estimator.int8.onnx",
            "vocoder.int8.onnx", "tts.json", "unicode_indexer.bin", "voice.bin",
        )

        fun required(p: VoicePack): List<String> = when (p.engine) {
            EngineType.SUPERTONIC -> SUPERTONIC_FILES
            EngineType.KITTEN -> listOf("model.onnx", "voices.bin", "tokens.txt")
        }
    }
}
