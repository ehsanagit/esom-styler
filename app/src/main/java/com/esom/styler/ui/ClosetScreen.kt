package com.esom.styler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.esom.styler.data.ClosetItem
import java.io.File
import kotlin.math.roundToInt

val CATEGORIES = listOf("top", "bottom", "dress", "outerwear", "shoes", "accessory")

fun String.cap() = replaceFirstChar { it.uppercase() }

@Composable
fun ClosetScreen(
    closet: List<ClosetItem>,
    onScan: () -> Unit,
    onGallery: () -> Unit,
    onSave: (ClosetItem) -> Unit,
    onDelete: (ClosetItem) -> Unit,
) {
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<ClosetItem?>(null) }
    val shown = if (filter == null) closet else closet.filter { it.category == filter }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp)) {
                Text("My closet", style = MaterialTheme.typography.headlineMedium)
                Text("${closet.size} pieces", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item { FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text("All") }) }
                items(CATEGORIES) { c ->
                    val count = closet.count { it.category == c }
                    FilterChip(
                        selected = filter == c,
                        onClick = { filter = if (filter == c) null else c },
                        label = { Text("${c.cap()} $count") },
                    )
                }
            }

            if (closet.isEmpty()) {
                EmptyCloset(Modifier.weight(1f))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(150.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 120.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    items(shown, key = { it.id }) { item -> ItemCard(item) { editing = item } }
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomEnd).padding(20.dp),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SmallFloatingActionButton(onClick = onGallery) { Icon(Icons.Filled.PhotoLibrary, "Add from gallery") }
            ExtendedFloatingActionButton(
                onClick = onScan,
                icon = { Icon(Icons.Filled.PhotoCamera, null) },
                text = { Text("Scan clothes") },
            )
        }
    }

    editing?.let { item ->
        ItemEditor(item, onDismiss = { editing = null }, onSave = { onSave(it); editing = null }, onDelete = { onDelete(it); editing = null })
    }
}

@Composable
private fun EmptyCloset(modifier: Modifier) {
    Column(
        modifier.fillMaxWidth().padding(40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Filled.Checkroom, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(16.dp))
        Text("Your closet is empty", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Tap Scan clothes and photograph your items one by one, or snap a whole rack. " +
                "The AI cuts each piece out and tags its type, colour and style.",
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
fun ItemThumb(item: ClosetItem, modifier: Modifier = Modifier) {
    AsyncImage(
        model = File(item.imagePath),
        contentDescription = item.subtype.ifBlank { item.category },
        contentScale = ContentScale.Crop,
        modifier = modifier.clip(RoundedCornerShape(12.dp)),
    )
}

@Composable
private fun ItemCard(item: ClosetItem, onClick: () -> Unit) {
    Card(onClick = onClick) {
        ItemThumb(item, Modifier.fillMaxWidth().aspectRatio(0.8f))
        Column(Modifier.padding(10.dp)) {
            Text(
                item.subtype.ifBlank { item.category.cap() },
                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                item.colors.take(4).forEach { Swatch(it, 12.dp) }
                Spacer(Modifier.size(4.dp))
                Text(item.category.cap(), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ItemEditor(
    item: ClosetItem,
    onDismiss: () -> Unit,
    onSave: (ClosetItem) -> Unit,
    onDelete: (ClosetItem) -> Unit,
) {
    var category by remember { mutableStateOf(item.category) }
    var subtype by remember { mutableStateOf(item.subtype) }
    var colors by remember { mutableStateOf(item.colors.joinToString(", ")) }
    var tags by remember { mutableStateOf(item.styleTags.joinToString(", ")) }
    var formality by remember { mutableFloatStateOf(item.formality.toFloat()) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit item") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ItemThumb(item, Modifier.fillMaxWidth().height(200.dp))
                if (item.description.isNotBlank()) {
                    Text(item.description, style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    CATEGORIES.forEach { c ->
                        FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c.cap()) })
                    }
                }
                OutlinedTextField(subtype, { subtype = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(colors, { colors = it }, label = { Text("Colours (comma separated)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(tags, { tags = it }, label = { Text("Style tags") }, modifier = Modifier.fillMaxWidth())
                Text("Formality: ${formalityLabel(formality.roundToInt())}")
                Slider(formality, { formality = it }, valueRange = 1f..5f, steps = 3)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    item.copy(
                        category = category,
                        subtype = subtype.trim(),
                        colors = colors.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        styleTags = tags.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                        formality = formality.roundToInt(),
                    ),
                )
            }) { Text("Save") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { if (confirmDelete) onDelete(item) else confirmDelete = true }) {
                    Text(if (confirmDelete) "Tap again to delete" else "Delete", color = MaterialTheme.colorScheme.error)
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

fun formalityLabel(f: Int) = when (f) {
    1 -> "Very casual"
    2 -> "Casual"
    3 -> "Smart casual"
    4 -> "Business"
    else -> "Formal"
}
