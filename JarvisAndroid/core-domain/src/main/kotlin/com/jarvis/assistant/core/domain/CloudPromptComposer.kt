package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale

/**
 * Assembles the system prompt for cloud BYOM calls.
 *
 * Pure Kotlin: no Android imports, no network. Unit-tested in
 * CloudPromptComposerTest.kt. Hard caps keep payloads small and
 * predictable; obvious API-key material is redacted defensively so a
 * key that accidentally landed inside a memory item never travels to a
 * cloud provider.
 */
object CloudPromptComposer {
    const val MAX_MEMORY_SNIPPETS = 3
    const val MAX_SNIPPET_CHARS = 200
    const val MAX_SYSTEM_PROMPT_CHARS = 2000

    /** Matches common API-key shapes across providers (Google, OpenAI, GitHub, Slack, generic bearer). */
    private val secretPattern = Regex(
        """AIza[0-9A-Za-z_\-]{10,}|sk-[0-9A-Za-z_\-]{8,}|ghp_[0-9A-Za-z]{8,}|Bearer\s+[0-9A-Za-z_\-.]{8,}|xox[abprs]-[0-9A-Za-z\-]{8,}""",
    )

    fun sanitizeSnippet(text: String): String =
        secretPattern.replace(text, "[redacted-key]")

    /** Sanitize, truncate and cap the caller-provided memory snippets. */
    fun snippetsFromMemory(rawSnippets: List<String>): List<String> =
        rawSnippets
            .map { sanitizeSnippet(it).take(MAX_SNIPPET_CHARS) }
            .filter { it.isNotBlank() }
            .take(MAX_MEMORY_SNIPPETS)

    fun buildSystemPrompt(
        languageHint: AppLocale,
        memorySnippets: List<String>,
        includeMemory: Boolean,
        planSummary: String?,
        requiresResearch: Boolean = false,
    ): String {
        val lang = if (languageHint == AppLocale.PERSIAN) "fa" else "en"
        val memoryBlock = if (includeMemory && memorySnippets.isNotEmpty()) {
            "\n- Known about the user (consented memory, truncated, keys redacted):\n" +
                memorySnippets.joinToString("\n") { "  - ${sanitizeSnippet(it).take(MAX_SNIPPET_CHARS)}" }
        } else {
            ""
        }
        val planBlock = planSummary?.takeIf { it.isNotBlank() }?.let {
            "\n- Current multi-step pipeline (proposed by the LOCAL planner — you do not run tools):\n  ${it.take(400)}"
        } ?: ""
        val researchBlock = if (requiresResearch) {
            "\n- The user is asking for up-to-date facts. If you have live web search, use it and rely on what it returns. If you do NOT have live search, say plainly that the answer is an ungrounded explanation, not verified current fact."
        } else {
            ""
        }

        val raw = buildString {
            append("You are Jarvis, a concise bilingual Persian (fa) and English (en) personal assistant on Android.\n")
            append("Rules:\n")
            append("- User language hint: ").append(lang).append(". Reply in that language whenever possible.\n")
            append("- You never execute tools, tap apps, send messages or spend money. Device actions are proposed to the user; L3/L4 steps always require explicit confirmation in the app.\n")
            append("- Be brief (under 120 words). Plain text only; no markdown headings or tables.\n")
            append("- Never claim a task completed unless the local pipeline reported it. Describe only what was done and what awaits approval.\n")
            append("- If unsure or the answer needs live data you do not have, say so honestly.")
            append(memoryBlock)
            append(planBlock)
            append(researchBlock)
        }
        return raw.take(MAX_SYSTEM_PROMPT_CHARS)
    }
}
