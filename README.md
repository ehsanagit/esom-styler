# ESOM Styler

An Android app for phones and tablets that turns your real closet into outfits.

1. **Scan your closet.** Photograph one item, or a whole rack or bed of laid-out clothes. The AI finds each piece, crops it, and tags its type, colours, pattern, material, formality, seasons and style.
2. **Take one full-body photo.** The AI reads your body shape, proportions and skin undertone, then lists the fits and colours that suit you.
3. **Style me.** Pick an occasion and the weather. The AI builds outfits using only clothes you own, explains why they work for you, and suggests what's missing.
4. **Virtual try-on.** Gemini's image model generates a photo of you wearing the outfit.

## Choose your AI

In **Settings**, each user picks the AI that runs the stylist:

| Feature | Free (on phone) | Claude | Gemini |
|---|---|---|---|
| Closet scan | ✅ ML Kit object detection + labels + colour reading | ✅ | ✅ |
| Body analysis | ✅ ML Kit pose detection + skin-tone sampling | ✅ | ✅ |
| Outfit suggestions | ✅ rule engine (formality, weather, colour harmony) | ✅ | ✅ |
| Virtual try-on | uses Gemini | uses Gemini | ✅ |
| Cost / key | free, no key, offline | your API key | your API key (free tier) |

**Free** is the default, so the app works right after install. It is less accurate than Claude or Gemini; you can correct any tag by tapping the item.

Claude can't generate images, so try-on always uses Gemini. To use try-on, add a Gemini key even if you style with Claude.

- Claude key: https://console.anthropic.com → API Keys
- Gemini key: https://aistudio.google.com → Get API key

Model names can be changed under **Settings → Advanced** (defaults: `claude-sonnet-5-5`, `gemini-flash-latest`, `gemini-3.1-flash-image`).

## Privacy

Clothes photos, your body photo and your closet data are stored only in the app's private storage on the device. Photos are sent only to the AI provider the user chose, with their own key. API keys are stored with `EncryptedSharedPreferences`.

## Get the APK without Android Studio

Every push to `main` builds the app on GitHub:

1. Open the repo's **Actions** tab, then the latest **Build APK** run.
2. Download **esom-styler-debug-apk** (a zip) and unzip it.
3. Copy `app-debug.apk` to the phone or tablet and open it. Allow "install unknown apps" when asked.

## Build locally

You need Android Studio (Ladybug or newer) or JDK 17 + the Android SDK.

```bash
./gradlew assembleDebug          # APK at app/build/outputs/apk/debug/
./gradlew installDebug           # install on a connected device
```

## Tech

Kotlin · Jetpack Compose · Material 3 with an adaptive navigation suite (bottom bar on phones, side rail on tablets) · CameraX · OkHttp · kotlinx.serialization · Coil. minSdk 26 (Android 8.0), targetSdk 35.

```
app/src/main/java/com/esom/styler/
  MainActivity.kt        navigation, camera/gallery flow, dialogs
  MainViewModel.kt       app state and actions
  ai/AiClients.kt        Claude, Gemini and Gemini-image HTTP clients
  ai/StyleAi.kt          prompts: closet scan, body analysis, outfits, try-on
  data/                  models, local JSON store, encrypted settings
  ui/                    Closet, Style me, Me, Settings, Camera screens
  util/ImageUtils.kt     EXIF rotation, resizing, cropping
```

## Ideas for next versions

- Weather from location instead of picking it by hand
- Calendar-aware "what to wear tomorrow"
- Wear tracking (what you haven't worn in months)
- Shopping suggestions for the missing pieces
- Subscription tier with a hosted key so users don't need their own
