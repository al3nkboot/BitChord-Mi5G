package com.music.bitchord

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * LocaleStringsTest only sees :app's own resources. The library, search, player,
 * queue and lyrics screens read their words from sharedUi's Compose catalogue
 * instead, and a key missing there falls back to English mid-screen in the
 * Arabic app. Compare the two catalogues directly.
 */
class SharedUiLocaleStringsTest {

    companion object {
        private val projectRoot: File by lazy {
            val cwd = File(".").canonicalFile
            // :app's unit tests run with app/ as the working directory.
            if (File(cwd, "app/src/main/res").exists()) cwd else cwd.parentFile
        }

        private val composeResources: File by lazy {
            File(projectRoot, "sharedUi/src/commonMain/composeResources")
        }

        /** `%1$s`-style markers in a string, sorted, without regex escaping games. */
        private fun placeholders(text: String): List<String> {
            val out = mutableListOf<String>()
            var i = text.indexOf('%')
            while (i >= 0 && i < text.length - 1) {
                var j = i + 1
                while (j < text.length && (text[j].isDigit() || text[j] == '$')) j++
                if (j < text.length && (text[j] == 's' || text[j] == 'd')) {
                    out += text.substring(i, j + 1)
                }
                i = text.indexOf('%', j)
            }
            return out.sorted()
        }

        private fun parse(file: File): Document =
            DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)

        /** name → text, for the keys that are meant to be translated. */
        private fun entries(locale: String): Map<String, String> {
            val doc = parse(File(composeResources, "$locale/strings.xml"))
            val nodes = doc.getElementsByTagName("string")
            val out = LinkedHashMap<String, String>()
            for (i in 0 until nodes.length) {
                val element = nodes.item(i) as Element
                if (element.getAttribute("translatable") == "false") continue
                out[element.getAttribute("name")] = element.textContent ?: ""
            }
            return out
        }

        /** name → items, for `<string-array>` resources. */
        private fun stringArrays(locale: String): Map<String, List<String>> {
            val doc = parse(File(composeResources, "$locale/strings.xml"))
            val nodes = doc.getElementsByTagName("string-array")
            val out = LinkedHashMap<String, List<String>>()
            for (i in 0 until nodes.length) {
                val array = nodes.item(i) as Element
                val items = array.getElementsByTagName("item")
                out[array.getAttribute("name")] = (0 until items.length).map { index ->
                    (items.item(index) as Element).textContent ?: ""
                }
            }
            return out
        }

        private val english: Map<String, String> by lazy { entries("values") }
        private val arabic: Map<String, String> by lazy { entries("values-ar") }
    }

    @Test
    fun arabicTranslatesEverySharedKey() {
        val missing = english.keys - arabic.keys
        assertTrue("sharedUi keys with no Arabic: $missing", missing.isEmpty())
        val blank = arabic.filterValues { it.isBlank() }.keys
        assertTrue("sharedUi keys with empty Arabic text: $blank", blank.isEmpty())
    }

    @Test
    fun arabicKeepsTheSamePlaceholders() {
        val mismatched = english.keys.filter { key ->
            placeholders(english.getValue(key)) != placeholders(arabic[key].orEmpty())
        }
        assertEquals("sharedUi keys whose Arabic drops or adds a placeholder", emptyList<String>(), mismatched)
    }

    @Test
    fun arabicKeepsEveryStringArray() {
        val englishArrays = stringArrays("values")
        val arabicArrays = stringArrays("values-ar")
        val missing = englishArrays.keys - arabicArrays.keys
        assertTrue("sharedUi string-arrays with no Arabic: $missing", missing.isEmpty())
        for ((name, englishItems) in englishArrays) {
            val arabicItems = arabicArrays[name].orEmpty()
            assertEquals("Arabic $name item count", englishItems.size, arabicItems.size)
            val blank = arabicItems.withIndex().filter { it.value.isBlank() }.map { it.index }
            assertTrue("Arabic $name has blank items at $blank", blank.isEmpty())
        }
    }
}
