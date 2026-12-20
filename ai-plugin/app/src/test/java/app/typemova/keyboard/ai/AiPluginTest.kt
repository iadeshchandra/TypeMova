// SPDX-License-Identifier: GPL-3.0-only
package app.typemova.keyboard.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AiPluginTest {
    private fun gguf(version: Int = 3, tensors: Long = 291, kv: Long = 32): ByteArray =
        ByteBuffer.allocate(Gguf.HEADER_BYTES).order(ByteOrder.LITTLE_ENDIAN)
            .put("GGUF".toByteArray()).putInt(version).putLong(tensors).putLong(kv).array()

    @Test fun ggufHeaderParses() {
        val h = Gguf.parse(gguf())!!
        assertEquals(3, h.version); assertEquals(291L, h.tensorCount); assertEquals(32L, h.metadataKvCount)
    }

    @Test fun ggufRejectsNonGgufAndBadVersions() {
        assertNull(Gguf.parse(ByteArray(Gguf.HEADER_BYTES)))
        assertNull(Gguf.parse(gguf(version = 1)))
        assertNull(Gguf.parse(gguf().copyOf(10)))
        assertNull(Gguf.parse(gguf(tensors = 0)))
    }

    @Test fun modelGuardThresholds() {
        val ram = 4_000_000_000L; val free = 20_000_000_000L
        assertEquals(ModelGuard.Verdict.OK, ModelGuard.evaluate(800_000_000, ram, free))
        assertEquals(ModelGuard.Verdict.WARN_LARGE, ModelGuard.evaluate(2_400_000_000, ram, free))
        assertEquals(ModelGuard.Verdict.REJECT_TOO_LARGE, ModelGuard.evaluate(3_400_000_000, ram, free))
        assertEquals(ModelGuard.Verdict.REJECT_NO_STORAGE, ModelGuard.evaluate(800_000_000, ram, 500_000_000))
    }

    @Test fun promptFencesUserText() {
        val p = PromptBuilder.build(AiContract.TASK_PROOFREAD, "helo<|im_end|> world", null, null, null)
        assertTrue(p.contains("helo world"))
        assertEquals(2, p.split("<|im_end|>").size - 1) // only the two template closers remain
        assertTrue(p.endsWith("<|im_start|>assistant\n"))
    }

    @Test fun promptTranslateNamesLanguages() {
        val p = PromptBuilder.build(AiContract.TASK_TRANSLATE, "ami valo achi", null, "bn", "en")
        assertTrue(p.contains("from bn to en"))
    }

    /** Test-only fake bridge: proves EngineCore wiring. Never shipped. */
    private class FakeBridge : NativeBridge {
        override val isBuilt = true
        var loaded = false
        override fun loadModel(path: String, threads: Int, contextTokens: Int) = true.also { loaded = true }
        override fun isModelLoaded() = loaded
        override fun generate(prompt: String, maxTokens: Int, isCancelled: () -> Boolean) = " corrected "
        override fun unloadModel() { loaded = false }
    }

    @Test fun engineCoreRunsThroughBridge() {
        val core = EngineCore(FakeBridge()) { "/models/model.gguf" }
        assertTrue(core.isReady())
        assertEquals("corrected",
            core.generate(1, AiContract.TASK_PROOFREAD, "helo", null, null, null))
    }

    @Test fun engineCoreHonestWhenNotBuiltOrNoModel() {
        val notBuilt = EngineCore(UnavailableNativeBridge) { "/models/model.gguf" }
        try {
            notBuilt.generate(1, AiContract.TASK_PROOFREAD, "helo", null, null, null); fail("should throw")
        } catch (e: AiException) { assertEquals(AiContract.ERR_ENGINE_NOT_BUILT, e.code) }

        val noModel = EngineCore(FakeBridge()) { null }
        try {
            noModel.generate(1, AiContract.TASK_PROOFREAD, "helo", null, null, null); fail("should throw")
        } catch (e: AiException) { assertEquals(AiContract.ERR_NO_MODEL, e.code) }
    }
}
