package com.jarvis.assistant.core.domain

import com.jarvis.assistant.core.model.AppLocale
import com.jarvis.assistant.core.model.IntentType
import com.jarvis.assistant.core.model.PlatformType
import com.jarvis.assistant.core.model.RiskLevel
import com.jarvis.assistant.core.model.RouteDecision
import com.jarvis.assistant.core.model.TaskPlan
import com.jarvis.assistant.core.model.TaskStep
import com.jarvis.assistant.core.model.TaskStepStatus

/**
 * Multi-step task planner inspired by HuggingGPT's 4-stage pipeline:
 * plan -> assign tool/risk -> execute sequentially -> synthesize result.
 * Mandatory confirmation gates stay authoritative on every L3/L4 step.
 */
object TaskPlanner {
    private val connectorRegex = Regex("\\s+(?:بعد|سپس|و بعد|و سپس|then|and then)\\s+", RegexOption.IGNORE_CASE)
    private val minutesRegex = Regex("(\\d+)\\s*(?:دقیقه|min(?:ute)?s?)", RegexOption.IGNORE_CASE)
    private val hoursRegex = Regex("(\\d+)\\s*(?:ساعت|h(?:ou)?rs?)", RegexOption.IGNORE_CASE)
    private val daysRegex = Regex("(\\d+)\\s*(?:روز|days?)", RegexOption.IGNORE_CASE)

    fun buildPlan(
        planId: String,
        userGoal: String,
        route: RouteDecision,
        l2AutoConfirm: Boolean,
        nowEpochMs: Long,
    ): TaskPlan {
        val locale = JarvisOrchestrator.detectLanguage(userGoal)
        val rawSegments = userGoal.split(connectorRegex)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf(userGoal.trim()) }

        var previousStepId: String? = null
        val steps = rawSegments.mapIndexed { index, segment ->
            val stepId = "$planId-s${index + 1}"
            val (actionId, title) = inferStepAction(segment, locale)
            val risk = JarvisOrchestrator.classifyRiskLevel(actionId)
            val requiresConfirmation = when (risk) {
                RiskLevel.L3, RiskLevel.L4 -> true
                RiskLevel.L2 -> !l2AutoConfirm
                RiskLevel.L0, RiskLevel.L1 -> false
            }
            val step = TaskStep(
                id = stepId,
                order = index + 1,
                title = title,
                actionId = actionId,
                riskLevel = risk,
                requiresConfirmation = requiresConfirmation,
                dependsOnStepId = previousStepId,
                arguments = mapOf("prompt" to segment),
                status = if (index == 0 && requiresConfirmation) {
                    TaskStepStatus.WAITING_APPROVAL
                } else {
                    TaskStepStatus.PENDING
                },
            )
            previousStepId = stepId
            step
        }

        return TaskPlan(
            id = planId,
            userGoal = userGoal.trim(),
            language = locale,
            route = route,
            steps = steps,
            createdAtEpochMs = nowEpochMs,
        )
    }

    fun inferStepAction(segment: String, locale: AppLocale): Pair<String, String> {
        val normalized = JarvisOrchestrator.normalizeDigits(segment).lowercase()
        return when {
            normalized.containsAny("پرداخت", "قبض", "payment", "pay ", "transfer", "حذف کامل", "delete all") ->
                "payment_action" to segment
            normalized.containsAny("منتشر", "زمان‌بندی", "پست", "publish", "schedule", "reel", "instagram", "اینستاگرام") &&
                normalized.containsAny("منتشر", "زمان", "publish", "schedule", "پست") ->
                "schedule_publish" to segment
            normalized.containsAny("یادآور", "یادآوری", "remind", "alarm") ->
                "create_reminder" to segment
            normalized.containsAny("یادت باشه", "حافظه", "remember", "save note") ->
                "save_memory" to segment
            normalized.containsAny("باز کن", "open ") ->
                "open_app" to segment
            normalized.containsAny("پیدا کن", "تحقیق", "جستجو", "مقایسه", "آخرین", "search", "find", "research", "compare", "latest") ->
                "read_research" to segment
            normalized.containsAny("خلاصه", "لیست", "summary", "summarize", "list") ->
                "summary_local" to segment
            else -> {
                val fallbackLabel = if (locale == AppLocale.PERSIAN) "پاسخ: $segment" else "Reply: $segment"
                "read_answer" to fallbackLabel
            }
        }
    }

    fun inferPrimaryIntent(plan: TaskPlan): IntentType {
        if (plan.steps.size > 1) return IntentType.MULTI_STEP
        return when (plan.steps.firstOrNull()?.actionId) {
            "schedule_publish" -> IntentType.PUBLISH
            "create_reminder" -> IntentType.REMINDER
            "save_memory" -> IntentType.MEMORY
            "open_app", "payment_action" -> IntentType.COMMAND
            "read_research" -> IntentType.RESEARCH
            else -> IntentType.CONVERSATION
        }
    }

    fun advanceStep(
        plan: TaskPlan,
        stepId: String,
        newStatus: TaskStepStatus,
        outputSummary: String? = null,
    ): TaskPlan {
        var found = false
        val updated = plan.steps.map { step ->
            when {
                step.id == stepId -> {
                    found = true
                    step.copy(status = newStatus, outputSummary = outputSummary ?: step.outputSummary)
                }
                found && step.dependsOnStepId == stepId && step.status == TaskStepStatus.PENDING -> {
                    if (newStatus == TaskStepStatus.VERIFIED && step.requiresConfirmation) {
                        step.copy(status = TaskStepStatus.WAITING_APPROVAL)
                    } else if (newStatus == TaskStepStatus.FAILED || newStatus == TaskStepStatus.BLOCKED || newStatus == TaskStepStatus.SKIPPED) {
                        step.copy(status = TaskStepStatus.SKIPPED, outputSummary = "Skipped due to upstream step status")
                    } else {
                        step
                    }
                }
                else -> step
            }
        }
        return plan.copy(steps = updated)
    }

    fun extractOffsetMinutes(segment: String, defaultMinutes: Int): Int {
        val normalized = JarvisOrchestrator.normalizeDigits(segment).lowercase()
        val parsed = when {
            normalized.containsAny("نیم ساعت", "half hour", "half an hour") -> 30
            normalized.containsAny("پس‌فردا", "پس فردا", "day after tomorrow") -> 2 * 24 * 60
            normalized.containsAny("فردا", "tomorrow") -> 24 * 60
            else -> {
                daysRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()?.times(24 * 60)
                    ?: hoursRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()?.times(60)
                    ?: minutesRegex.find(normalized)?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: defaultMinutes
            }
        }
        return parsed.coerceIn(5, 30 * 24 * 60)
    }

    fun extractPlatform(segment: String): PlatformType {
        val normalized = segment.lowercase()
        return when {
            normalized.containsAny("تیک‌تاک", "تیک تاک", "tiktok") -> PlatformType.TIKTOK
            normalized.containsAny("یوتیوب", "youtube", "shorts") -> PlatformType.YOUTUBE_SHORTS
            normalized.containsAny("لینکدین", "linkedin") -> PlatformType.LINKEDIN
            normalized.containsAny("توییتر", "اکس", "twitter") || Regex("\\bx\\b").containsMatchIn(normalized) ->
                PlatformType.X_TWITTER
            else -> PlatformType.INSTAGRAM
        }
    }

    private fun String.containsAny(vararg needles: String): Boolean = needles.any { this.contains(it) }
}
