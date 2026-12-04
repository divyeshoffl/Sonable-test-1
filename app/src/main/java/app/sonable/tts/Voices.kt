package app.sonable.tts

enum class EngineType { KITTEN, SUPERTONIC }

/** One model file set. A pack holds several voices (speakers). */
data class VoicePack(
    val id: String,
    val name: String,
    val engine: EngineType,
    val bundled: Boolean,
    val approxMb: Int,
    val description: String,
)

data class VoiceInfo(
    val id: String,
    val name: String,
    val gender: String,
    val pack: VoicePack,
    /** Speaker number inside the pack's model. */
    val sid: Int,
    val note: String = "",
)

/** The voices the app offers. Packs are prepared by scripts/fetch_assets.py. */
object Voices {
    val KITTEN = VoicePack(
        "kitten", "Kitten", EngineType.KITTEN, bundled = true, approxMb = 44,
        description = "Expressive voices, built in",
    )
    val SUPERTONIC = VoicePack(
        "supertonic", "Supertonic HD", EngineType.SUPERTONIC, bundled = false, approxMb = 145,
        description = "Very natural 44 kHz voices. One-time download, then fully offline",
    )
    val packs = listOf(KITTEN, SUPERTONIC)

    // Kitten's speakers alternate male (even) / female (odd). Supertonic: 0-4 female, 5-9 male.
    val all = listOf(
        VoiceInfo("kitten-f1", "Kitten F1", "Female", KITTEN, 1, "Default"),
        VoiceInfo("kitten-m1", "Kitten M1", "Male", KITTEN, 2, "Default"),
        VoiceInfo("kitten-f2", "Kitten F2", "Female", KITTEN, 3),
        VoiceInfo("kitten-f3", "Kitten F3", "Female", KITTEN, 5),
        VoiceInfo("kitten-f4", "Kitten F4", "Female", KITTEN, 7),
        VoiceInfo("kitten-m2", "Kitten M2", "Male", KITTEN, 0),
        VoiceInfo("kitten-m3", "Kitten M3", "Male", KITTEN, 4),
        VoiceInfo("kitten-m4", "Kitten M4", "Male", KITTEN, 6),
        VoiceInfo("super-f1", "Supertonic F1", "Female", SUPERTONIC, 0),
        VoiceInfo("super-f2", "Supertonic F2", "Female", SUPERTONIC, 1),
        VoiceInfo("super-f3", "Supertonic F3", "Female", SUPERTONIC, 2),
        VoiceInfo("super-f4", "Supertonic F4", "Female", SUPERTONIC, 3),
        VoiceInfo("super-f5", "Supertonic F5", "Female", SUPERTONIC, 4),
        VoiceInfo("super-m1", "Supertonic M1", "Male", SUPERTONIC, 5),
        VoiceInfo("super-m2", "Supertonic M2", "Male", SUPERTONIC, 6),
        VoiceInfo("super-m3", "Supertonic M3", "Male", SUPERTONIC, 7),
        VoiceInfo("super-m4", "Supertonic M4", "Male", SUPERTONIC, 8),
        VoiceInfo("super-m5", "Supertonic M5", "Male", SUPERTONIC, 9),
    )

    fun byId(id: String): VoiceInfo = all.firstOrNull { it.id == id } ?: all.first()
    fun pack(id: String): VoicePack = packs.firstOrNull { it.id == id } ?: KITTEN
}
