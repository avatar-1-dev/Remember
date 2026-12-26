package com.avatar1dev.remember

import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import java.util.Locale

// One real voice of the text-to-speech engine on the phone.
data class RealVoice(
    val name: String,
    val gender: String,
    val label: String,
    val online: Boolean
) {
    val isFemale: Boolean get() = gender == "Female"
}

// Real caller voices from the text-to-speech engine on the phone.
// Android has no gender field on a voice, so the voice name tells the gender.
// A voice is never made by changing pitch or speed of another voice.
object Voices {

    // Speaker codes of Google Speech Services voices.
    private val MALE_CODES = setOf(
        "end", "ene", "gbb", "gbd", "rjs", "iol", "iom", "tpd", "hid", "hie", "ptd"
    )
    private val FEMALE_CODES = setOf(
        "ena", "enc", "gba", "gbc", "gbg", "fis", "sfg", "iob", "iog", "tpc", "tpf", "hia", "hic",
        "cfn", "afs", "pte"
    )

    // "Male", "Female", or null when the name does not tell.
    fun genderOf(name: String): String? {
        val n = name.lowercase(Locale.ROOT)
        // Names like "en-us-x-sfg#male_1-local" state the gender in the name.
        if (n.contains("female") || n.contains("woman")) return "Female"
        if (n.contains("male") || n.contains("man")) return "Male"
        // Samsung voices look like "en-IN-SMTm00" and "en-IN-SMTf00".
        if (Regex("smtf\\d").containsMatchIn(n)) return "Female"
        if (Regex("smtm\\d").containsMatchIn(n)) return "Male"
        val code = Regex("-x-([a-z]{3})").find(n)?.groupValues?.get(1)
        if (code in MALE_CODES) return "Male"
        if (code in FEMALE_CODES) return "Female"
        return null
    }

    // Lists the real voices of the phone's engine for the current language.
    // Male voices come first, then female voices.
    fun available(tts: TextToSpeech, locale: Locale = Locale.getDefault()): List<RealVoice> {
        val all = try {
            tts.voices?.toList().orEmpty()
        } catch (_: Exception) {
            emptyList()
        }
        val sameLanguage = all.filter { v ->
            v.locale.language.equals(locale.language, true) &&
                !v.name.contains("language", true)
        }
        if (sameLanguage.isEmpty()) return emptyList()

        // The engine can list the same speaker as "-local" and "-network".
        // Keep one copy and prefer the copy that works without internet.
        val bySpeaker = LinkedHashMap<String, Voice>()
        for (v in sameLanguage) {
            val base = v.name.lowercase(Locale.ROOT)
                .replace("-local", "")
                .replace("-network", "")
            val key = base + "|" + genderOf(v.name)
            val old = bySpeaker[key]
            if (old == null) {
                bySpeaker[key] = v
            } else if (old.isNetworkConnectionRequired && !v.isNetworkConnectionRequired) {
                bySpeaker[key] = v
            } else if (old.isNetworkConnectionRequired == v.isNetworkConnectionRequired &&
                v.quality > old.quality
            ) {
                bySpeaker[key] = v
            }
        }

        fun sorted(list: List<Voice>) = list.sortedWith(
            compareBy<Voice> { it.isNetworkConnectionRequired }
                .thenByDescending { it.quality }
                .thenBy { if (it.locale.country.equals(locale.country, true)) 0 else 1 }
                .thenBy { it.name.lowercase(Locale.ROOT) }
        )

        val candidates = bySpeaker.values.toList()
        val result = ArrayList<RealVoice>()
        sorted(candidates.filter { genderOf(it.name) == "Male" }).forEachIndexed { i, v ->
            result += RealVoice(v.name, "Male", "Male " + (i + 1) + onlineSuffix(v), v.isNetworkConnectionRequired)
        }
        sorted(candidates.filter { genderOf(it.name) == "Female" }).forEachIndexed { i, v ->
            result += RealVoice(v.name, "Female", "Female " + (i + 1) + onlineSuffix(v), v.isNetworkConnectionRequired)
        }

        if (result.isEmpty()) {
            // This engine does not tell the gender. List its real voices with plain names.
            sorted(candidates).forEachIndexed { i, v ->
                result += RealVoice(v.name, "", "Voice " + (i + 1) + onlineSuffix(v), v.isNetworkConnectionRequired)
            }
        }
        return result
    }

    // Sets the chosen real voice on the engine. Returns false when the voice is not
    // on this phone and the engine used its default voice instead.
    fun apply(tts: TextToSpeech, voiceName: String, isFemale: Boolean): Boolean {
        try {
            val voices = try {
                tts.voices?.toList().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }
            val wanted = voiceName.takeIf { it.isNotEmpty() }
                ?.let { name -> voices.firstOrNull { it.name == name } }
            val locale = Locale.getDefault()
            val sameGender = if (wanted == null) {
                val gender = if (isFemale) "Female" else "Male"
                voices.filter {
                    it.locale.language.equals(locale.language, true) && genderOf(it.name) == gender
                }.sortedBy { it.isNetworkConnectionRequired }.firstOrNull()
            } else {
                null
            }
            val chosen = wanted ?: sameGender
            // No pitch or speed change: every voice keeps its real sound.
            tts.setPitch(1f)
            tts.setSpeechRate(1f)
            if (chosen != null) {
                return tts.setVoice(chosen) == TextToSpeech.SUCCESS
            }
            tts.language = locale
        } catch (_: Exception) {
        }
        return false
    }

    private fun onlineSuffix(v: Voice): String =
        if (v.isNetworkConnectionRequired) " (online)" else ""
}
