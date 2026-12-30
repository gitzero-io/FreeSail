package app.freesail.tv

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import app.freesail.tv.data.CodeHit
import app.freesail.tv.data.repo.CatalogRepository
import app.freesail.tv.data.repo.CatalogSource
import app.freesail.tv.ui.EnterCodeScreen
import app.freesail.tv.ui.FreeSailTheme
import app.freesail.tv.ui.Sizing
import app.freesail.tv.util.t
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.lang.reflect.Proxy

/** Typing a Downloader code (decision 0025). */
@OptIn(ExperimentalTestApi::class)
class DownloaderCodeTest {
    @get:Rule val rule = createComposeRule()
    private lateinit var before: CatalogRepository
    private val opened = mutableListOf<String>()
    private val asked = mutableListOf<String>()

    @Before fun setUp() { Sizing.update(960, 540); before = Services.catalog }
    @After fun reset() {
        Services.catalog = before
        Sizing.update(InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration)
    }

    private fun type(code: String, vararg hits: CodeHit) {
        Services.catalog = CatalogRepository(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(CatalogSource::class.java)) { _, m, args ->
            check(m.name == "lookupCodes") { m.name }
            asked += args[0] as String
            hits.toList()
        } as CatalogSource)
        rule.setContent { FreeSailTheme { EnterCodeScreen { opened += it } } }
        val one = rule.onNodeWithText("1")
        one.requestFocus()
        one.performKeyInput { code.forEach { pressKey(Key(Key.Zero.nativeKeyCode + (it - '0'))) }; pressKey(Key.Enter) }
        rule.waitForIdle()
        assertEquals(listOf(code), asked)
    }

    @Test fun aDownloaderCodeOpensTheApp() {
        type("28544", CodeHit("app", "smarttube", "downloader", "SmartTube"))
        assertEquals(listOf("smarttube"), opened)
    }

    @Test fun aNumberThatIsBothAsksWhichApp() {
        type("28544", CodeHit("app", "a", "freesail", "Alpha"), CodeHit("app", "b", "downloader", "Beta"))
        assertEquals(emptyList<String>(), opened)
        rule.onNodeWithText(t(R.string.code_which)).assertIsDisplayed()
        rule.onNodeWithText("Alpha").assertIsFocused()
        rule.onNodeWithText("Alpha").performKeyInput { pressKey(Key.DirectionRight) }
        rule.waitForIdle()
        val second = rule.onNodeWithText(t(R.string.code_downloader, "Beta"))
        second.assertIsFocused()
        second.performKeyInput { pressKey(Key.Enter) }
        rule.waitForIdle()
        assertEquals(listOf("b"), opened)
    }

    @Test fun anUnknownCodeOpensNothing() {
        type("5038279")
        assertEquals(emptyList<String>(), opened)
        rule.onNodeWithText(t(R.string.code_not_found, "5038279")).assertIsDisplayed()
    }
}
