package com.esom.styler

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.esom.styler.ui.CameraScreen
import com.esom.styler.ui.CaptureMode
import com.esom.styler.ui.ClosetScreen
import com.esom.styler.ui.EsomTheme
import com.esom.styler.ui.MeScreen
import com.esom.styler.ui.SettingsScreen
import com.esom.styler.ui.StyleScreen
import com.esom.styler.ui.WelcomeScreen
import androidx.compose.ui.platform.LocalContext
import android.app.Activity
import java.io.File

private enum class Tab(val label: String, val icon: ImageVector) {
    CLOSET("Closet", Icons.Filled.Checkroom),
    STYLE("Style me", Icons.Filled.AutoAwesome),
    ME("Me", Icons.Filled.Person),
    SETTINGS("Settings", Icons.Filled.Settings),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EsomTheme { StylerRoot() } }
    }
}

@Composable
private fun StylerRoot(vm: MainViewModel = viewModel()) {
    val closet by vm.items.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val outfits by vm.outfits.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val missing by vm.missingPieces.collectAsStateWithLifecycle()
    val tryOnShown by vm.tryOnShown.collectAsStateWithLifecycle()
    val user by vm.user.collectAsStateWithLifecycle()
    val authBusy by vm.authBusy.collectAsStateWithLifecycle()
    val showWelcome by vm.showWelcome.collectAsStateWithLifecycle()
    val activity = LocalContext.current as Activity

    var tab by rememberSaveable { mutableStateOf(Tab.CLOSET) }
    var cameraMode by rememberSaveable { mutableStateOf<CaptureMode?>(null) }
    var pickMode by rememberSaveable { mutableStateOf(CaptureMode.CLOSET) }
    var stylePref by rememberSaveable(profile?.stylePreference) { mutableStateOf(profile?.stylePreference ?: "") }

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    fun handlePhoto(mode: CaptureMode, file: File) {
        when (mode) {
            CaptureMode.CLOSET -> { tab = Tab.CLOSET; vm.scanClosetPhoto(file) }
            CaptureMode.BODY -> { tab = Tab.ME; vm.analyzeBody(file, stylePref) }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        cameraMode = null
        if (uri != null) {
            val mode = pickMode
            vm.importFromGallery(uri) { f -> handlePhoto(mode, f) }
        }
    }
    fun openGallery(mode: CaptureMode) {
        pickMode = mode
        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { t ->
                item(
                    selected = tab == t,
                    onClick = { tab = t },
                    icon = { Icon(t.icon, contentDescription = t.label) },
                    label = { Text(t.label) },
                )
            }
        },
    ) {
        Scaffold(snackbarHost = { SnackbarHost(snackbar) }) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    Tab.CLOSET -> ClosetScreen(
                        closet = closet,
                        onScan = { cameraMode = CaptureMode.CLOSET },
                        onGallery = { openGallery(CaptureMode.CLOSET) },
                        onSave = { vm.updateItem(it) },
                        onDelete = { vm.deleteItem(it) },
                    )
                    Tab.STYLE -> StyleScreen(
                        closet = closet,
                        outfits = outfits,
                        missingPieces = missing,
                        hasProfile = profile != null,
                        hasGeminiKey = settings.geminiKey.isNotBlank(),
                        onSuggest = { o, w -> vm.suggest(o, w) },
                        onToggleSave = { vm.toggleSaved(it) },
                        onDelete = { vm.deleteOutfit(it) },
                        onTryOn = { vm.tryOn(it) },
                        onViewTryOn = { vm.showTryOn(it) },
                        onGoToMe = { tab = Tab.ME },
                    )
                    Tab.ME -> MeScreen(
                        profile = profile,
                        stylePref = stylePref,
                        onStylePrefChange = { stylePref = it },
                        onSaveStylePref = { vm.saveStylePreference(stylePref) },
                        onTakePhoto = { cameraMode = CaptureMode.BODY },
                        onGallery = { openGallery(CaptureMode.BODY) },
                        onDelete = { vm.deleteProfile() },
                    )
                    Tab.SETTINGS -> SettingsScreen(
                        current = settings,
                        onSave = { new ->
                            vm.updateSettings { new }
                            tab = Tab.CLOSET
                        },
                        user = user,
                        authBusy = authBusy,
                        onGoogle = { vm.signInWithGoogle(activity) },
                        onEmailSignIn = { e, p -> vm.signInWithEmail(e, p) },
                        onCreateAccount = { e, p -> vm.createAccount(e, p) },
                        onResetPassword = { vm.resetPassword(it) },
                        onSignOut = { vm.signOut() },
                    )
                }
            }
        }
    }

    if (showWelcome) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = false, dismissOnClickOutside = false),
        ) {
            Box(Modifier.fillMaxSize()) {
                WelcomeScreen(
                    busy = authBusy,
                    onGoogle = { vm.signInWithGoogle(activity) },
                    onEmailSignIn = { e, p -> vm.signInWithEmail(e, p) },
                    onCreateAccount = { e, p -> vm.createAccount(e, p) },
                    onResetPassword = { vm.resetPassword(it) },
                    onSkip = { vm.finishWelcome() },
                )
                SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter))
            }
        }
    }

    cameraMode?.let { mode ->
        Dialog(
            onDismissRequest = { cameraMode = null },
            properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
        ) {
            CameraScreen(
                mode = mode,
                newFile = vm::newCaptureFile,
                onCaptured = { file -> cameraMode = null; handlePhoto(mode, file) },
                onPickGallery = { openGallery(mode) },
                onClose = { cameraMode = null },
            )
        }
    }

    tryOnShown?.let { outfit ->
        Dialog(onDismissRequest = vm::closeTryOn, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                AsyncImage(
                    model = outfit.tryOnImagePath?.let { File(it) },
                    contentDescription = "Try-on of ${outfit.name}",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                Column(Modifier.safeDrawingPadding().padding(8.dp)) {
                    IconButton(onClick = vm::closeTryOn) { Icon(Icons.Filled.Close, "Close", tint = Color.White) }
                    Text(outfit.name, color = Color.White, style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(start = 12.dp))
                }
                Text(
                    "AI preview — fit and drape are approximate.",
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(12.dp),
                )
            }
        }
    }

    busy?.let { label ->
        Dialog(onDismissRequest = {}, properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)) {
            Column(
                Modifier
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.large)
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                CircularProgressIndicator()
                Text(label, textAlign = TextAlign.Center)
                Text("Using ${if (label.startsWith("Dressing")) "Gemini image" else settings.provider.label}",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = vm::cancel) { Text("Cancel") }
            }
        }
    }
}
