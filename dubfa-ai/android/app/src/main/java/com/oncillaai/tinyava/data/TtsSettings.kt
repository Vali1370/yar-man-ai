package com.oncillaai.tinyava.data

enum class AvaPersianVoice(val onnxId: Long, val labelFa: String) {
    PARISA(0L, "پریسا"),
    MANA(2L, "مانا")
}

data class SettingsState(
    val persianVoice: AvaPersianVoice = AvaPersianVoice.PARISA,
    val speed: Float = 1.0f,
    val pitchSemitones: Float = 0.0f,
    val pitchRange: Float = 1.05f,
    val convertNumbers: Boolean = true,
    val enableEnglishVoice: Boolean = true,
    val convertEnglishUi: Boolean = true,
    val enablePhraseCache: Boolean = true,
    val customDictionary: List<DictEntry> = emptyList()
)

data class DictEntry(val source: String, val replacement: String)
