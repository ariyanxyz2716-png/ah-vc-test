package com.ah.vcam.core

/** Small in-memory log. URLs and content URIs are removed before storing. */
object AppLog {
    private const val LIMIT = 100
    private val lines = ArrayDeque<String>()
    private val sensitive = Regex("""\b(?:https?|content|file)://\S+""")

    fun redact(text: String): String = text.replace(sensitive, "[redacted]")

    @Synchronized fun add(message: String) {
        lines.addLast(redact(message))
        while (lines.size > LIMIT) lines.removeFirst()
    }

    @Synchronized fun dump(): String = lines.joinToString("\n")
    @Synchronized fun clear() = lines.clear()
}
