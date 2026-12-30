package app.freesail.tv

import app.freesail.tv.util.AppFilter
import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.Category
import app.freesail.tv.util.Kind
import app.freesail.tv.util.byCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The server decides which apps are in a category (search_apps; tested in
 * backend/supabase/tests/categories_test.sql). The TV only names the category, and
 * the server refuses a name it doesn't know, so the names must match.
 */
class CategoriesTest {
    private fun latest(what: String) = File("../../backend/supabase/migrations").listFiles()!!
        .filter { it.name.endsWith(".sql") }.sortedBy { it.name }.map { it.readText() }
        .last { Regex(what).containsMatchIn(it) }
    private val sql = latest("create (or replace )?function public\\.search_apps\\(")

    @Test fun everyCategoryIsOneTheServerKnows() {
        val rows = latest("insert into private\\.categories").substringAfter("insert into private.categories (key, grp, position) values").substringBefore(";")
        val server = Regex("\\('([a-z_]+)', '([a-z_]+)', \\d+\\)").findAll(rows).map { it.groupValues[1] to it.groupValues[2] }.toSet()
        assertEquals(server.map { it.second }.toSet(), Category.entries.map { it.key }.toSet())
        // Every category of a group with more than one has its own chip.
        assertEquals(server.filter { (key, group) -> key != group }.toSet(), Kind.entries.map { it.key to it.group.key }.toSet())
    }

    @Test fun everyFilterIsOneTheServerKnows() {
        val list = Regex("p_only, '\\{\\}'\\) <@ array\\[([^]]*)]").find(sql)!!.groupValues[1]
        // "every" is the website's: phone-only apps too. It isn't one of the TV's filters.
        assertEquals(Regex("'([a-z]+)'").findAll(list).map { it.groupValues[1] }.toList() - "every", AppFilter.entries.map { it.key })
    }

    @Test fun anAppCountsInItsGroup() {
        val groups = byCategory(listOf("servers", "games", "players", null, "something new")) { it }
        assertEquals(listOf(Category.Video to listOf("servers", "players"), Category.Games to listOf("games")), groups)
    }

    @Test fun everySortIsOneTheServerKnows() {
        val list = Regex("sort not in \\(([^)]*)\\)").find(sql)!!.groupValues[1]
        val server = Regex("'([a-z]+)'").findAll(list).map { it.groupValues[1] }.toSet()
        assertTrue(server.containsAll(BrowseSort.entries.map { it.key }))
    }
}
