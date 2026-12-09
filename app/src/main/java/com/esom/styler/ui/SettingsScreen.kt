package com.esom.styler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.esom.styler.data.AiProvider
import com.esom.styler.data.AppSettings
import com.esom.styler.auth.EsomUser

@Composable
fun SettingsScreen(
    current: AppSettings,
    onSave: (AppSettings) -> Unit,
    user: EsomUser? = null,
    authBusy: Boolean = false,
    onGoogle: () -> Unit = {},
    onEmailSignIn: (String, String) -> Unit = { _, _ -> },
    onCreateAccount: (String, String) -> Unit = { _, _ -> },
    onResetPassword: (String) -> Unit = {},
    onSignOut: () -> Unit = {},
) {
    var provider by remember(current) { mutableStateOf(current.provider) }
    var claudeKey by remember(current) { mutableStateOf(current.claudeKey) }
    var geminiKey by remember(current) { mutableStateOf(current.geminiKey) }
    var claudeModel by remember(current) { mutableStateOf(current.claudeModel) }
    var geminiModel by remember(current) { mutableStateOf(current.geminiModel) }
    var imageModel by remember(current) { mutableStateOf(current.geminiImageModel) }
    var showAdvanced by remember { mutableStateOf(false) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp).widthIn(max = 720.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("Settings", style = MaterialTheme.typography.headlineMedium)

        AccountPanel(user, authBusy, onGoogle, onEmailSignIn, onCreateAccount, onResetPassword, onSignOut)

        Text("Which AI styles you?", style = MaterialTheme.typography.titleMedium)
        Text(
            "Used for scanning clothes, reading your full-body photo and choosing outfits. " +
                "The free option runs entirely on this phone: no key, no cost, photos never leave the device, " +
                "but its tags and advice are simpler. Claude and Gemini are smarter and use your own API key. " +
                "You can switch any time; your closet stays the same.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AiProvider.entries.forEach { p ->
            Row(
                Modifier.fillMaxWidth().selectable(selected = provider == p, onClick = { provider = p }, role = Role.RadioButton),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = provider == p, onClick = null)
                Text(
                    p.label + if (p == AiProvider.ESOM_ACCOUNT && user == null) "  (sign in above)" else "",
                    Modifier.padding(start = 8.dp),
                )
            }
        }

        HorizontalDivider()
        Text("Your own API keys (advanced)", style = MaterialTheme.typography.titleMedium)
        KeyField(
            "Claude API key", claudeKey, { claudeKey = it },
            "Optional, for the Claude option. Get one at console.anthropic.com → API keys.",
        )
        KeyField(
            "Gemini API key", geminiKey, { geminiKey = it },
            "Optional. Get one at aistudio.google.com (has a free tier). Not needed if you're signed in to an ESOM account.",
        )

        TextButton(onClick = { showAdvanced = !showAdvanced }) {
            Text(if (showAdvanced) "Hide model names" else "Advanced: model names")
        }
        if (showAdvanced) {
            OutlinedTextField(claudeModel, { claudeModel = it }, label = { Text("Claude model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(geminiModel, { geminiModel = it }, label = { Text("Gemini model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(imageModel, { imageModel = it }, label = { Text("Gemini try-on (image) model") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = {
                claudeModel = AppSettings.DEFAULT_CLAUDE_MODEL
                geminiModel = AppSettings.DEFAULT_GEMINI_MODEL
                imageModel = AppSettings.DEFAULT_GEMINI_IMAGE_MODEL
            }) { Text("Reset to defaults") }
        }

        Button(
            onClick = {
                onSave(
                    current.copy(
                        provider = provider,
                        claudeKey = claudeKey,
                        geminiKey = geminiKey,
                        claudeModel = claudeModel,
                        geminiModel = geminiModel,
                        geminiImageModel = imageModel,
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Save settings") }

        Text(
            "Keys are stored encrypted on this device and only sent to Anthropic or Google. " +
                "Each scan, analysis or try-on is billed to your own key.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text("ESOM Styler 0.3.0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
    }
}

@Composable
private fun KeyField(label: String, value: String, onChange: (String) -> Unit, help: String) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, if (visible) "Hide" else "Show")
            }
        },
        supportingText = { Text(help) },
        modifier = Modifier.fillMaxWidth(),
    )
}
