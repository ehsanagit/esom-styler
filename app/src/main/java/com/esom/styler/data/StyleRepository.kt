package com.esom.styler.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
private data class StoreFile(
    val items: List<ClosetItem> = emptyList(),
    val profile: BodyProfile? = null,
    val outfits: List<Outfit> = emptyList(),
)

/**
 * Everything the user owns lives in one JSON file plus image files in app storage.
 * Simple and private: nothing is uploaded anywhere except the photos sent to the chosen AI.
 */
class StyleRepository(private val context: Context) {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = false; encodeDefaults = true }
    private val file = File(context.filesDir, "styler.json")
    private val mutex = Mutex()

    val imagesDir: File = File(context.filesDir, "images").apply { mkdirs() }

    private val _items = MutableStateFlow<List<ClosetItem>>(emptyList())
    val items: StateFlow<List<ClosetItem>> = _items.asStateFlow()

    private val _profile = MutableStateFlow<BodyProfile?>(null)
    val profile: StateFlow<BodyProfile?> = _profile.asStateFlow()

    private val _outfits = MutableStateFlow<List<Outfit>>(emptyList())
    val outfits: StateFlow<List<Outfit>> = _outfits.asStateFlow()

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val data = runCatching { json.decodeFromString<StoreFile>(file.readText()) }.getOrNull() ?: StoreFile()
            _items.value = data.items.filter { File(it.imagePath).exists() }
            _profile.value = data.profile
            _outfits.value = data.outfits
        }
    }

    private suspend fun persist() = withContext(Dispatchers.IO) {
        val data = StoreFile(_items.value, _profile.value, _outfits.value)
        val tmp = File(file.parentFile, "styler.json.tmp")
        tmp.writeText(json.encodeToString(data))
        tmp.renameTo(file)
    }

    suspend fun addItems(newItems: List<ClosetItem>) = mutex.withLock {
        _items.value = newItems + _items.value
        persist()
    }

    suspend fun updateItem(item: ClosetItem) = mutex.withLock {
        _items.value = _items.value.map { if (it.id == item.id) item else it }
        persist()
    }

    suspend fun deleteItem(item: ClosetItem) = mutex.withLock {
        _items.value = _items.value.filterNot { it.id == item.id }
        // Outfits that used this item no longer make sense.
        _outfits.value = _outfits.value.filterNot { item.id in it.itemIds }
        withContext(Dispatchers.IO) { File(item.imagePath).delete() }
        persist()
    }

    suspend fun setProfile(profile: BodyProfile?) = mutex.withLock {
        val old = _profile.value
        if (old != null && old.photoPath != profile?.photoPath) {
            withContext(Dispatchers.IO) { File(old.photoPath).delete() }
        }
        _profile.value = profile
        persist()
    }

    /** Replaces the unsaved suggestions with fresh ones, keeping saved looks. */
    suspend fun setSuggestions(outfits: List<Outfit>) = mutex.withLock {
        _outfits.value = outfits + _outfits.value.filter { it.saved }
        persist()
    }

    suspend fun updateOutfit(outfit: Outfit) = mutex.withLock {
        _outfits.value = _outfits.value.map { if (it.id == outfit.id) outfit else it }
        persist()
    }

    suspend fun deleteOutfit(outfit: Outfit) = mutex.withLock {
        _outfits.value = _outfits.value.filterNot { it.id == outfit.id }
        outfit.tryOnImagePath?.let { withContext(Dispatchers.IO) { File(it).delete() } }
        persist()
    }
}
