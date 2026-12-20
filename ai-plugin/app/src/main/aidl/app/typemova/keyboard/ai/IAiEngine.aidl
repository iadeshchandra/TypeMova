package app.typemova.keyboard.ai;

import app.typemova.keyboard.ai.IAiCallback;

/**
 * TypeMova offline-AI contract, version 1. Mirrors the GIF plugin pattern:
 * a separately installed app, bound by explicit package + action, async
 * oneway calls with results on a callback. The core never loads plugin code
 * (no DexClassLoader) and never sees the model file.
 *
 * task: 0=proofread, 1=translate, 2=rewrite (see AiContract).
 * Error codes: see AiContract.ERR_*.
 */
interface IAiEngine {
    int getContractVersion();
    /** true when a GGUF model is imported AND the native engine is built in. */
    boolean isReady();
    /** Display name of the imported model, or null. Never a filesystem path. */
    String getModelName();
    oneway void generate(int requestId, int task, String text, String instruction,
                         String sourceLang, String targetLang, IAiCallback cb);
    oneway void cancel(int requestId);
    boolean unloadModel();
}
