package com.example.core

/**
 * Blocks sensitive credentials and financial data from being persisted in user memory.
 */
object SecretGuard {
    private val patterns = listOf(
        Regex("""\b(password|mot\s+de\s+passe|mdp|pwd)\s*[:=]\s*\S+""", RegexOption.IGNORE_CASE),
        Regex("""\bAIza[0-9A-Za-z\-_]{20,}\b"""),
        Regex("""\bsk-[0-9A-Za-z\-_]{16,}\b"""),
        Regex("""\b(?:\d[ -]*?){13,16}\b"""),
        Regex("""\b[A-Z]{2}\d{2}[A-Z0-9]{11,30}\b""")
    )

    fun hasSecret(text: String): Boolean {
        if (text.isBlank()) return false
        return patterns.any { it.containsMatchIn(text) }
    }
}
