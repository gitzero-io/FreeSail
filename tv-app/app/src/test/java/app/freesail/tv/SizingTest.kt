package app.freesail.tv

import app.freesail.tv.ui.CardShape
import app.freesail.tv.ui.FocusBorder
import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.FsSpacingTokens
import app.freesail.tv.ui.FsType
import app.freesail.tv.ui.Hairline
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.fs
import app.freesail.tv.ui.px
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The sizing scale (roadmap PR 13, docs/decisions/0007-sizing.md). */
class SizingTest {
    @After fun reset() = Sizing.update(960, 540)

    @Test fun standardTvsKeepTheOldScale() {
        assertEquals(0.75f, Sizing.scaleFor(960, 540), 0f) // exactly as before
        assertEquals(0.75f, Sizing.STANDARD, 0f)
    }

    @Test fun scaleFollowsTheScreen() {
        assertEquals(1.0f, Sizing.scaleFor(1280, 720), 0f)
        assertEquals(1.5f, Sizing.scaleFor(1920, 1080), 0f)
        // A wider or taller screen: the design fits, with extra margin.
        assertEquals(0.75f, Sizing.scaleFor(1280, 540), 0f)
        assertEquals(0.75f, Sizing.scaleFor(960, 900), 0f)
        // Limits, and an unknown size.
        assertEquals(1.6f, Sizing.scaleFor(3840, 2160), 0f)
        assertEquals(0.6f, Sizing.scaleFor(640, 360), 0f)
        assertEquals(0.75f, Sizing.scaleFor(0, 0), 0f)
    }

    @Test fun sizesUseTheCurrentScale() {
        Sizing.update(960, 540)
        assertEquals(15.dp, 20.px)
        assertEquals(15.sp, 20.fs)
        assertEquals(1.dp, Hairline)
        assertEquals(2.dp, FocusBorder)
        Sizing.update(1280, 720)
        assertEquals(20.dp, 20.px)
        assertEquals(20.sp, 20.fs)
        assertEquals(1.dp * (4f / 3), Hairline)
    }

    /**
     * The ordering problem from the roadmap: a size kept in a top-level or object
     * `val` is worked out once, when the class loads. These are read here after
     * the scale changes, so they must be getters.
     */
    @Test fun sharedSizesAreNotFixedAtClassLoad() {
        Sizing.update(960, 540)
        val density = Density(1f)
        val small = CardShape.topStart.toPx(Size(1000f, 1000f), density)
        assertEquals(34f * 0.75f, FsType.Title.fontSize.value, 0.001f)
        Sizing.update(1280, 720)
        assertEquals(24f, CardShape.topStart.toPx(Size(1000f, 1000f), density), 0.001f)
        assertEquals(18f, small, 0.001f)
        assertEquals(34f, FsType.Title.fontSize.value, 0.001f)
        assertEquals(17f * 1.5f, FsType.Body.lineHeight.value, 0.001f)
    }

    /** One unit: no raw dp/sp sizes in the UI code, and no sizes kept in a `val` at the top of a file or object. */
    @Test fun noRawDpOrFixedSizes() {
        val src = File("src/main/java/app/freesail/tv")
        assertTrue("run from the app module", src.isDirectory)
        val problems = src.walk().filter { it.extension == "kt" }.flatMap { f ->
            val lines = f.readLines()
            val fixed = fixedSizeLines(lines).map { i -> "${f.name}:${i + 1}: size kept in a val: ${lines[i].trim()}" }
            val rawUnits = if (f.name == "Theme.kt") emptyList() else rawUnitViolations(f.name, lines)
            fixed + rawUnits
        }.toList()
        assertEquals("", problems.joinToString("\n"))
    }

    @Test fun rawUnitCheckCatchesRawDpAndSp() {
        val lines = """
            import androidx.compose.ui.unit.dp
            import androidx.compose.ui.unit.sp
            val a = 12.dp
            val b = (x * 0.5f).dp
            val c = 14.sp
            val d = (size.value * 0.45f).sp
            val okPx = 20.px
            val okFs = 16.fs
            val okToSp = with(density) { (size * 0.45f).toSp() }
        """.trimIndent().lines()
        assertEquals(
            listOf(
                "Sample.kt:1: raw dp: import androidx.compose.ui.unit.dp",
                "Sample.kt:2: raw sp: import androidx.compose.ui.unit.sp",
                "Sample.kt:3: raw dp: val a = 12.dp",
                "Sample.kt:4: raw dp: val b = (x * 0.5f).dp",
                "Sample.kt:5: raw sp: val c = 14.sp",
                "Sample.kt:6: raw sp: val d = (size.value * 0.45f).sp",
            ),
            rawUnitViolations("Sample.kt", lines),
        )
    }

    private fun rawUnitViolations(fileName: String, lines: List<String>): List<String> {
        val rawDp = Regex("""[\w)]\s*\.dp\b|import androidx\.compose\.ui\.unit\.dp\b""")
        val rawSp = Regex("""[\w)]\s*\.sp\b|import androidx\.compose\.ui\.unit\.sp\b""")
        return lines.withIndex().flatMap { (i, line) ->
            buildList {
                if (rawDp.containsMatchIn(line)) add("$fileName:${i + 1}: raw dp: ${line.trim()}")
                if (rawSp.containsMatchIn(line)) add("$fileName:${i + 1}: raw sp: ${line.trim()}")
            }
        }
    }

    /** 10-foot readability floor: no UI text literal below 16 design px (12sp at Sizing.STANDARD = 0.75f). */
    @Test fun noTextBelow12spFloor() {
        val uiDir = File("src/main/java/app/freesail/tv/ui")
        assertTrue("run from the app module", uiDir.isDirectory)
        val problems = uiDir.walk().filter { it.extension == "kt" }.flatMap { f ->
            val lines = f.readLines()
            subFloorTextLines(lines).map { i ->
                "${f.name}:${i + 1}: text below ${FsType.MIN_SIZE_PX}px (12sp floor): ${lines[i].trim()}"
            }
        }.toList()
        assertEquals("", problems.joinToString("\n"))
    }

    @Test fun subFloorTextCheckCatchesViolations() {
        val lines = """
            Text("ok", style = inter(16, 600))
            Text("ok", style = grotesk(24))
            Text("ok", style = FsType.Small)
            fun Btn(sizePx: Int = 16) {}
            Text("bad", style = inter(15, 600))
            Text("bad", style = grotesk(14))
            Btn(sizePx = 13)
            fun Compact(sizePx: Int = if (compact) 14 else 16) {}
            val bad = 12.fs
            // inter(11) in comment is ignored
        """.trimIndent().lines()
        assertEquals(listOf(4, 5, 6, 7, 8), subFloorTextLines(lines))
    }

    @Test fun fixedSizeCheckSeesObjectsNotFunctions() {
        val lines = """
            val Shape = RoundedCornerShape(22.px)
            val Ok get() = RoundedCornerShape(22.px)
            object Tokens {
                val Pad = 20.px
                val Fine get() = 20.px
            }
            @Composable
            fun Thing() {
                val local = 20.px
            }
            class Holder {
                val kept = inter(15)
            }
        """.trimIndent().lines()
        assertEquals(listOf(0, 3, 11), fixedSizeLines(lines))
    }

    @Test fun overscanSpacingMeetsTvSafeAreas() {
        Sizing.update(960, 540)
        val tokens = FsSpacingTokens()
        assertEquals(48.dp, FsSpacing.ScreenHorizontal)
        assertEquals(27.dp, FsSpacing.ScreenTop)
        assertEquals(27.dp, FsSpacing.ScreenBottom)
        assertEquals(48.dp, tokens.screenHorizontal)
        assertEquals(27.dp, tokens.screenTop)
        assertEquals(27.dp, tokens.screenBottom)

        Sizing.update(1280, 720)
        assertEquals(64.dp, FsSpacing.ScreenHorizontal)
        assertEquals(36.dp, FsSpacing.ScreenTop)
        assertEquals(36.dp, FsSpacing.ScreenBottom)
    }

    /** Every UI Text(...) call that caps lines with maxLines must also specify TextOverflow. */
    @Test fun maxLinesAlwaysSetsTextOverflow() {
        val uiDir = File("src/main/java/app/freesail/tv/ui")
        assertTrue("run from the app module", uiDir.isDirectory)
        val problems = uiDir.walk().filter { it.extension == "kt" }.flatMap { f ->
            bareMaxLinesCallLines(f.readText()).map { line -> "${f.name}:$line: maxLines without TextOverflow" }
        }.toList()
        assertEquals("", problems.joinToString("\n"))
    }

    @Test fun bareMaxLinesCheckCatchesMissingOverflow() {
        val sample = """
            @Composable
            fun Demo() {
                Text("ok", maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("bad", style = inter(14), maxLines = 2)
                Text(
                    text = t(R.string.app_name),
                    maxLines = 1,
                )
                Text(
                    text = t(R.string.app_name),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        """.trimIndent()
        assertEquals(listOf(4, 5), bareMaxLinesCallLines(sample))
    }

    /** Text-bearing containers must use minimum heights so text expands cleanly at 1.3x font scale. */
    @Test fun textContainersUseMinimumHeight() {
        val src = File("src/main/java/app/freesail/tv")
        assertTrue("run from the app module", src.isDirectory)
        val problems = mutableListOf<String>()

        fun checkContainer(relPath: String, fnSignature: String, required: List<String>, forbidden: List<String>) {
            val file = File(src, relPath)
            assertTrue("missing $relPath", file.isFile)
            val body = extractFunctionBody(file.readText(), fnSignature)
            assertTrue("missing $fnSignature in $relPath", body != null)
            for (token in required) {
                if (token !in body!!) problems += "$relPath ($fnSignature): missing $token"
            }
            for (token in forbidden) {
                if (token in body!!) problems += "$relPath ($fnSignature): forbidden fixed size $token"
            }
        }

        checkContainer("ui/Components.kt", "fun TopBar(", listOf(".heightIn(min = 60.px)"), listOf(".height(60.px)"))
        checkContainer("ui/AppScreen.kt", "fun Hero(", listOf(".heightIn(min = 324.px)"), listOf(".height(324.px)"))
        checkContainer(
            "ui/HomeScreens.kt",
            "fun HomeCategoryCard(",
            listOf(".heightIn(min = 112.px)", ".fillMaxWidth()"),
            listOf(".height(112.px)", "fillMaxSize()"),
        )
        checkContainer("ui/SearchScreen.kt", "fun SearchField(", listOf(".heightIn(min = 56.px)"), listOf(".height(56.px)"))
        checkContainer("ui/Screens.kt", "fun EnterCodeScreen(", listOf(".heightIn(min = 62.px)"), listOf(".size(104.px, 62.px)"))

        val mainActivity = File(src, "MainActivity.kt").readText()
        if ("FsSpacing.ScreenTop + 60.px" in mainActivity) {
            problems += "MainActivity.kt: hardcoded 60.px TopBar offset"
        }

        assertEquals("", problems.joinToString("\n"))
    }

    /**
     * 1-based line numbers of `Text(...)` calls that set `maxLines` without mentioning `TextOverflow`.
     */
    private fun bareMaxLinesCallLines(source: String): List<Int> {
        val textCall = Regex("""\bText\s*\(""")
        val maxLinesProp = Regex("""\bmaxLines\s*=""")
        val results = mutableListOf<Int>()
        for (match in textCall.findAll(source)) {
            val openIdx = source.indexOf('(', match.range.first)
            if (openIdx < 0) continue
            val closeIdx = findMatchingDelimiter(source, openIdx, '(', ')') ?: continue
            val args = source.substring(openIdx + 1, closeIdx)
            if (maxLinesProp.containsMatchIn(args) && "TextOverflow" !in args) {
                val lineNumber = source.substring(0, match.range.first).count { it == '\n' } + 1
                results += lineNumber
            }
        }
        return results
    }

    private fun extractFunctionBody(source: String, fnSignature: String): String? {
        val start = source.indexOf(fnSignature)
        if (start < 0) return null
        val paramsOpen = source.indexOf('(', start)
        if (paramsOpen < 0) return null
        val paramsClose = findMatchingDelimiter(source, paramsOpen, '(', ')') ?: return null
        val bodyOpen = source.indexOf('{', paramsClose)
        if (bodyOpen < 0) return null
        val bodyClose = findMatchingDelimiter(source, bodyOpen, '{', '}') ?: return null
        return source.substring(bodyOpen, bodyClose + 1)
    }

    private fun findMatchingDelimiter(source: String, openIndex: Int, open: Char, close: Char): Int? {
        var depth = 0
        var i = openIndex
        var inString = false
        var inLineComment = false
        var inBlockComment = false
        while (i < source.length) {
            val c = source[i]
            val next = source.getOrNull(i + 1)
            when {
                inLineComment -> if (c == '\n') inLineComment = false
                inBlockComment -> if (c == '*' && next == '/') { inBlockComment = false; i++ }
                inString -> if (c == '\\') i++ else if (c == '"') inString = false
                c == '/' && next == '/' -> { inLineComment = true; i++ }
                c == '/' && next == '*' -> { inBlockComment = true; i++ }
                c == '"' -> inString = true
                c == open -> depth++
                c == close -> {
                    depth--
                    if (depth == 0) return i
                }
            }
            i++
        }
        return null
    }

    /**
     * Indexes of lines that keep a size in a `val` worked out once: at the top of a
     * file, or directly in an object or class body. Locals inside functions are fine.
     */
    private fun fixedSizeLines(lines: List<String>): List<Int> {
        val sized = Regex("""^(\s*)(private |internal )?val \w+(\s*:\s*[\w.]+)?\s*=\s*.*(\.px\b|\.fs\b|grotesk\(|inter\(|FsType\.)""")
        val typeStart = Regex("""^(private |internal )?(data |enum )?(object|class) """)
        var inType = false
        return lines.withIndex().filter { (_, line) ->
            if (!line.startsWith(" ") && line.isNotBlank()) {
                if (typeStart.containsMatchIn(line)) inType = true
                else if (line.startsWith("}")) Unit
                else if (!line.startsWith("@") && !line.startsWith("//") && !line.startsWith("/*") && !line.startsWith(" *")) inType = false
            }
            val m = sized.find(line) ?: return@filter false
            val indent = m.groupValues[1].length
            indent == 0 || (indent == 4 && inType)
        }.map { it.index }
    }

    /**
     * Indexes of lines that pass an integer literal below [FsType.MIN_SIZE_PX] (16 design px)
     * to `inter()`, `grotesk()`, `sizePx` / `textSizePx`, or `.fs`.
     */
    private fun subFloorTextLines(lines: List<String>): List<Int> {
        val fnCall = Regex("""\b(?:inter|grotesk)\s*\(\s*(\d+)\b""")
        val fsLiteral = Regex("""\b(\d+)\.fs\b""")
        val sizePxAssign = Regex("""\b(?:textSizePx|sizePx)\s*(?::\s*Int\s*)?=\s*((?:\([^)\n]*\)|[^\n,)])+)""")
        val intLiteral = Regex("""\b(\d+)\b""")
        return lines.withIndex().filter { (_, rawLine) ->
            val line = rawLine.substringBefore("//")
            val badFn = fnCall.findAll(line).any { it.groupValues[1].toInt() < FsType.MIN_SIZE_PX }
            val badFs = fsLiteral.findAll(line).any { it.groupValues[1].toInt() < FsType.MIN_SIZE_PX }
            val badSizePx = sizePxAssign.findAll(line).any { m ->
                intLiteral.findAll(m.groupValues[1]).any { it.groupValues[1].toInt() < FsType.MIN_SIZE_PX }
            }
            badFn || badFs || badSizePx
        }.map { it.index }
    }
}
