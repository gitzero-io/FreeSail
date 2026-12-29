package app.freesail.tv

import app.freesail.tv.util.BrowseSort
import app.freesail.tv.util.Category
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
    private val sql = File("../../backend/supabase/migrations").listFiles()!!
        .filter { it.name.endsWith(".sql") }.sortedBy { it.name }.map { it.readText() }
        .last { Regex("create (or replace )?function public\\.search_apps\\(").containsMatchIn(it) }

    @Test fun everyCategoryIsOneTheServerKnows() {
        // The groups of private.categories (decision 0023), in the order they are listed.
        val rows = sql.substringAfter("insert into private.categories (key, grp, position) values").substringBefore(";")
        val server = Regex("\\('[a-z_]+', '([a-z_]+)', \\d+\\)").findAll(rows).map { it.groupValues[1] }.toSet()
        assertEquals(server, Category.entries.map { it.key }.toSet())
    }

    @Test fun everySortIsOneTheServerKnows() {
        val list = Regex("sort not in \\(([^)]*)\\)").find(sql)!!.groupValues[1]
        val server = Regex("'([a-z]+)'").findAll(list).map { it.groupValues[1] }.toSet()
        assertTrue(server.containsAll(BrowseSort.entries.map { it.key }))
    }
}
