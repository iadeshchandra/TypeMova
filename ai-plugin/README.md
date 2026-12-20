# TypeMova AI Plugin

TypeMova's own offline-AI engine app — the replacement for downloading
LeanBitLab's `LeanType-Offline-AI-Plugin` APK into the keyboard process.

- Separate installed app (`app.typemova.keyboard.ai`), bound by the keyboard
  over AIDL, exactly like the GIF plugin (`plugin/`). The keyboard never
  loads plugin code (no DexClassLoader) and never touches the model file.
- **No INTERNET permission.** Models are bring-your-own GGUF files chosen
  with the system file picker. Nothing can phone home, by construction.
- Honest skeleton: model import/validation/storage, the AIDL contract,
  prompt building and request/cancel plumbing are real and unit-tested.
  The llama.cpp native bridge is **not built yet** — generation returns
  `ERR_ENGINE_NOT_BUILT` instead of inventing text. See
  `../docs/OFFLINE-AI-PLUGIN.md` for the plan, model guidance and limits.

Staged inside the main repo under `ai-plugin/` until the owner creates the
separate repo (same path the GIF plugin took); then it moves as-is.
