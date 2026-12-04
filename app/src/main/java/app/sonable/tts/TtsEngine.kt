package app.sonable.tts

import android.content.Context
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKittenModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import java.io.File

/** Thin, thread-safe wrapper around sherpa-onnx. One voice pack loaded at a time (keeps RAM down). */
class TtsEngine(private val ctx: Context, private val store: VoiceStore) {
    private var tts: OfflineTts? = null
    private var loaded: VoicePack? = null

    @Synchronized
    fun load(p: VoicePack) {
        if (loaded == p && tts != null) return
        release()
        val cores = Runtime.getRuntime().availableProcessors()
        val threads = when {
            cores >= 8 -> 4
            cores >= 6 -> 3
            cores >= 4 -> 2
            else -> 1
        }
        val model = when (p.engine) {
            EngineType.KITTEN -> {
                store.ensureEspeak()
                OfflineTtsModelConfig(
                    kitten = OfflineTtsKittenModelConfig(
                        model = "voices/kitten/model.onnx",
                        voices = "voices/kitten/voices.bin",
                        tokens = "voices/kitten/tokens.txt",
                        dataDir = store.espeakDir.absolutePath,
                    ),
                    numThreads = threads,
                )
            }
            EngineType.SUPERTONIC -> {
                val d = store.dir(p)
                fun f(name: String) = File(d, name).absolutePath
                OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = f("duration_predictor.int8.onnx"),
                        textEncoder = f("text_encoder.int8.onnx"),
                        vectorEstimator = f("vector_estimator.int8.onnx"),
                        vocoder = f("vocoder.int8.onnx"),
                        ttsJson = f("tts.json"),
                        unicodeIndexer = f("unicode_indexer.bin"),
                        voiceStyle = f("voice.bin"),
                    ),
                    numThreads = threads,
                )
            }
        }
        val cfg = OfflineTtsConfig(model = model, maxNumSentences = 1)
        tts = OfflineTts(if (p.bundled) ctx.assets else null, cfg)
        loaded = p
    }

    @Synchronized
    fun sampleRate(): Int = tts?.sampleRate() ?: 24000

    /** Speaks a chunk of 1-3 sentences. [speed] > 1 is faster. */
    @Synchronized
    fun synth(text: String, voice: VoiceInfo, speed: Float): FloatArray {
        val t = tts ?: throw IllegalStateException("No voice loaded")
        val cfg = GenerationConfig(
            sid = voice.sid,
            speed = speed,
            numSteps = SUPERTONIC_STEPS,
            extra = if (voice.pack.engine == EngineType.SUPERTONIC) mapOf("lang" to "en") else null,
        )
        return t.generateWithConfig(text, cfg).samples
    }

    @Synchronized
    fun release() {
        tts?.free()
        tts = null
        loaded = null
    }

    companion object {
        /** Supertonic quality/speed trade-off (more steps = cleaner audio, slower). */
        private const val SUPERTONIC_STEPS = 5
    }
}
