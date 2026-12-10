package app.freesail.tv

import app.freesail.tv.util.Category
import app.freesail.tv.util.byCategory
import app.freesail.tv.util.categoriesOf
import org.junit.Assert.assertEquals
import org.junit.Test

class CategoriesTest {
    @Test fun seedTagsLandWhereExpected() {
        assertEquals(listOf(Category.Video, Category.Music), categoriesOf(listOf("media", "video", "music")))
        assertEquals(listOf(Category.Games), categoriesOf(listOf("games", "remote-play")))
        assertEquals(listOf(Category.Browsers, Category.Tools), categoriesOf(listOf("browser", "tools")))
        assertEquals(listOf(Category.Games), categoriesOf(listOf("games", "emulator")))
    }

    @Test fun postingTagsMatchWhateverTheirCaseOrSpacing() {
        assertEquals(listOf(Category.LiveTv), categoriesOf(listOf("Live TV")))
        assertEquals(listOf(Category.LiveTv), categoriesOf(listOf("live-tv")))
        assertEquals(listOf(Category.Games), categoriesOf(listOf("Emulators")))
        assertEquals(listOf(Category.Launchers), categoriesOf(listOf("Launchers")))
    }

    @Test fun unknownTagsGiveNoCategory() {
        assertEquals(emptyList<Category>(), categoriesOf(listOf("ad-free", "")))
    }

    @Test fun emptyCategoriesAreLeftOutAndOrderIsFixed() {
        val apps = listOf("A" to listOf("music"), "B" to listOf("games"), "C" to listOf("video", "music"))
        val g = byCategory(apps) { it.second }
        assertEquals(listOf(Category.Video, Category.Music, Category.Games), g.map { it.first })
        assertEquals(listOf("A", "C"), g[1].second.map { it.first })
    }
}
