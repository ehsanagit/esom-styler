@file:OptIn(PublicPreviewAPI::class)

package com.esom.styler.ai

import android.graphics.Bitmap
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.PromptBlockedException
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.auth.FirebaseAuth
import java.io.ByteArrayOutputStream

private fun requireSignedIn() {
    if (FirebaseAuth.getInstance().currentUser == null) {
        throw AiException("Sign in to your ESOM account in Settings to use this option.")
    }
}

private fun friendly(e: Exception): AiException {
    if (e is PromptBlockedException || e is ResponseStoppedException) {
        return AiBlockedException("Gemini declined to analyse this photo (${e::class.simpleName}).")
    }
    val msg = e.message.orEmpty()
    return AiException(
        when {
            "quota" in msg.lowercase() || "429" in msg -> "ESOM's AI is busy right now (usage limit reached). Try again later or use the free mode."
            "App Check" in msg || "app-check" in msg.lowercase() -> "This copy of the app isn't verified yet (App Check). Ask ESOM support."
            "permission denied" in msg.lowercase() || "403" in msg -> "ESOM's AI service isn't switched on yet. Use the free mode for now, or try again later."
            else -> "ESOM AI request failed (${e::class.simpleName}): ${msg.take(200)}"
        },
    )
}

/** Gemini through ESOM's Firebase project: the user signs in, no API key on the phone. */
class FirebaseGeminiClient(private val modelName: String) : VisionClient {
    override suspend fun ask(system: String, prompt: String, images: List<ByteArray>, maxTokens: Int): String {
        requireSignedIn()
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseMimeType = "application/json"
                maxOutputTokens = maxTokens * 2
            },
            systemInstruction = content { text(system) },
        )
        val response = try {
            model.generateContent(
                content {
                    images.forEach { inlineData(it, "image/jpeg") }
                    text(prompt)
                },
            )
        } catch (e: Exception) {
            throw friendly(e)
        }
        return response.text?.takeIf { it.isNotBlank() } ?: throw AiException("ESOM AI returned an empty answer. Try again.")
    }
}

/** Virtual try-on through ESOM's Firebase project. */
class FirebaseImageClient(private val modelName: String) {
    suspend fun generate(prompt: String, images: List<ByteArray>): Pair<ByteArray, String> {
        requireSignedIn()
        val model = Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.TEXT, ResponseModality.IMAGE)
            },
        )
        val response = try {
            model.generateContent(
                content {
                    images.forEach { inlineData(it, "image/jpeg") }
                    text(prompt)
                },
            )
        } catch (e: Exception) {
            throw friendly(e)
        }
        val bitmap: Bitmap = response.candidates.firstOrNull()?.content?.parts
            ?.filterIsInstance<ImagePart>()?.firstOrNull()?.image
            ?: throw AiException("No image came back. ${response.text?.take(200) ?: "Try a clearer full-body photo."}")
        val bytes = ByteArrayOutputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it); it.toByteArray() }
        return bytes to "image/png"
    }
}
