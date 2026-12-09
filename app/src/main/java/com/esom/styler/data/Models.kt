package com.esom.styler.data

import kotlinx.serialization.Serializable

/** One piece of clothing in the closet. */
@Serializable
data class ClosetItem(
    val id: String,
    val imagePath: String,
    val category: String = "top",          // top, bottom, dress, outerwear, shoes, accessory
    val subtype: String = "",              // e.g. "denim jacket", "chinos"
    val colors: List<String> = emptyList(),
    val pattern: String = "solid",
    val material: String = "",
    val formality: Int = 2,                // 1 = very casual … 5 = black tie
    val seasons: List<String> = emptyList(),
    val styleTags: List<String> = emptyList(),
    val description: String = "",
    val addedAt: Long = System.currentTimeMillis(),
) {
    /** Compact line sent to the AI so it can pick items without seeing every photo again. */
    fun toCatalogueLine(): String = buildString {
        append("[$id] $category")
        if (subtype.isNotBlank()) append(" / $subtype")
        if (colors.isNotEmpty()) append(" | colours: ${colors.joinToString()}")
        append(" | pattern: $pattern")
        if (material.isNotBlank()) append(" | material: $material")
        append(" | formality: $formality/5")
        if (seasons.isNotEmpty()) append(" | seasons: ${seasons.joinToString()}")
        if (styleTags.isNotEmpty()) append(" | style: ${styleTags.joinToString()}")
    }
}

/** What the AI learned from the full-body photo. */
@Serializable
data class BodyProfile(
    val photoPath: String,
    val bodyShape: String = "",
    val proportions: String = "",
    val skinUndertone: String = "",
    val colorSeason: String = "",
    val flatteringFits: List<String> = emptyList(),
    val colorsToFavor: List<String> = emptyList(),
    val colorsToAvoid: List<String> = emptyList(),
    val styleNotes: String = "",
    val stylePreference: String = "",      // typed by the user, e.g. "smart casual, minimal"
    val analyzedAt: Long = System.currentTimeMillis(),
) {
    fun toPromptText(): String = buildString {
        appendLine("Body shape: $bodyShape")
        appendLine("Proportions: $proportions")
        appendLine("Skin undertone: $skinUndertone ($colorSeason)")
        appendLine("Flattering fits: ${flatteringFits.joinToString()}")
        appendLine("Colours to favour: ${colorsToFavor.joinToString()}")
        appendLine("Colours to avoid: ${colorsToAvoid.joinToString()}")
        if (styleNotes.isNotBlank()) appendLine("Notes: $styleNotes")
        if (stylePreference.isNotBlank()) appendLine("User's own style preference: $stylePreference")
    }
}

@Serializable
data class Outfit(
    val id: String,
    val name: String,
    val itemIds: List<String>,
    val reason: String = "",
    val stylingTips: String = "",
    val occasion: String = "",
    val tryOnImagePath: String? = null,
    val saved: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
data class SuggestionResult(
    val outfits: List<Outfit> = emptyList(),
    val missingPieces: List<String> = emptyList(),
)

enum class AiProvider(val label: String) {
    ON_DEVICE("Free — on this phone (no key, works offline)"),
    ESOM_ACCOUNT("ESOM account — Gemini, just sign in (no key)"),
    CLAUDE("Claude (Anthropic)"),
    GEMINI("Gemini (Google)"),
}

data class AppSettings(
    val provider: AiProvider = AiProvider.ON_DEVICE,
    val claudeKey: String = "",
    val geminiKey: String = "",
    val claudeModel: String = DEFAULT_CLAUDE_MODEL,
    val geminiModel: String = DEFAULT_GEMINI_MODEL,
    val geminiImageModel: String = DEFAULT_GEMINI_IMAGE_MODEL,
) {
    val activeKeyMissing: Boolean
        get() = when (provider) {
            AiProvider.ON_DEVICE -> false
            AiProvider.ESOM_ACCOUNT -> false
            AiProvider.CLAUDE -> claudeKey.isBlank()
            AiProvider.GEMINI -> geminiKey.isBlank()
        }

    companion object {
        const val DEFAULT_CLAUDE_MODEL = "claude-sonnet-5-5"
        const val DEFAULT_GEMINI_MODEL = "gemini-flash-lite-latest" // fast; switch to gemini-flash-latest for deeper answers
        const val DEFAULT_GEMINI_IMAGE_MODEL = "gemini-3.1-flash-image"
    }
}
