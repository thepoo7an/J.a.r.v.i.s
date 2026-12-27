package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudPromptComposerTest {

    @Test
    fun `sanitizeSnippet redacts common API key shapes`() {
        val inputs = listOf(
            "my key is AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ123456",
            "token sk-abcdefghijklmnop",
            "ghp_0123456789abcdef0123",
            "call with Bearer abcdefghijklmnop please",
        )
        for (input in inputs) {
            val redacted = CloudPromptComposer.sanitizeSnippet(input)
            assertTrue("expected redaction for: $input", redacted.contains("[redacted-key]"))
            assertFalse("key material leaked for: $input", redacted.contains("AIzaSy") || redacted.contains("sk-abcdef") || redacted.contains("ghp_0123") || redacted.contains("abcdefghijklmnop"))
        }
    }

    @Test
    fun `sanitizeSnippet keeps ordinary text intact`() {
        val input = "رنگ برند اصلی سرمه‌ای و سفید است"
        assertEquals(input, CloudPromptComposer.sanitizeSnippet(input))
    }

    @Test
    fun `snippetsFromMemory caps at 3 snippets and truncates long content`() {
        val snippets = (1..6).map { "memory-$it " + "x".repeat(400) }
        val result = CloudPromptComposer.snippetsFromMemory(snippets)
        assertEquals(3, result.size)
        assertTrue(result.all { it.length <= CloudPromptComposer.MAX_SNIPPET_CHARS })
    }

    @Test
    fun `buildSystemPrompt includes memory only when consented for inclusion`() {
        val withMemory = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.PERSIAN,
            memorySnippets = listOf("رنگ برند: سرمه‌ای"),
            includeMemory = true,
            planSummary = null,
        )
        assertTrue(withMemory.contains("سرمه‌ای"))
        assertTrue(withMemory.contains("fa"))

        val withoutMemory = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.PERSIAN,
            memorySnippets = listOf("رنگ برند: سرمه‌ای"),
            includeMemory = false,
            planSummary = null,
        )
        assertFalse(withoutMemory.contains("سرمه‌ای"))
    }

    @Test
    fun `buildSystemPrompt redacts key material smuggled inside memory snippets`() {
        val prompt = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.ENGLISH,
            memorySnippets = listOf("gemini key: AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ123456"),
            includeMemory = true,
            planSummary = null,
        )
        assertFalse(prompt.contains("AIzaSyABCDEFGHIJKLMNOPQRSTUVWXYZ123456"))
        assertTrue(prompt.contains("[redacted-key]"))
    }

    @Test
    fun `buildSystemPrompt research lens demands grounded honesty`() {
        val prompt = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.ENGLISH,
            memorySnippets = emptyList(),
            includeMemory = false,
            planSummary = null,
            requiresResearch = true,
        )
        assertTrue(prompt.contains("live web search"))
        assertTrue(prompt.contains("ungrounded"))
        val plain = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.ENGLISH,
            memorySnippets = emptyList(),
            includeMemory = false,
            planSummary = null,
        )
        assertFalse(plain.contains("live web search"))
    }

    @Test
    fun `buildSystemPrompt always respects the hard cap and mentions no tools rule`() {
        val prompt = CloudPromptComposer.buildSystemPrompt(
            languageHint = AppLocale.ENGLISH,
            memorySnippets = List(10) { "snippet $it " + "y".repeat(500) },
            includeMemory = true,
            planSummary = "1 step: publish",
        )
        assertTrue(prompt.length <= CloudPromptComposer.MAX_SYSTEM_PROMPT_CHARS)
        assertTrue(prompt.contains("never execute tools"))
    }
}
