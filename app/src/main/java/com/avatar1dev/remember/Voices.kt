package com.avatar1dev.remember

import android.speech.tts.TextToSpeech
import java.util.Locale

data class VoiceOption(
    val id: Int,
    val gender: String,
    val name: String,
    val pitch: Float,
    val rate: Float
) {
    val isFemale: Boolean get() = gender == "Female"
    val label: String get() = gender + " " + (id % 5 + 1) + " - " + name
}

// 10 caller voices: 5 male and 5 female. Each one changes pitch and speed.
object Voices {
    val all: List<VoiceOption> = listOf(
        VoiceOption(0, "Male", "Deep", 0.70f, 0.95f),
        VoiceOption(1, "Male", "Calm", 0.80f, 1.00f),
        VoiceOption(2, "Male", "Warm", 0.88f, 0.98f),
        VoiceOption(3, "Male", "Bright", 0.95f, 1.05f),
        VoiceOption(4, "Male", "Slow", 0.84f, 0.88f),
        VoiceOption(5, "Female", "Soft", 1.08f, 0.96f),
        VoiceOption(6, "Female", "Calm", 1.16f, 1.00f),
        VoiceOption(7, "Female", "Bright", 1.26f, 1.05f),
        VoiceOption(8, "Female", "Warm", 1.36f, 0.95f),
        VoiceOption(9, "Female", "High", 1.46f, 1.08f)
    )

    val default: VoiceOption = all.first { it.id == 6 }

    fun get(id: Int): VoiceOption = all.firstOrNull { it.id == id } ?: default

    // Use a system voice with the same gender when the engine has one,
    // then apply the pitch and speed of the chosen voice.
    fun apply(tts: TextToSpeech, voice: VoiceOption) {
        val locale = Locale.getDefault()
        try {
            val match = tts.voices.orEmpty().firstOrNull { v ->
                v.locale.language == locale.language &&
                    !v.isNetworkConnectionRequired &&
                    nameMatchesGender(v.name, voice.isFemale)
            }
            if (match != null) tts.voice = match else tts.language = locale
        } catch (_: Exception) {
        }
        try {
            tts.setPitch(voice.pitch)
            tts.setSpeechRate(voice.rate)
        } catch (_: Exception) {
        }
    }

    private fun nameMatchesGender(name: String, female: Boolean): Boolean {
        val n = name.lowercase(Locale.ROOT)
        return if (female) {
            n.contains("female") || n.contains("woman")
        } else {
            (n.contains("male") && !n.contains("female")) ||
                (n.contains("man") && !n.contains("woman"))
        }
    }
}
