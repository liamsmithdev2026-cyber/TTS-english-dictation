# TTS English Dictation (黑金声学 · Black-Gold Acoustic Editorial)

An offline-first Android English dictation and vocabulary mastery app built with **Jetpack Compose**, **sherpa-onnx** (Kokoro multi-speaker EN-US/EN-UK TTS), and an embedded **SQLite** lexicon engine (`lexicon_master.db`).

## Features
- **Black-Gold Acoustic Editorial UI**: Warm ivory parchment canvas (`#F7F4EE`), obsidian hero consoles (`#161618`), caramel warm gold (`#C88D32`), and full Light / Dark / System theme support.
- **Offline Multi-Speaker TTS (Optional Manual Import)**: Lightweight APK with zero bundled multi-hundred-MB model weights. Uses online dictionary native audio + Android system TTS fallback out of the box, and supports manual import of Kokoro / Piper / Matcha ONNX models (folder or `.zip`) in **Settings → 语音与模型设置** with acoustic parameter tuning and real-time pronunciation diagnostics.
- **4-Stage Network Fallback & Audit**: Offline Kokoro lexicon check → local MP3 cache → online dictionary fallback (Youdao / Baidu / custom template) → Android system TTS, with full request audit logs.
- **SQLite Lexicon & Mastery System**: Dual-table `words` / `phrases` SQLite core, `.mdx` & external `.db` dictionary import/mapping, Ebbinghaus retention tracking, AI grading import, and final mastery verification.

## Build Setup
1. For release signing, create `keystore.properties` in the project root:
   ```properties
   storeFile=path/to/your_key.jks
   storePassword=your_store_password
   keyAlias=your_key_alias
   keyPassword=your_key_password
   ```
2. Build release APK:
   ```powershell
   .\gradlew.bat assembleRelease
   ```
