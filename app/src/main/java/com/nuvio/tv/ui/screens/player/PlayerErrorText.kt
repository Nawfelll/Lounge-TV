package com.nuvio.tv.ui.screens.player

private val technicalCode = Regex("""\bERROR_CODE_\w+""")

/**
 * What to say in words, null for the general sentence, then the technical part to show small.
 * Recovery keeps working on the full message: only the display changes.
 */
internal fun splitPlayerError(message: String): Pair<String?, String> {
    if (!message.startsWith("HTTP ") && !technicalCode.containsMatchIn(message)) return message to ""
    val hint = message.substringAfter("\n\n", "").trim().takeUnless { it.isBlank() || technicalCode.containsMatchIn(it) }
    return hint to message.substringBefore("\n\n").trim()
}
