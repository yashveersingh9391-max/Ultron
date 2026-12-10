# ULTRON — Personal Android Voice Assistant

A Kotlin + Jetpack Compose Android app that gives you a voice-controlled **ULTRON** assistant capable of controlling your Android phone (opening apps, tapping buttons by label, typing text, scrolling, toggling the flashlight, adjusting volume, navigating Home/Back/Recents, and running web searches).

## Setup Instructions
1. **Unzip & Open in Android Studio** (Ladybug or newer, JDK 17).
2. **Build & Install on your Android Phone**: Connect your phone with USB Debugging enabled (or build an APK via `Build > Build Bundle(s) / APK(s) > Build APK(s)`).
3. **Add Your API Key & Voice**:
   - Open ULTRON and tap the **Settings** gear icon.
   - Paste your **Gemini** or **OpenAI** API key.
   - Choose your Voice Engine:
     - **Local TTS** (works offline with deep pitch tuning),
     - **ElevenLabs** (paste your ElevenLabs API key + custom ULTRON Voice ID), or
     - **Custom API** (point to any TTS server URL returning MP3/WAV audio bytes).
4. **Enable Phone Control**:
   - In Settings, tap **Open Android Accessibility Settings**, select **ULTRON Phone Control**, and turn it **ON**.
