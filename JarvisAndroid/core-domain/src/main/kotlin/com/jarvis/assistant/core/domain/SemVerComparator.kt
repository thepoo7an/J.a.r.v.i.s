package com.jarvis.assistant.core.domain

/**
 * Minimal semantic-version comparison for release tags like `v0.3.0` or `v0.1.0-phase0`.
 * Pre-release suffixes (after `-`) and build metadata (after `+`) are dropped, so
 * `v0.1.0-phase0` compares equal to `0.1.0`. Missing segments count as zero.
 * Pure Kotlin, unit-tested.
 */
object SemVerComparator {

    fun parse(version: String): List<Int> =
        version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore('+')
            .split('-')
            .first()
            .split('.')
            .map { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** Negative if [a] < [b], zero if equal, positive if [a] > [b]. */
    fun compare(a: String, b: String): Int {
        val pa = parse(a)
        val pb = parse(b)
        val length = maxOf(pa.size, pb.size)
        for (i in 0 until length) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x - y
        }
        return 0
    }

    fun isNewer(candidate: String, current: String): Boolean = compare(candidate, current) > 0
}
