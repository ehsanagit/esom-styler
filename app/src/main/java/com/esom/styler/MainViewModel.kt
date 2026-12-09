package com.esom.styler

import android.app.Activity
import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.esom.styler.ai.AiBlockedException
import com.esom.styler.ai.AiException
import com.esom.styler.ai.OnDeviceStylist
import com.esom.styler.ai.FirebaseImageClient
import com.esom.styler.ai.GeminiImageClient
import com.esom.styler.auth.AuthException
import com.esom.styler.auth.EsomUser
import com.esom.styler.data.AiProvider
import com.esom.styler.ai.StyleAi
import com.esom.styler.ai.Stylist
import com.esom.styler.data.AppSettings
import com.esom.styler.data.BodyProfile
import com.esom.styler.data.ClosetItem
import com.esom.styler.data.Outfit
import com.esom.styler.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import java.io.File
import java.io.IOException
import java.util.UUID

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val styler = app as StylerApp
    private val repo = styler.repository
    private val settingsStore = styler.settings

    val items: StateFlow<List<ClosetItem>> = repo.items
    val profile: StateFlow<BodyProfile?> = repo.profile
    val outfits: StateFlow<List<Outfit>> = repo.outfits
    val settings: StateFlow<AppSettings> = settingsStore.settings
    val user: StateFlow<EsomUser?> = styler.auth.user

    /** First launch: show the welcome / sign-in screen until the user picks something. */
    private val prefs = app.getSharedPreferences("esom_ui", android.content.Context.MODE_PRIVATE)
    private val _showWelcome = MutableStateFlow(!prefs.getBoolean("welcome_done", false) && !styler.auth.isSignedIn)
    val showWelcome: StateFlow<Boolean> = _showWelcome.asStateFlow()

    fun finishWelcome() {
        prefs.edit().putBoolean("welcome_done", true).apply()
        _showWelcome.value = false
    }

    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy.asStateFlow()

    private fun authAction(block: suspend () -> Unit) {
        if (_authBusy.value) return
        viewModelScope.launch {
            _authBusy.value = true
            try {
                block()
                if (styler.auth.isSignedIn) {
                    // Signing in switches styling to the ESOM account (Gemini, no key needed).
                    settingsStore.update { it.copy(provider = AiProvider.ESOM_ACCOUNT) }
                    finishWelcome()
                }
            } catch (e: AuthException) {
                _message.value = e.message
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Sign-in failed: ${e.message}"
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun signInWithGoogle(activity: Activity) = authAction { styler.auth.signInWithGoogle(activity) }
    fun signInWithEmail(email: String, password: String) = authAction { styler.auth.signInWithEmail(email, password) }
    fun createAccount(email: String, password: String) = authAction {
        styler.auth.createAccount(email, password)
        _message.value = "Account created. Check your inbox to verify your email."
    }
    fun resetPassword(email: String) = authAction {
        styler.auth.resetPassword(email)
        _message.value = "Password reset email sent."
    }
    fun signOut() = viewModelScope.launch {
        styler.auth.signOut()
        if (settings.value.provider == AiProvider.ESOM_ACCOUNT) settingsStore.update { it.copy(provider = AiProvider.ON_DEVICE) }
        _message.value = "Signed out. Using the free on-phone mode."
    }

    /** Non-null while the AI is working; the text is shown to the user. */
    private val _busy = MutableStateFlow<String?>(null)
    val busy: StateFlow<String?> = _busy.asStateFlow()

    /** One-off messages for the snackbar. */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _missingPieces = MutableStateFlow<List<String>>(emptyList())
    val missingPieces: StateFlow<List<String>> = _missingPieces.asStateFlow()

    /** Outfit whose try-on image is being shown full screen. */
    private val _tryOnShown = MutableStateFlow<Outfit?>(null)
    val tryOnShown: StateFlow<Outfit?> = _tryOnShown.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch { repo.load() }
    }

    fun consumeMessage() { _message.value = null }
    fun closeTryOn() { _tryOnShown.value = null }
    fun showTryOn(outfit: Outfit) { _tryOnShown.value = outfit }

    fun cancel() {
        job?.cancel()
        _busy.value = null
    }

    fun updateSettings(transform: (AppSettings) -> AppSettings) = settingsStore.update(transform)

    /** Copies a gallery pick into storage, then hands it to [onReady]. */
    fun importFromGallery(uri: Uri, onReady: (File) -> Unit) {
        viewModelScope.launch {
            val file = runCatching {
                withContext(Dispatchers.IO) { ImageUtils.copyUriToFile(getApplication(), uri, repo.imagesDir) }
            }.getOrElse { _message.value = "Couldn't open that image."; return@launch }
            onReady(file)
        }
    }

    private fun runAi(label: String, block: suspend (Stylist) -> Unit) {
        val s = settings.value
        if (s.activeKeyMissing) {
            _message.value = "Add your ${s.provider.label} API key in Settings first."
            return
        }
        if (s.provider == AiProvider.ESOM_ACCOUNT && !styler.auth.isSignedIn) {
            _message.value = "Sign in to your ESOM account in Settings first."
            return
        }
        if (_busy.value != null) return
        job = viewModelScope.launch {
            _busy.value = label
            try {
                block(Stylist.forSettings(s))
            } catch (e: AiException) {
                _message.value = e.message
            } catch (e: SerializationException) {
                _message.value = "The AI answer was incomplete. Please try again."
            } catch (e: IOException) {
                _message.value = "Network problem: ${e.message ?: "check your connection"}"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                _message.value = "Something went wrong: ${e.message}"
            } finally {
                _busy.value = null
            }
        }
    }

    // ---------- Closet ----------

    fun scanClosetPhoto(photo: File) = runAi("Finding clothes in your photo…") { ai ->
        // 1024 px is plenty to recognise clothes and uploads ~3x faster than full size.
        val bitmap = withContext(Dispatchers.Default) { ImageUtils.loadUpright(photo, 1024) }
        val scanned = ai.scanCloset(bitmap)
        val newItems = withContext(Dispatchers.IO) {
            scanned.map { s ->
                val crop = ImageUtils.cropNormalized(bitmap, s.box) ?: bitmap
                val file = ImageUtils.saveJpeg(crop, repo.imagesDir, "item")
                ClosetItem(
                    id = UUID.randomUUID().toString().take(8),
                    imagePath = file.absolutePath,
                    category = s.category,
                    subtype = s.subtype,
                    colors = s.colors,
                    pattern = s.pattern,
                    material = s.material,
                    formality = s.formality,
                    seasons = s.seasons,
                    styleTags = s.styleTags,
                    description = s.description,
                )
            }
        }
        repo.addItems(newItems)
        withContext(Dispatchers.IO) { photo.delete() }
        _message.value = if (newItems.size == 1) "Added ${newItems[0].subtype.ifBlank { newItems[0].category }}"
        else "Added ${newItems.size} items to your closet"
    }

    fun updateItem(item: ClosetItem) = viewModelScope.launch { repo.updateItem(item) }
    fun deleteItem(item: ClosetItem) = viewModelScope.launch { repo.deleteItem(item) }

    // ---------- Body ----------

    fun analyzeBody(photo: File, stylePreference: String) = runAi("Reading your proportions and colouring…") { ai ->
        val bitmap = withContext(Dispatchers.Default) { ImageUtils.loadUpright(photo, 1280) }
        val reply = try {
            ai.analyzeBody(bitmap, stylePreference)
        } catch (e: AiBlockedException) {
            // Cloud AI sometimes refuses to analyse photos of people. Measure on the phone instead.
            _message.value = "Gemini wouldn't analyse this photo, so I measured it on your phone instead."
            OnDeviceStylist().analyzeBody(bitmap, stylePreference)
        } catch (e: SerializationException) {
            ai.analyzeBody(bitmap, stylePreference) // one retry for a cut-off answer
        }
        if (reply.error != null && reply.bodyShape.isBlank()) throw AiException(reply.error)
        val saved = withContext(Dispatchers.IO) {
            ImageUtils.saveJpeg(bitmap, repo.imagesDir, "body").also { photo.delete() }
        }
        repo.setProfile(
            BodyProfile(
                photoPath = saved.absolutePath,
                bodyShape = reply.bodyShape,
                proportions = reply.proportions,
                skinUndertone = reply.skinUndertone,
                colorSeason = reply.colorSeason,
                flatteringFits = reply.flatteringFits,
                colorsToFavor = reply.colorsToFavor,
                colorsToAvoid = reply.colorsToAvoid,
                styleNotes = reply.styleNotes,
                stylePreference = stylePreference,
            ),
        )
        if (_message.value == null) _message.value = "Your style profile is ready"
    }

    fun saveStylePreference(pref: String) = viewModelScope.launch {
        profile.value?.let { repo.setProfile(it.copy(stylePreference = pref)) }
    }

    fun deleteProfile() = viewModelScope.launch { repo.setProfile(null) }

    // ---------- Outfits ----------

    fun suggest(occasion: String, weather: String) = runAi("Putting outfits together…") { ai ->
        val reply = ai.suggestOutfits(items.value, profile.value, occasion, weather)
        repo.setSuggestions(
            reply.outfits.map {
                Outfit(
                    id = UUID.randomUUID().toString().take(8),
                    name = it.name,
                    itemIds = it.itemIds,
                    reason = it.reason,
                    stylingTips = it.stylingTips,
                    occasion = occasion,
                )
            },
        )
        _missingPieces.value = reply.missingPieces
    }

    fun toggleSaved(outfit: Outfit) = viewModelScope.launch { repo.updateOutfit(outfit.copy(saved = !outfit.saved)) }
    fun deleteOutfit(outfit: Outfit) = viewModelScope.launch { repo.deleteOutfit(outfit) }

    fun tryOn(outfit: Outfit) {
        val s = settings.value
        val p = profile.value
        val viaAccount = styler.auth.isSignedIn && (s.provider == AiProvider.ESOM_ACCOUNT || s.geminiKey.isBlank())
        when {
            !viaAccount && s.geminiKey.isBlank() -> {
                _message.value = "Try-on needs Gemini's image model. Sign in to an ESOM account in Settings (no key needed), or add a Gemini key."
                return
            }
            p == null -> {
                _message.value = "Take your full-body photo in the Me tab first."
                return
            }
            _busy.value != null -> return
        }
        val person = p!!
        job = viewModelScope.launch {
            _busy.value = "Dressing you up… this can take 20–40 seconds"
            try {
                val outfitItems = outfit.itemIds.mapNotNull { id -> items.value.firstOrNull { it.id == id } }
                val images = withContext(Dispatchers.Default) {
                    listOf(ImageUtils.toJpeg(ImageUtils.loadUpright(File(person.photoPath), 1280))) +
                        outfitItems.map { ImageUtils.toJpeg(ImageUtils.loadUpright(File(it.imagePath), 768)) }
                }
                val prompt = StyleAi.tryOnPrompt(outfitItems)
                val (bytes, mime) = if (viaAccount) FirebaseImageClient(s.geminiImageModel).generate(prompt, images)
                else GeminiImageClient(s.geminiKey, s.geminiImageModel).generate(prompt, images)
                val ext = if ("png" in mime) "png" else "jpg"
                val file = withContext(Dispatchers.IO) { ImageUtils.saveBytes(bytes, repo.imagesDir, "tryon", ext) }
                outfit.tryOnImagePath?.let { old -> withContext(Dispatchers.IO) { File(old).delete() } }
                val updated = outfit.copy(tryOnImagePath = file.absolutePath)
                repo.updateOutfit(updated)
                _tryOnShown.value = updated
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: AiException) {
                _message.value = e.message
            } catch (e: IOException) {
                _message.value = "Network problem: ${e.message ?: "check your connection"}"
            } catch (e: Exception) {
                _message.value = "Try-on failed: ${e.message}"
            } finally {
                _busy.value = null
            }
        }
    }

    /** Where the camera writes a new photo. */
    fun newCaptureFile(): File = File(repo.imagesDir, "capture_${UUID.randomUUID()}.jpg")
}
