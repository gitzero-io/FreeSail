package app.freesail.tv

import app.freesail.tv.data.RatingCount
import app.freesail.tv.util.breakdownAfter
import app.freesail.tv.util.githubProject
import app.freesail.tv.util.plainNotes
import app.freesail.tv.util.releaseApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseNotesTest {
    @Test fun findsTheReleaseOfAGithubFile() {
        val apk = "https://github.com/some-one/An.App/releases/download/v1.2%2B3/app.apk"
        assertEquals("https://api.github.com/repos/some-one/An.App/releases/tags/v1.2+3", releaseApi(apk).toString())
        assertEquals("github.com/some-one/An.App", githubProject(apk))
        for (other in listOf(null, "", "https://example.org/a/b/releases/download/v1/app.apk", "https://github.com/a/b/releases/latest/download/app.apk", "https://github.com/a/b/raw/main/app.apk")) {
            assertNull(other, releaseApi(other))
            assertNull(other, githubProject(other))
        }
    }

    @Test fun keepsTheWordsOfTheNotes() {
        val md = """
            <!-- made by a bot -->
            ## What's Changed
            ![shot](https://x.org/a.png)
            * **Faster** start by @sam in https://github.com/a/b/pull/12
            - Fixed `play_pause` ([#13](https://x.org/13))
            <br>
            | a | b |
            |---|---|

            ---


            Thanks &amp; enjoy
            **Full Changelog**: https://github.com/a/b/compare/v1...v2
        """.trimIndent()
        assertEquals("What's Changed\n• Faster start by @sam\n• Fixed play_pause (#13)\n| a | b |\n\nThanks & enjoy", plainNotes(md))
        assertEquals("", plainNotes("**Full Changelog**: https://github.com/a/b/compare/v1...v2"))
        assertEquals(4001, plainNotes("a".repeat(9000)).length)
    }

    @Test fun ownStarsMoveTheBreakdown() {
        val was = listOf(RatingCount(5, 2), RatingCount(2, 1))
        assertEquals(listOf(RatingCount(5, 2), RatingCount(4, 1), RatingCount(2, 1)), breakdownAfter(was, null, 4))
        assertEquals(listOf(RatingCount(5, 3)), breakdownAfter(was, 2, 5))
        assertEquals(listOf(RatingCount(5, 2)), breakdownAfter(was, 2, null))
    }
}
