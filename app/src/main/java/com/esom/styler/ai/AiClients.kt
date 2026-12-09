package com.esom.styler.ai

import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

open class AiException(message: String) : Exception(message)

/** The AI declined this request (safety filter). The app can fall back to the on-phone analysis. */
class AiBlockedException(message: String) : AiException(message)

/** A model that can look at photos and answer in text (we always ask for JSON). */
interface VisionClient {
    suspend fun ask(system: String, prompt: String, images: List<ByteArray>, maxTokens: Int = 4096): String
}

internal val http: OkHttpClient = OkHttpClient.Builder()
    .connectTimeout(30, TimeUnit.SECONDS)
    .readTimeout(180, TimeUnit.SECONDS)
    .writeTimeout(120, TimeUnit.SECONDS)
    .build()

private val JSON_MEDIA = "application/json".toMediaType()
internal val looseJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

private fun ByteArray.b64(): String = Base64.encodeToString(this, Base64.NO_WRAP)

private suspend fun postJson(url: String, headers: Map<String, String>, body: JsonObject): JsonObject =
    withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).apply {
            headers.forEach { (k, v) -> header(k, v) }
        }.post(body.toString().toRequestBody(JSON_MEDIA)).build()
        http.newCall(req).execute().use { resp ->
            val text = resp.body?.string().orEmpty()
            val parsed = runCatching { looseJson.parseToJsonElement(text).jsonObject }.getOrNull()
            if (!resp.isSuccessful) {
                val msg = parsed?.get("error")?.let { err ->
                    runCatching { err.jsonObject["message"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                } ?: text.take(300)
                throw AiException(friendlyHttpError(resp.code, msg))
            }
            parsed ?: throw AiException("The AI sent back something unreadable.")
        }
    }

private fun friendlyHttpError(code: Int, msg: String): String = when (code) {
    401, 403 -> "The API key was rejected ($code). Check it in Settings. $msg"
    404 -> "Model not found ($code). Check the model name in Settings. $msg"
    429 -> "Rate limit or quota reached (429). Wait a minute or check your plan. $msg"
    in 500..599 -> "The AI service is having trouble ($code). Try again shortly."
    else -> "AI request failed ($code): $msg"
}

class ClaudeClient(private val apiKey: String, private val model: String) : VisionClient {
    override suspend fun ask(system: String, prompt: String, images: List<ByteArray>, maxTokens: Int): String {
        val body = buildJsonObject {
            put("model", model)
            put("max_tokens", maxTokens)
            put("system", system)
            putJsonArray("messages") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("content") {
                        images.forEach { img ->
                            addJsonObject {
                                put("type", "image")
                                putJsonObject("source") {
                                    put("type", "base64")
                                    put("media_type", "image/jpeg")
                                    put("data", img.b64())
                                }
                            }
                        }
                        addJsonObject {
                            put("type", "text")
                            put("text", prompt)
                        }
                    }
                }
            }
        }
        val resp = postJson(
            "https://api.anthropic.com/v1/messages",
            mapOf("x-api-key" to apiKey, "anthropic-version" to "2023-06-01"),
            body,
        )
        val content = resp["content"] as? JsonArray ?: throw AiException("Claude returned no content.")
        return content.mapNotNull { block ->
            val o = block.jsonObject
            if (o["type"]?.jsonPrimitive?.contentOrNull == "text") o["text"]?.jsonPrimitive?.contentOrNull else null
        }.joinToString("\n").ifBlank { throw AiException("Claude returned an empty answer.") }
    }
}

class GeminiClient(private val apiKey: String, private val model: String) : VisionClient {
    override suspend fun ask(system: String, prompt: String, images: List<ByteArray>, maxTokens: Int): String {
        val body = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") { addJsonObject { put("text", system) } }
            }
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        images.forEach { img ->
                            addJsonObject {
                                putJsonObject("inlineData") {
                                    put("mimeType", "image/jpeg")
                                    put("data", img.b64())
                                }
                            }
                        }
                        addJsonObject { put("text", prompt) }
                    }
                }
            }
            putJsonObject("generationConfig") {
                put("responseMimeType", "application/json")
                put("maxOutputTokens", maxTokens * 2) // Gemini counts thinking tokens against this
            }
        }
        val resp = postJson(geminiUrl(model), mapOf("x-goog-api-key" to apiKey), body)
        return geminiParts(resp).mapNotNull { it["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("\n").ifBlank {
                throw geminiBlockReason(resp)?.let { AiBlockedException(it) } ?: AiException("Gemini returned an empty answer.")
            }
    }
}

/** Gemini's image model, used for the virtual try-on (Claude can't generate images). */
class GeminiImageClient(private val apiKey: String, private val model: String) {
    suspend fun generate(prompt: String, images: List<ByteArray>): Pair<ByteArray, String> {
        val body = buildJsonObject {
            putJsonArray("contents") {
                addJsonObject {
                    put("role", "user")
                    putJsonArray("parts") {
                        images.forEach { img ->
                            addJsonObject {
                                putJsonObject("inlineData") {
                                    put("mimeType", "image/jpeg")
                                    put("data", img.b64())
                                }
                            }
                        }
                        addJsonObject { put("text", prompt) }
                    }
                }
            }
            putJsonObject("generationConfig") {
                putJsonArray("responseModalities") { add("TEXT"); add("IMAGE") }
            }
        }
        val resp = postJson(geminiUrl(model), mapOf("x-goog-api-key" to apiKey), body)
        val parts = geminiParts(resp)
        for (p in parts) {
            val inline = (p["inlineData"] ?: p["inline_data"])?.jsonObject ?: continue
            val data = inline["data"]?.jsonPrimitive?.contentOrNull ?: continue
            val mime = (inline["mimeType"] ?: inline["mime_type"])?.jsonPrimitive?.contentOrNull ?: "image/png"
            return Base64.decode(data, Base64.DEFAULT) to mime
        }
        val said = parts.mapNotNull { it["text"]?.jsonPrimitive?.contentOrNull }.joinToString(" ").take(300)
        throw AiException(geminiBlockReason(resp) ?: "No image came back. ${said.ifBlank { "Try a clearer full-body photo." }}")
    }
}

private fun geminiUrl(model: String) =
    "https://generativelanguage.googleapis.com/v1beta/models/${model.trim()}:generateContent"

private fun geminiParts(resp: JsonObject): List<JsonObject> = runCatching {
    resp["candidates"]!!.jsonArray[0].jsonObject["content"]!!.jsonObject["parts"]!!.jsonArray.map { it.jsonObject }
}.getOrDefault(emptyList())

private fun geminiBlockReason(resp: JsonObject): String? = runCatching {
    resp["promptFeedback"]?.jsonObject?.get("blockReason")?.jsonPrimitive?.contentOrNull
        ?.let { "Gemini declined this request ($it)." }
        ?: resp["candidates"]?.jsonArray?.getOrNull(0)?.jsonObject?.get("finishReason")?.jsonPrimitive?.contentOrNull
            ?.takeIf { it != "STOP" }?.let { "Gemini stopped early ($it). Try another photo." }
}.getOrNull()

/** Pulls the JSON object out of a model reply, tolerating ```json fences or chatter around it. */
fun extractJsonObject(text: String): String {
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) throw AiException("The AI didn't answer in the expected format. Try again.")
    return text.substring(start, end + 1)
}
