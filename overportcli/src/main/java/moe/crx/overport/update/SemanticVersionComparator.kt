package moe.crx.overport.update

object SemanticVersionComparator {
    private val VERSION_CLEANER = Regex("^[vV]+")

    fun normalize(raw: String): String {
        return raw.trim().replace(VERSION_CLEANER, "")
    }

    fun compare(leftRaw: String, rightRaw: String): Int {
        val left = parse(leftRaw)
        val right = parse(rightRaw)
        val maxParts = maxOf(left.numbers.size, right.numbers.size)
        for (index in 0 until maxParts) {
            val l = left.numbers.getOrElse(index) { 0 }
            val r = right.numbers.getOrElse(index) { 0 }
            if (l != r) {
                return l.compareTo(r)
            }
        }
        return when {
            left.prerelease == null && right.prerelease == null -> 0
            left.prerelease == null -> 1
            right.prerelease == null -> -1
            else -> left.prerelease.compareTo(right.prerelease, ignoreCase = true)
        }
    }

    fun isNewer(candidate: String, current: String): Boolean {
        return compare(candidate, current) > 0
    }

    private data class ParsedVersion(
        val numbers: List<Int>,
        val prerelease: String?,
    )

    private fun parse(raw: String): ParsedVersion {
        val normalized = normalize(raw)
        val mainPart = normalized.substringBefore('-').substringBefore('+')
        val prereleasePart = if (normalized.contains('-')) {
            normalized.substringAfter('-').substringBefore('+').ifBlank { null }
        } else {
            null
        }
        val numbers = mainPart
            .split('.')
            .mapNotNull { segment -> segment.takeWhile { it.isDigit() }.toIntOrNull() }
            .ifEmpty { listOf(0) }
        return ParsedVersion(numbers, prereleasePart)
    }
}
