// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

/**
 * Builds the chat prompt for a task (pure JVM, unit-tested).
 * ChatML is the widest-supported GGUF instruct template; when the native
 * bridge lands it should prefer the template embedded in the GGUF metadata
 * and fall back to this. User text is fenced and stripped of template
 * control tokens so typed text cannot break out of its role.
 */
object PromptBuilder {
    fun build(task: Int, text: String, instruction: String?,
              sourceLang: String?, targetLang: String?): String {
        val system = when (task) {
            AiContract.TASK_PROOFREAD ->
                "You are a proofreader. Fix spelling, grammar and punctuation. " +
                    "Keep the meaning, language and tone. Output only the corrected text."
            AiContract.TASK_TRANSLATE ->
                "You are a translator. Translate from ${lang(sourceLang)} to ${lang(targetLang)}. " +
                    "Output only the translation."
            AiContract.TASK_REWRITE ->
                "Rewrite the text as instructed. Output only the rewritten text." +
                    (instruction?.takeIf { it.isNotBlank() }?.let { " Instruction: ${clean(it)}" } ?: "")
            else -> throw AiException(AiContract.ERR_BAD_REQUEST, "Unknown task $task")
        }
        return "<|im_start|>system\n$system<|im_end|>\n" +
            "<|im_start|>user\n${clean(text)}<|im_end|>\n" +
            "<|im_start|>assistant\n"
    }

    private fun lang(code: String?): String =
        code?.takeIf { it.isNotBlank() && it != "auto" } ?: "the source language"

    private fun clean(s: String): String = s
        .replace("<|im_start|>", "")
        .replace("<|im_end|>", "")
        .trim()
}
