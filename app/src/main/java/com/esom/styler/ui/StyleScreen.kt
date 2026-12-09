package com.esom.styler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.esom.styler.data.ClosetItem
import com.esom.styler.data.Outfit

private val OCCASIONS = listOf("Everyday", "Work", "Weekend", "Date night", "Wedding guest", "Party", "Gym", "Travel")
private val WEATHER = listOf("Hot", "Warm", "Mild", "Cool", "Cold", "Rainy", "Snowy")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StyleScreen(
    closet: List<ClosetItem>,
    outfits: List<Outfit>,
    missingPieces: List<String>,
    hasProfile: Boolean,
    hasGeminiKey: Boolean,
    onSuggest: (occasion: String, weather: String) -> Unit,
    onToggleSave: (Outfit) -> Unit,
    onDelete: (Outfit) -> Unit,
    onTryOn: (Outfit) -> Unit,
    onViewTryOn: (Outfit) -> Unit,
    onGoToMe: () -> Unit,
) {
    var occasion by rememberSaveable { mutableStateOf("Everyday") }
    var customOccasion by rememberSaveable { mutableStateOf("") }
    var weather by rememberSaveable { mutableStateOf("Mild") }

    val byId = closet.associateBy { it.id }
    val suggestions = outfits.filter { !it.saved }
    val saved = outfits.filter { it.saved }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(330.dp),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Style me", style = MaterialTheme.typography.headlineMedium)
                if (!hasProfile) {
                    Card(onClick = onGoToMe, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Person, null)
                            Spacer(Modifier.width(10.dp))
                            Text("Add your full-body photo in Me so outfits match your shape and colouring.")
                        }
                    }
                }
                Text("Occasion", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OCCASIONS.forEach { o ->
                        FilterChip(selected = occasion == o && customOccasion.isBlank(),
                            onClick = { occasion = o; customOccasion = "" }, label = { Text(o) })
                    }
                }
                OutlinedTextField(
                    customOccasion, { customOccasion = it },
                    label = { Text("Or describe it") },
                    placeholder = { Text("e.g. job interview at a tech startup") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Text("Weather", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WEATHER.forEach { w -> FilterChip(selected = weather == w, onClick = { weather = w }, label = { Text(w) }) }
                }
                Button(
                    onClick = { onSuggest(customOccasion.ifBlank { occasion }, weather) },
                    enabled = closet.size >= 2,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.AutoAwesome, null); Text("  Suggest outfits")
                }
                if (closet.size < 2) {
                    Text("Scan at least a few pieces in Closet first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (missingPieces.isNotEmpty()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("Worth adding to your closet", style = MaterialTheme.typography.titleSmall)
                            missingPieces.forEach { Text("• $it", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
            }
        }

        if (suggestions.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Suggestions", style = MaterialTheme.typography.headlineSmall) }
            items(suggestions, key = { it.id }) { o ->
                OutfitCard(o, byId, hasGeminiKey, onToggleSave, onDelete, onTryOn, onViewTryOn)
            }
        }
        if (saved.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text("Saved looks", style = MaterialTheme.typography.headlineSmall) }
            items(saved, key = { it.id }) { o ->
                OutfitCard(o, byId, hasGeminiKey, onToggleSave, onDelete, onTryOn, onViewTryOn)
            }
        }
    }
}

@Composable
private fun OutfitCard(
    outfit: Outfit,
    byId: Map<String, ClosetItem>,
    hasGeminiKey: Boolean,
    onToggleSave: (Outfit) -> Unit,
    onDelete: (Outfit) -> Unit,
    onTryOn: (Outfit) -> Unit,
    onViewTryOn: (Outfit) -> Unit,
) {
    val pieces = outfit.itemIds.mapNotNull { byId[it] }
    Card {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(outfit.name, style = MaterialTheme.typography.titleMedium)
                    if (outfit.occasion.isNotBlank()) {
                        Text(outfit.occasion, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                IconButton(onClick = { onToggleSave(outfit) }) {
                    Icon(if (outfit.saved) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                        if (outfit.saved) "Unsave" else "Save look")
                }
                IconButton(onClick = { onDelete(outfit) }) { Icon(Icons.Filled.Delete, "Remove") }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pieces, key = { it.id }) { item ->
                    Column(Modifier.width(96.dp)) {
                        ItemThumb(item, Modifier.size(96.dp, 120.dp))
                        Text(item.subtype.ifBlank { item.category.cap() }, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                    }
                }
            }
            if (outfit.reason.isNotBlank()) Text(outfit.reason, style = MaterialTheme.typography.bodyMedium)
            if (outfit.stylingTips.isNotBlank()) {
                Text("Tip: ${outfit.stylingTips}", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onTryOn(outfit) }) {
                    Icon(Icons.Filled.AutoAwesome, null)
                    Text(if (outfit.tryOnImagePath == null) "  Try it on" else "  Redo try-on")
                }
                if (outfit.tryOnImagePath != null) {
                    OutlinedButton(onClick = { onViewTryOn(outfit) }) { Icon(Icons.Filled.Image, null); Text("  View") }
                }
            }
            if (!hasGeminiKey) {
                Text("Try-on needs a Gemini key in Settings.", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
