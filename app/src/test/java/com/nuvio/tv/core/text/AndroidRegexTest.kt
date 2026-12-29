package com.nuvio.tv.core.text

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Java accepts a bare closing brace in a pattern, Android refuses it and the app crashes on first use. */
class AndroidRegexTest {
    private val raw = Regex("(?:Regex|Pattern\\.compile)\\(\\s*\"\"\"(.*?)\"\"\"", RegexOption.DOT_MATCHES_ALL)
    private val plain = Regex("(?:Regex|Pattern\\.compile)\\(\\s*\"(?!\"\")((?:[^\"\\\\\\n]|\\\\.)*)\"")

    @Test
    fun `no pattern has a brace that only a computer accepts`() {
        val sources = listOf("src/main", "src/full").flatMap { File(it).walkTopDown().filter { f -> f.extension == "kt" }.toList() }
        assertTrue(sources.size > 100)
        val refused = sources.flatMap { file ->
            val text = file.readText()
            val patterns = raw.findAll(text).map { it.groupValues[1] } +
                plain.findAll(text).map { it.groupValues[1].replace("\\\\", "\\") }
            patterns.filter(::hasBareClosingBrace).map { "${file.name}: $it" }.toList()
        }
        assertEquals(emptyList<String>(), refused)
    }

    @Test
    fun `the check knows the pattern that crashed`() {
        assertTrue(hasBareClosingBrace("""\[[^\]]*]|\{[^}]*}"""))
        listOf("""\{[^}]*\}""", """\d{2,4}""", """\p{Mn}+""", """[{}]""", "a\${x}b").forEach { assertEquals(it, false, hasBareClosingBrace(it)) }
    }

    private fun hasBareClosingBrace(pattern: String): Boolean {
        val rest = pattern
            .replace(Regex("\\$\\{[^}]*\\}"), "")
            .replace(Regex("\\\\[pPx]\\{[^}]*\\}"), "")
            .replace(Regex("\\\\."), "")
            .replace(Regex("\\[\\^?\\]?[^\\]]*\\]"), "")
            .replace(Regex("\\{\\d+(,\\d*)?\\}"), "")
        return '}' in rest
    }
}
