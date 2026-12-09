package com.esom.styler.ai

import com.esom.styler.data.AiProvider
import com.esom.styler.data.AppSettings
import com.esom.styler.data.BodyProfile
import com.esom.styler.data.ClosetItem
import android.graphics.Bitmap
import com.esom.styler.util.ImageUtils
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString

@Serializable
data class ScannedItem(
    val box: List<Int>? = null,
    val category: String = "top",
    val subtype: String = "",
    val colors: List<String> = emptyList(),
    val pattern: String = "solid",
    val material: String = "",
    val formality: Int = 2,
    val seasons: List<String> = emptyList(),
    val styleTags: List<String> = emptyList(),
    val description: String = "",
)

@Serializable
private data class ScanReply(val items: List<ScannedItem> = emptyList(), val error: String? = null)

@Serializable
data class BodyReply(
    val error: String? = null,
    val bodyShape: String = "",
    val proportions: String = "",
    val skinUndertone: String = "",
    val colorSeason: String = "",
    val flatteringFits: List<String> = emptyList(),
    val colorsToFavor: List<String> = emptyList(),
    val colorsToAvoid: List<String> = emptyList(),
    val styleNotes: String = "",
)

@Serializable
data class OutfitIdea(
    val name: String = "Outfit",
    val itemIds: List<String> = emptyList(),
    val reason: String = "",
    val stylingTips: String = "",
)

@Serializable
data class OutfitReply(val outfits: List<OutfitIdea> = emptyList(), val missingPieces: List<String> = emptyList())

/** What every styling engine can do: cloud (Claude/Gemini) or free on-device. */
interface Stylist {
    suspend fun scanCloset(photo: Bitmap): List<ScannedItem>
    suspend fun analyzeBody(photo: Bitmap, stylePreference: String): BodyReply
    suspend fun suggestOutfits(items: List<ClosetItem>, profile: BodyProfile?, occasion: String, weather: String): OutfitReply

    companion object {
        fun forSettings(settings: AppSettings): Stylist = when (settings.provider) {
            AiProvider.ON_DEVICE -> OnDeviceStylist()
            AiProvider.ESOM_ACCOUNT -> StyleAi(FirebaseGeminiClient(settings.geminiModel))
            AiProvider.CLAUDE -> StyleAi(ClaudeClient(settings.claudeKey, settings.claudeModel))
            AiProvider.GEMINI -> StyleAi(GeminiClient(settings.geminiKey, settings.geminiModel))
        }
    }
}

/** The cloud styling brain. Works the same whether the user picked Claude or Gemini. */
class StyleAi(private val client: VisionClient) : Stylist {

    private val stylistSystem = """
        You are ESOM Styler, a warm, practical personal stylist inside a closet app.
        Always answer with ONE valid JSON object and nothing else. No markdown, no commentary.
        Be respectful and body-positive: describe shapes and proportions neutrally, never comment on weight
        or attractiveness, and focus on what flatters and what the person can wear well.
    """.trimIndent()

    /** Finds every garment in a closet photo (one item or a whole rack). */
    override suspend fun scanCloset(photo: Bitmap): List<ScannedItem> {
        val jpeg = ImageUtils.toJpeg(photo)
        val prompt = """
            This photo shows clothing from someone's closet: a single item, several items laid out, or a rack/shelf.
            Identify each distinct, clearly visible garment, shoe or accessory (max 12). Skip items you can barely see.
            For each, give a bounding box as [ymin, xmin, ymax, xmax] on a 0-1000 scale of the image.
            Return:
            {"items":[{"box":[0,0,1000,1000],
              "category":"top|bottom|dress|outerwear|shoes|accessory",
              "subtype":"short specific name, e.g. 'oxford shirt', 'slim chinos'",
              "colors":["main colour first, plain names"],
              "pattern":"solid|striped|checked|floral|graphic|other",
              "material":"best guess",
              "formality":1-5 (1 very casual, 3 smart casual, 5 formal),
              "seasons":["spring","summer","autumn","winter"],
              "styleTags":["e.g. minimal","streetwear","classic","sporty"],
              "description":"one short sentence"}]}
            If there is no clothing, return {"items":[],"error":"short reason"}.
        """.trimIndent()
        val reply = looseJson.decodeFromString<ScanReply>(extractJsonObject(client.ask(stylistSystem, prompt, listOf(jpeg))))
        if (reply.items.isEmpty()) throw AiException(reply.error ?: "No clothing found in that photo. Try better light and fill the frame.")
        return reply.items.map { it.copy(formality = it.formality.coerceIn(1, 5), category = normalizeCategory(it.category)) }
    }

    override suspend fun analyzeBody(photo: Bitmap, stylePreference: String): BodyReply {
        val jpeg = ImageUtils.toJpeg(photo)
        val prompt = """
            This is a full-body photo the user took so you can style them with clothes they already own.
            ${if (stylePreference.isNotBlank()) "Their own description of the style they like: \"$stylePreference\"." else ""}
            If the photo does not show one person from roughly head to feet, return {"error":"short, friendly fix, e.g. step back so your feet are in frame"}.
            Otherwise return:
            {"bodyShape":"e.g. rectangle, inverted triangle, triangle/pear, hourglass, oval/apple — or a neutral description",
             "proportions":"e.g. longer legs / balanced torso, broad shoulders",
             "skinUndertone":"warm|cool|neutral|olive",
             "colorSeason":"e.g. deep autumn, soft summer",
             "flatteringFits":["4-6 specific cuts/fits that suit them"],
             "colorsToFavor":["5-8 colours"],
             "colorsToAvoid":["2-4 colours"],
             "styleNotes":"2-3 sentences of practical, kind advice"}
            Note that lighting affects skin tone; state undertone as your best estimate.
        """.trimIndent()
        val reply = looseJson.decodeFromString<BodyReply>(extractJsonObject(client.ask(stylistSystem, prompt, listOf(jpeg))))
        reply.error?.let { if (reply.bodyShape.isBlank()) throw AiException(it) }
        return reply
    }

    override suspend fun suggestOutfits(
        items: List<ClosetItem>,
        profile: BodyProfile?,
        occasion: String,
        weather: String,
    ): OutfitReply {
        val count = 4
        if (items.size < 2) throw AiException("Scan at least a top and a bottom (or a dress) first.")
        val prompt = """
            Build $count different complete outfits using ONLY items from this closet. Refer to items by their [id].
            Occasion: ${occasion.ifBlank { "everyday" }}
            Weather: ${weather.ifBlank { "not specified" }}

            CLOSET:
            ${items.joinToString("\n") { it.toCatalogueLine() }}

            ${if (profile != null) "PERSON:\n" + profile.toPromptText() else "No body profile yet; style for a general audience."}

            Rules: each outfit needs a top+bottom or a dress (plus shoes if any exist in the closet); add outerwear
            if the weather calls for it; respect formality for the occasion; use colours and fits that suit the person.
            Don't reuse the exact same combination. If the closet can't cover the occasion well, say what's missing.
            Return:
            {"outfits":[{"name":"short catchy name","itemIds":["id1","id2"],
              "reason":"why it works for this person and occasion (1-2 sentences)",
              "stylingTips":"tuck/roll/layer/accessory tips (1-2 sentences)"}],
             "missingPieces":["up to 3 items worth buying that would unlock more outfits"]}
        """.trimIndent()
        val reply = looseJson.decodeFromString<OutfitReply>(extractJsonObject(client.ask(stylistSystem, prompt, emptyList(), 3000)))
        val known = items.map { it.id }.toSet()
        val cleaned = reply.outfits.map { o -> o.copy(itemIds = o.itemIds.map { it.trim('[', ']', ' ') }.filter { it in known }.distinct()) }
            .filter { it.itemIds.size >= 1 }
        if (cleaned.isEmpty()) throw AiException("The AI couldn't build outfits from this closet. Add a few more items and try again.")
        return reply.copy(outfits = cleaned)
    }

    companion object {
        fun normalizeCategory(raw: String): String {
            val c = raw.lowercase().trim()
            return listOf("top", "bottom", "dress", "outerwear", "shoes", "accessory").firstOrNull { c.startsWith(it.take(4)) }
                ?: when {
                    "shoe" in c || "boot" in c || "sneaker" in c -> "shoes"
                    "pant" in c || "jean" in c || "skirt" in c || "short" in c -> "bottom"
                    "jacket" in c || "coat" in c -> "outerwear"
                    else -> "accessory"
                }
        }

        /** Builds the try-on prompt. Images order: person photo first, then each garment photo. */
        fun tryOnPrompt(items: List<ClosetItem>): String = buildString {
            appendLine("Virtual try-on. The FIRST image is a full-body photo of a person.")
            appendLine("The following images are clothing items from their closet, in this order:")
            items.forEachIndexed { i, it ->
                appendLine("${i + 2}. ${it.category}: ${it.subtype.ifBlank { it.description }} (${it.colors.joinToString()})")
            }
            appendLine()
            appendLine("Generate a single realistic photo of the SAME person wearing these exact items together as one outfit.")
            appendLine("Keep their face, hair, skin tone, body shape, pose and the background unchanged.")
            appendLine("Reproduce each garment's colour, pattern and cut faithfully, fitted naturally to their body.")
            appendLine("Full body, head to feet, photorealistic.")
        }
    }
}
