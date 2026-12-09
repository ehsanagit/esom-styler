package com.esom.styler.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.esom.styler.auth.EsomUser

/** Sign-in card: Google or email. Shows the signed-in account when there is one. */
@Composable
fun AccountPanel(
    user: EsomUser?,
    busy: Boolean,
    onGoogle: () -> Unit,
    onEmailSignIn: (String, String) -> Unit,
    onCreateAccount: (String, String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSignOut: () -> Unit,
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (user != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AccountCircle, null, Modifier.size(40.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(user.name ?: "ESOM account", style = MaterialTheme.typography.titleMedium)
                        Text(user.email ?: "", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onSignOut) { Text("Sign out") }
                }
                Text(
                    "Signed in: styling and try-on can use ESOM's Gemini with no API key.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                SignInForm(busy, onGoogle, onEmailSignIn, onCreateAccount, onResetPassword)
            }
        }
    }
}

@Composable
private fun ColumnScope.SignInForm(
    busy: Boolean,
    onGoogle: () -> Unit,
    onEmailSignIn: (String, String) -> Unit,
    onCreateAccount: (String, String) -> Unit,
    onResetPassword: (String) -> Unit,
) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var creating by rememberSaveable { mutableStateOf(false) }

    Text("ESOM account", style = MaterialTheme.typography.titleMedium)
    Text(
        "Sign in to use Gemini styling and virtual try-on without an API key.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Button(onClick = onGoogle, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
        Text("G", fontWeight = FontWeight.Bold); Text("   Continue with Google")
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f)); Text("  or email  ", style = MaterialTheme.typography.labelSmall); HorizontalDivider(Modifier.weight(1f))
    }
    OutlinedTextField(
        email, { email = it }, label = { Text("Email") }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        password, { password = it }, label = { Text("Password") }, singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        modifier = Modifier.fillMaxWidth(),
    )
    if (busy) {
        CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
    } else {
        OutlinedButton(
            onClick = { if (creating) onCreateAccount(email, password) else onEmailSignIn(email, password) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (creating) "Create account" else "Sign in with email") }
        Row {
            TextButton(onClick = { creating = !creating }) {
                Text(if (creating) "I have an account" else "New here? Create account")
            }
            Spacer(Modifier.weight(1f))
            if (!creating) TextButton(onClick = { onResetPassword(email) }) { Text("Forgot password?") }
        }
    }
}

/** First-launch screen: sign in, or carry on with the free on-phone mode. */
@Composable
fun WelcomeScreen(
    busy: Boolean,
    onGoogle: () -> Unit,
    onEmailSignIn: (String, String) -> Unit,
    onCreateAccount: (String, String) -> Unit,
    onResetPassword: (String) -> Unit,
    onSkip: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 480.dp).verticalScroll(rememberScrollState()).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Spacer(Modifier.height(24.dp))
                Icon(Icons.Filled.Checkroom, null, Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
                Text("ESOM Styler", style = MaterialTheme.typography.headlineMedium)
                Text(
                    "Scan your closet, take one full-body photo, and get outfits from clothes you already own.",
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                AccountPanel(null, busy, onGoogle, onEmailSignIn, onCreateAccount, onResetPassword, onSignOut = {})
                TextButton(onClick = onSkip) { Text("Skip — use the free on-phone mode") }
                Text(
                    "Free mode runs entirely on your phone. You can sign in later in Settings.",
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
