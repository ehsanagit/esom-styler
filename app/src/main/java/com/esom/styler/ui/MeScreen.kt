package com.esom.styler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.esom.styler.data.BodyProfile
import java.io.File

@Composable
fun MeScreen(
    profile: BodyProfile?,
    stylePref: String,
    onStylePrefChange: (String) -> Unit,
    onSaveStylePref: () -> Unit,
    onTakePhoto: () -> Unit,
    onGallery: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("My style profile", style = MaterialTheme.typography.headlineMedium)

        OutlinedTextField(
            value = stylePref,
            onValueChange = onStylePrefChange,
            label = { Text("Style I like (optional)") },
            placeholder = { Text("e.g. smart casual, minimal, earthy colours, no skinny fits") },
            modifier = Modifier.fillMaxWidth(),
            supportingText = { Text("Used for every outfit suggestion.") },
        )
        if (profile != null && stylePref != profile.stylePreference) {
            TextButton(onClick = onSaveStylePref) { Text("Save style preference") }
        }

        if (profile == null) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Take one full-body photo", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "The AI reads your body shape, proportions and skin undertone so it can pick the cuts " +
                            "and colours from your closet that suit you best. It's also the photo used for virtual try-on.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Tips: stand straight, arms slightly away from your body, fitted clothes, daylight, plain background.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    PhotoButtons(onTakePhoto, onGallery)
                }
            }
            PrivacyNote()
        } else {
            ProfileView(profile, onTakePhoto, onGallery, onDelete)
        }
    }
}

@Composable
private fun PhotoButtons(onTakePhoto: () -> Unit, onGallery: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(onClick = onTakePhoto) {
            Icon(Icons.Filled.PhotoCamera, null); Text("  Take photo")
        }
        OutlinedButton(onClick = onGallery) {
            Icon(Icons.Filled.PhotoLibrary, null); Text("  Gallery")
        }
    }
}

@Composable
private fun PrivacyNote() {
    Text(
        "Your photos stay on this device. They are only sent to the AI you chose in Settings, using your own API key, " +
            "to analyse them. Nothing is uploaded to ESOM.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ProfileView(p: BodyProfile, onTakePhoto: () -> Unit, onGallery: () -> Unit, onDelete: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth > 640.dp
        val photo = @Composable { mod: Modifier ->
            AsyncImage(
                model = File(p.photoPath), contentDescription = "Your full-body photo",
                contentScale = ContentScale.Crop,
                modifier = mod.clip(RoundedCornerShape(20.dp)),
            )
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                photo(Modifier.width(280.dp).height(460.dp))
                Column(Modifier.weight(1f)) { ProfileDetails(p, onTakePhoto, onGallery, onDelete) }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                photo(Modifier.fillMaxWidth().height(420.dp))
                ProfileDetails(p, onTakePhoto, onGallery, onDelete)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileDetails(p: BodyProfile, onTakePhoto: () -> Unit, onGallery: () -> Unit, onDelete: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Fact("Body shape", p.bodyShape)
        Fact("Proportions", p.proportions)
        Fact("Skin undertone", listOf(p.skinUndertone, p.colorSeason).filter { it.isNotBlank() }.joinToString(" · "))
        HorizontalDivider()
        Text("Fits that suit you", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            p.flatteringFits.forEach { AssistChip(onClick = {}, label = { Text(it) }) }
        }
        Text("Your best colours", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            p.colorsToFavor.forEach { c -> AssistChip(onClick = {}, label = { Text(c) }, leadingIcon = { Swatch(c) }) }
        }
        if (p.colorsToAvoid.isNotEmpty()) {
            Text("Wear less near your face", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                p.colorsToAvoid.forEach { c -> AssistChip(onClick = {}, label = { Text(c) }, leadingIcon = { Swatch(c) }) }
            }
        }
        if (p.styleNotes.isNotBlank()) {
            Text(p.styleNotes, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider()
        Text("Retake to update your profile", style = MaterialTheme.typography.labelLarge)
        PhotoButtons(onTakePhoto, onGallery)
        TextButton(onClick = onDelete) { Text("Delete my photo and profile", color = MaterialTheme.colorScheme.error) }
        PrivacyNote()
    }
}

@Composable
private fun Fact(label: String, value: String) {
    if (value.isBlank()) return
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
