package app.freesail.tv

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Every language has every string, with the same %1$s-style slots as English. */
class TranslationsTest {
    private fun strings(dir: String): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File("src/main/res/$dir/strings.xml"))
        val nodes = doc.documentElement.childNodes
        return (0 until nodes.length).mapNotNull { nodes.item(it) as? org.w3c.dom.Element }
            .filter { it.getAttribute("translatable") != "false" }
            .associate { it.getAttribute("name") to it.textContent }
    }

    private fun slots(s: String) = Regex("%\\d\\$[sd]").findAll(s).map { it.value }.toSortedSet()

    @Test fun everyLanguageIsComplete() {
        val english = strings("values")
        for ((tag, _) in app.freesail.tv.util.Lang.CHOICES.drop(1)) {
            val other = strings("values-$tag")
            assertEquals("values-$tag", english.keys, other.keys)
            assertEquals(tag, other["lang_tag"])
            english.forEach { (key, text) -> assertEquals("values-$tag $key", slots(text), slots(other.getValue(key))) }
        }
    }
}
