package app.freesail.tv

import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.FsMotion as UiFsMotion
import app.freesail.tv.ui.theme.SystemMotion
import app.freesail.tv.ui.FsSpacing
import app.freesail.tv.ui.FsSpacingTokens
import app.freesail.tv.ui.FsType
import app.freesail.tv.ui.FsTypography
import app.freesail.tv.ui.Sizing
import app.freesail.tv.ui.Tab
import app.freesail.tv.ui.isReportHue
import app.freesail.tv.ui.m3ColorScheme
import app.freesail.tv.ui.m3Shapes
import app.freesail.tv.ui.m3Typography
import app.freesail.tv.ui.px
import app.freesail.tv.ui.tvColorScheme
import app.freesail.tv.ui.tvShapes
import app.freesail.tv.ui.tvTypography
import app.freesail.tv.ui.components.ButtonKind
import app.freesail.tv.ui.components.SHIMMER_BAND
import app.freesail.tv.ui.components.shimmerStart
import app.freesail.tv.ui.theme.REVEAL_END_MS
import app.freesail.tv.ui.theme.revealFraction
import app.freesail.tv.ui.components.buttonStyle
import app.freesail.tv.ui.theme.FsMotion
import app.freesail.tv.ui.theme.FsRadius
import app.freesail.tv.ui.theme.FsRoles
import app.freesail.tv.ui.theme.FsSpace
import app.freesail.tv.ui.theme.FsTypeScale
import app.freesail.tv.ui.theme.PressAction
import app.freesail.tv.ui.theme.PressTracker
import app.freesail.tv.ui.tileColors
import app.freesail.tv.ui.toneColor
import app.freesail.tv.ui.toneIcon
import app.freesail.tv.util.Tone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Design tokens, motion and press handling (roadmap PR 14). */
class DesignTokensTest {
    @After fun reset() = Sizing.update(960, 540)

    // ------------------------------------------------------------ tokens

    @Test fun scalesAreThePlansValues() {
        assertEquals(listOf(4, 8, 12, 16, 20, 24, 32, 48), FsSpace.scalePx)
        assertEquals(listOf(12, 16, 22, 28), FsRadius.scalePx)
        // A focused card grows from the card corner to the large one.
        assertEquals(FsRadius.LARGE, FsRadius.CARD + FsRadius.FOCUS_GROWTH)
    }

    @Test fun spacingFollowsTheSizingScale() {
        Sizing.update(960, 540)
        assertEquals(12.dp, FsSpace.md)
        Sizing.update(1280, 720)
        assertEquals(16.dp, FsSpace.md)
        assertEquals(48.dp, FsSpace.xxxl)
    }

    @Test fun focusSafePaddingIsWideEnoughForGlowAndScales() {
        val tokens = FsSpacingTokens()
        Sizing.update(960, 540)
        assertEquals(15.dp, FsSpacing.FocusSafePadding)
        assertEquals(FsSpacing.FocusSafePadding, tokens.focusSafePadding)
        Sizing.update(1280, 720)
        assertEquals(20.dp, FsSpacing.FocusSafePadding)
        assertEquals(FsSpacing.FocusSafePadding, tokens.focusSafePadding)
        Sizing.update(1920, 1080)
        assertEquals(30.dp, FsSpacing.FocusSafePadding)
        assertEquals(FsSpacing.FocusSafePadding, tokens.focusSafePadding)
    }

    @Test fun rolesUseTodaysColours() {
        assertEquals(FsColors.Accent, FsRoles.primary)
        assertEquals(FsColors.Background, FsRoles.surface)
        assertEquals(FsColors.TextDim, FsRoles.onSurfaceVariant)
        assertEquals(FsColors.GlassBorder, FsRoles.outline)
        assertEquals(listOf(FsColors.Glass, FsColors.Control, FsColors.GlassFocused),
            listOf(FsRoles.surfaceContainerLow, FsRoles.surfaceContainer, FsRoles.surfaceContainerHigh))
        // Green and red only for working / broken (SPEC §7).
        assertEquals(FsColors.Working, FsRoles.working)
        assertEquals(FsColors.Broken, FsRoles.broken)
        // Trust roles mirror FsColors and stay isolated from report green/red.
        assertEquals(FsColors.TrustClean, FsRoles.trustClean)
        assertEquals(FsColors.TrustWarn, FsRoles.trustWarn)
        assertEquals(FsColors.TrustFlagged, FsRoles.trustFlagged)
    }

    @Test fun trustTokensAreIsolatedFromReportColoursAndMeetContrast() {
        val trustTokens = listOf(FsColors.TrustClean, FsColors.TrustWarn, FsColors.TrustFlagged)
        assertEquals(3, trustTokens.toSet().size)
        for (token in trustTokens) {
            assertNotEquals(FsColors.Working, token)
            assertNotEquals(FsColors.Broken, token)
            assertNotEquals(FsColors.Accent, token)
            assertTrue("Contrast against SurfaceContainer must be >= 4.5:1", contrastRatio(token, FsColors.SurfaceContainer) >= 4.5)
        }

        assertEquals(FsColors.TrustClean, toneColor(Tone.Good))
        assertEquals(FsColors.TrustWarn, toneColor(Tone.Warn))
        assertEquals(FsColors.TrustFlagged, toneColor(Tone.Bad))
        assertEquals(FsColors.TextDim, toneColor(Tone.Neutral))
        for (tone in Tone.entries) {
            assertNotEquals(FsColors.Working, toneColor(tone))
            assertNotEquals(FsColors.Broken, toneColor(tone))
            assertNotEquals(FsColors.Accent, toneColor(tone))
        }

        assertEquals(Icons.Rounded.VerifiedUser, toneIcon(Tone.Good))
        assertEquals(Icons.Rounded.WarningAmber, toneIcon(Tone.Warn))
        assertEquals(Icons.Rounded.GppBad, toneIcon(Tone.Bad))
        assertNull(toneIcon(Tone.Neutral))
    }

    @Test fun aFlaggedAppIsOrangeNotTheColourOfDestructiveButtons() {
        assertNotEquals(FsColors.Destructive, FsColors.TrustFlagged)
        assertTrue(hueDegrees(FsColors.TrustFlagged) in 15f..35f)
        assertTrue(kotlin.math.abs(hueDegrees(FsColors.TrustFlagged) - hueDegrees(FsColors.Broken)) >= 20f)
    }

    @Test fun redAndGreenBannersDontTintHome() {
        for (c in listOf(Color.Red, Color.Green, FsColors.Working, FsColors.Broken, Color(0xFF8B1A1A))) assertTrue("$c", isReportHue(c))
        for (c in listOf(Color.Blue, Color.Yellow, Color.Cyan, Color.Gray, FsColors.Accent) + FsColors.TilePalette.map { it.first }) assertFalse("$c", isReportHue(c))
    }

    @Test fun tilePaletteExcludesReportColoursAndRedGreenHues() {
        assertTrue(FsColors.TilePalette.isNotEmpty())
        for ((bg, fg) in FsColors.TilePalette) {
            assertNotEquals(FsColors.Working, bg)
            assertNotEquals(FsColors.Broken, bg)
            assertNotEquals(FsColors.Working, fg)
            assertNotEquals(FsColors.Broken, fg)
            val hue = hueDegrees(bg)
            assertFalse("Tile swatch should not use red hue ($hue°)", hue <= 30f || hue >= 330f)
            assertFalse("Tile swatch should not use green/teal hue ($hue°)", hue in 80f..175f)
        }
        for (name in listOf("FreeSail", "Kodi", "SmartTube", "VLC", "Jellyfin", "Stremio")) {
            assertTrue(tileColors(name) in FsColors.TilePalette)
        }
    }

    private fun hueDegrees(c: Color): Float {
        val max = maxOf(c.red, c.green, c.blue)
        val min = minOf(c.red, c.green, c.blue)
        val delta = max - min
        if (delta == 0f) return 0f
        val h = when (max) {
            c.red -> ((c.green - c.blue) / delta) % 6f
            c.green -> ((c.blue - c.red) / delta) + 2f
            else -> ((c.red - c.green) / delta) + 4f
        } * 60f
        return if (h < 0f) h + 360f else h
    }

    @Test fun darkSurfaceRampSeparatesCleanlyForTenFootViewing() {
        val ramp = listOf(
            FsColors.Background,
            FsColors.SurfaceContainerLow,
            FsColors.SurfaceContainer,
            FsColors.SurfaceContainerHigh,
            FsColors.SurfaceContainerHighest,
        )
        for (i in 0 until ramp.lastIndex) {
            val dL = cieLStar(ramp[i + 1]) - cieLStar(ramp[i])
            val ratio = contrastRatio(ramp[i], ramp[i + 1])
            assertTrue("Expected CIE dL* >= 5.0 at step $i, got $dL", dL >= 5.0)
            assertTrue("Expected contrast >= 1.11 at step $i, got $ratio", ratio >= 1.11)
        }
        // Translucent Chip matches SurfaceContainer's RGB.
        assertEquals(FsColors.SurfaceContainer.copy(alpha = FsColors.Chip.alpha), FsColors.Chip)
    }

    @Test fun foregroundTokensMeetWcagAAOnContainers() {
        val containers = listOf(
            FsColors.Background,
            FsColors.SurfaceContainerLow,
            FsColors.SurfaceContainer,
            FsColors.SurfaceContainerHigh,
        )
        val normalTextTokens = listOf(
            "Text" to FsColors.Text,
            "TextNav" to FsColors.TextNav,
            "TextDim" to FsColors.TextDim,
            "TextFaint" to FsColors.TextFaint,
            "Accent" to FsColors.Accent,
            "Working" to FsColors.Working,
        )
        for ((name, fg) in normalTextTokens) {
            for (bg in containers) {
                val ratio = contrastRatio(fg, bg)
                assertTrue("Expected $name contrast >= 4.5 on $bg, got $ratio", ratio >= 4.5)
            }
        }
        // Broken is used on Background, SurfaceContainerLow, SurfaceContainer, and BrokenContainer.
        for (bg in listOf(FsColors.Background, FsColors.SurfaceContainerLow, FsColors.SurfaceContainer, FsColors.BrokenContainer)) {
            val ratio = contrastRatio(FsColors.Broken, bg)
            assertTrue("Expected Broken contrast >= 4.5 on $bg, got $ratio", ratio >= 4.5)
        }
    }

    private fun linearChannel(c: Float): Double =
        if (c <= 0.04045f) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)

    private fun relativeLuminance(color: Color): Double =
        0.2126 * linearChannel(color.red) +
            0.7152 * linearChannel(color.green) +
            0.0722 * linearChannel(color.blue)

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = relativeLuminance(a)
        val l2 = relativeLuminance(b)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    private fun cieLStar(color: Color): Double {
        val y = relativeLuminance(color)
        val threshold = Math.pow(6.0 / 29.0, 3.0)
        return if (y > threshold) 116.0 * Math.cbrt(y) - 16.0 else Math.pow(29.0 / 3.0, 3.0) * y
    }

    @Test fun theOldTypeNamesAreTheTypeScale() {
        assertEquals(FsType.Display, FsTypeScale.Display)
        assertEquals(FsType.Headline, FsTypeScale.Headline)
        assertEquals(FsType.Title, FsTypeScale.Title)
        assertEquals(FsType.SectionTitle, FsTypeScale.TitleSmall)
        assertEquals(FsType.Heading, FsTypeScale.Heading)
        assertEquals(FsType.Body, FsTypeScale.Body)
        assertEquals(FsType.Label, FsTypeScale.Label)
        assertEquals(FsType.Small, FsTypeScale.LabelSmall)
        assertEquals(FsType.Eyebrow, FsTypeScale.Eyebrow)
        assertTrue(FsTypeScale.Display.fontSize.value > FsTypeScale.Headline.fontSize.value)
        assertTrue(FsTypeScale.Headline.fontSize.value > FsTypeScale.Title.fontSize.value)
    }

    @Test fun allTypeTokensMeet12spFloorAtStandardScale() {
        Sizing.update(960, 540) // Sizing.STANDARD = 0.75f
        val minSp = FsType.MIN_SIZE_PX * Sizing.STANDARD // 12.0sp

        val fsTypeTokens = listOf(
            "DisplayLarge" to FsType.DisplayLarge,
            "Display" to FsType.Display,
            "Headline" to FsType.Headline,
            "Title" to FsType.Title,
            "Subhead" to FsType.Subhead,
            "SectionTitle" to FsType.SectionTitle,
            "Heading" to FsType.Heading,
            "CardTitle" to FsType.CardTitle,
            "Body" to FsType.Body,
            "Label" to FsType.Label,
            "Button" to FsType.Button,
            "Small" to FsType.Small,
            "Eyebrow" to FsType.Eyebrow,
            "Code" to FsType.Code,
        )
        fsTypeTokens.forEach { (name, style) ->
            assertTrue("FsType.$name (${style.fontSize.value}sp) is below ${minSp}sp floor", style.fontSize.value >= minSp)
        }

        val typo = FsTypography
        val typographySlots = listOf(
            "displayLarge" to typo.displayLarge,
            "displayMedium" to typo.displayMedium,
            "displaySmall" to typo.displaySmall,
            "headlineLarge" to typo.headlineLarge,
            "headlineMedium" to typo.headlineMedium,
            "headlineSmall" to typo.headlineSmall,
            "titleLarge" to typo.titleLarge,
            "titleMedium" to typo.titleMedium,
            "titleSmall" to typo.titleSmall,
            "bodyLarge" to typo.bodyLarge,
            "bodyMedium" to typo.bodyMedium,
            "bodySmall" to typo.bodySmall,
            "labelLarge" to typo.labelLarge,
            "labelMedium" to typo.labelMedium,
            "labelSmall" to typo.labelSmall,
        )
        typographySlots.forEach { (name, style) ->
            assertTrue("FsTypography.$name (${style.fontSize.value}sp) is below ${minSp}sp floor", style.fontSize.value >= minSp)
        }

        // Verify FsTypography stays backed by FsType without diverging sizes.
        assertEquals(FsType.DisplayLarge.fontSize, typo.displayLarge.fontSize)
        assertEquals(FsType.Display.fontSize, typo.displayMedium.fontSize)
        assertEquals(FsType.Headline.fontSize, typo.displaySmall.fontSize)
        assertEquals(FsType.Title.fontSize, typo.headlineLarge.fontSize)
        assertEquals(FsType.Subhead.fontSize, typo.headlineMedium.fontSize)
        assertEquals(FsType.SectionTitle.fontSize, typo.headlineSmall.fontSize)
        assertEquals(FsType.Heading.fontSize, typo.titleLarge.fontSize)
        assertEquals(FsType.CardTitle.fontSize, typo.titleMedium.fontSize)
        assertEquals(FsType.Label.fontSize, typo.titleSmall.fontSize)
        assertEquals(FsType.Body.fontSize, typo.bodyLarge.fontSize)
        assertEquals(FsType.Body.fontSize, typo.bodyMedium.fontSize)
        assertEquals(FsType.Small.fontSize, typo.bodySmall.fontSize)
        assertEquals(FsType.Label.fontSize, typo.labelLarge.fontSize)
        assertEquals(FsType.Button.fontSize, typo.labelMedium.fontSize)
        assertEquals(FsType.Small.fontSize, typo.labelSmall.fontSize)

        // Verify clean step hierarchy above the 12sp floor.
        assertEquals(minSp, FsType.Small.fontSize.value, 0.001f)
        assertEquals(minSp, FsType.Eyebrow.fontSize.value, 0.001f)
        assertEquals(minSp, FsType.Button.fontSize.value, 0.001f)
        assertTrue(FsType.CardTitle.fontSize.value > FsType.Body.fontSize.value)
        assertTrue(FsType.CardTitle.fontSize.value > FsType.Label.fontSize.value)
        assertTrue(FsType.Body.fontSize.value > FsType.Small.fontSize.value)
        assertTrue(FsType.Label.fontSize.value > FsType.Small.fontSize.value)
        assertTrue(FsType.Heading.fontSize.value > FsType.CardTitle.fontSize.value)
    }

    // ------------------------------------------------------------ motion

    @Test fun reducedMotionOnlyWhenAnimationsAreOff() {
        assertSame(FsMotion.Reduced, FsMotion.forAnimatorScale(0f))
        assertSame(FsMotion.Standard, FsMotion.forAnimatorScale(0.5f))
        assertSame(FsMotion.Standard, FsMotion.forAnimatorScale(1f))
        assertSame(FsMotion.Standard, FsMotion.forAnimatorScale(10f))
    }

    @Test fun springValues() {
        val m = FsMotion.Standard
        fun spring(s: Any?) = s as SpringSpec<*>
        assertEquals(0.9f, spring(m.spatialFast<Float>()).dampingRatio, 0f)
        assertEquals(1400f, spring(m.spatialFast<Float>()).stiffness, 0f)
        assertEquals(700f, spring(m.spatialDefault<Float>()).stiffness, 0f)
        assertEquals(300f, spring(m.spatialSlow<Float>()).stiffness, 0f)
        assertEquals(0.6f, spring(m.spatialBouncy<Float>()).dampingRatio, 0f)
        // Colour and alpha never overshoot.
        assertEquals(1f, spring(m.effectsFast<Float>()).dampingRatio, 0f)
        assertEquals(1f, spring(m.effectsDefault<Float>()).dampingRatio, 0f)
        assertEquals(FsMotion.MEDIUM_MS, (m.medium<Float>() as TweenSpec<*>).durationMillis)
    }

    @Test fun reducedMotionSnapsMovesAndKeepsAShortFade() {
        val m = FsMotion.Reduced
        assertTrue(m.spatialFast<Float>() is SnapSpec<*>)
        assertTrue(m.spatialBouncy<Float>() is SnapSpec<*>)
        assertTrue(m.long<Float>() is SnapSpec<*>)
        assertEquals(FsMotion.SHORT_MS, (m.effectsFast<Float>() as TweenSpec<*>).durationMillis)
    }

    @Test fun stagger() {
        val m = FsMotion.Standard
        assertEquals(listOf(0, 30, 60), (0..2).map(m::staggerMillis))
        assertEquals(240, m.staggerMillis(8))
        assertEquals(240, m.staggerMillis(50)) // capped at 8 items
        assertEquals(0, FsMotion.Reduced.staggerMillis(5))
    }

    @Test fun screenSlideMotionUsesSpringsAlignedWithPillSpring() {
        val pill = UiFsMotion.pillSpring() as SpringSpec<*>
        val enter = UiFsMotion.screenEnter<Int>() as SpringSpec<*>
        val exit = UiFsMotion.screenExit<Int>() as SpringSpec<*>
        val effects = UiFsMotion.effects<Float>() as SpringSpec<*>

        assertEquals(0.82f, pill.dampingRatio, 0f)
        assertEquals(pill.dampingRatio, enter.dampingRatio, 0f)
        assertEquals(pill.stiffness, enter.stiffness, 0f)
        assertEquals(pill.dampingRatio, exit.dampingRatio, 0f)
        assertEquals(pill.stiffness, exit.stiffness, 0f)
        assertEquals(Spring.DampingRatioNoBouncy, effects.dampingRatio, 0f)
    }

    @Test fun theRedesignsMotionFollowsTheSystemSetting() {
        try {
            SystemMotion.follow(0f)
            assertTrue(UiFsMotion.reduced)
            listOf(UiFsMotion.spatial(), UiFsMotion.focusSpatial(), UiFsMotion.screenEnter(), UiFsMotion.screenExit(),
                UiFsMotion.focusGlowEnter(), UiFsMotion.focusGlowExit(), UiFsMotion.timed<Float>(420))
                .forEach { assertTrue("$it", it is SnapSpec<*>) }
            assertTrue(UiFsMotion.pillSpring() is SnapSpec<*>)
            // Fades stay, short, so a change is still seen as a change.
            assertEquals(FsMotion.SHORT_MS, (UiFsMotion.effects<Float>() as TweenSpec<*>).durationMillis)
            assertEquals(90, (UiFsMotion.fastEffects<Float>() as TweenSpec<*>).durationMillis)
        } finally {
            SystemMotion.follow(1f)
        }
        assertFalse(UiFsMotion.reduced)
        assertTrue(UiFsMotion.spatial<Float>() is SpringSpec<*>)
        // Only "off" counts: 0.5x and 2x change the speed, not the motion.
        SystemMotion.follow(0.5f); assertFalse(UiFsMotion.reduced)
        SystemMotion.follow(1f)
    }

    // ------------------------------------------------------------ screen insets

    @Test fun screenInsetsAreZeroForImmersiveHomeAndPaddedOtherwise() {
        Sizing.update(1280, 720)

        val home = screenInsets(route = null, activeTab = Tab.Home)
        assertEquals(0.px, home.top)
        assertEquals(0.px, home.side)

        val expectedTop = FsSpacing.ScreenTop + 60.px + FsSpacing.TopBarGap
        val expectedSide = FsSpacing.ScreenHorizontal
        assertEquals(120.dp, expectedTop)
        assertEquals(64.dp, expectedSide)

        for (tab in listOf(Tab.Apps, Tab.Charts, Tab.MyApps)) {
            val insets = screenInsets(route = null, activeTab = tab)
            assertEquals(expectedTop, insets.top)
            assertEquals(expectedSide, insets.side)
        }

        val routes = listOf(
            Route.App("sample-app"),
            Route.Search,
            Route.Code,
            Route.Setup,
            Route.Post,
            Route.Settings,
        )
        for (route in routes) {
            val insets = screenInsets(route = route, activeTab = Tab.Home)
            assertEquals(expectedTop, insets.top)
            assertEquals(expectedSide, insets.side)
        }
    }

    // ------------------------------------------------------------ press

    @Test fun aClickIsKeyUpAfterThisItemsKeyDown() {
        val p = PressTracker()
        assertEquals(PressAction.Press, p.onKey(down = true, repeat = false))
        assertEquals(PressAction.Hold, p.onKey(down = true, repeat = true)) // held: repeats
        assertEquals(PressAction.Click, p.onKey(down = false, repeat = false))
        assertEquals(false, p.pressed)
    }

    @Test fun aStrayKeyUpDoesNothing() {
        // The press that opened this screen ends here: not a click.
        val p = PressTracker()
        assertEquals(PressAction.Ignore, p.onKey(down = false, repeat = false))
        // A key held down before focus arrived only sends repeats: no press.
        assertEquals(PressAction.Hold, p.onKey(down = true, repeat = true))
        assertEquals(PressAction.Ignore, p.onKey(down = false, repeat = false))
    }

    @Test fun focusLeavingCancelsThePress() {
        val p = PressTracker()
        p.onKey(down = true, repeat = false)
        p.cancel()
        assertEquals(PressAction.Ignore, p.onKey(down = false, repeat = false))
    }

    // ------------------------------------------------------------ buttons

    @Test fun buttonStyles() {
        val primary = buttonStyle(ButtonKind.Primary)
        assertEquals(FsColors.Accent, primary.colors.container)
        assertEquals(Color.White, primary.colors.focusedBorder) // blue on blue can't be seen
        assertEquals(FsColors.OnAccent, primary.text)
        assertEquals(FsColors.Accent, buttonStyle(ButtonKind.Tonal).colors.focusedBorder)
        assertEquals(Color.Transparent, buttonStyle(ButtonKind.Ghost).colors.container)
        assertEquals(FsColors.TextFaint, buttonStyle(ButtonKind.Primary, enabled = false).text)
        assertNotEquals(FsColors.Accent, buttonStyle(ButtonKind.Primary, enabled = false).colors.container)
    }

    @Test fun aToggleLooksPrimaryWhenOn() {
        assertEquals(buttonStyle(ButtonKind.Primary), buttonStyle(ButtonKind.Toggle, selected = true))
        assertEquals(buttonStyle(ButtonKind.Tonal), buttonStyle(ButtonKind.Toggle, selected = false))
    }

    // ------------------------------------------------------------ M3 / TV theme parity

    @Test fun m3AndTvColorSchemesMatchAcrossSharedRoles() {
        val m3 = m3ColorScheme()
        val tv = tvColorScheme()

        assertEquals(FsColors.SecondaryContainer, m3.secondaryContainer)
        assertEquals(FsColors.OnSecondaryContainer, m3.onSecondaryContainer)
        assertEquals(FsColors.Text, m3.inverseSurface)
        assertEquals(FsColors.Background, m3.inverseOnSurface)

        assertEquals(tv.primary, m3.primary)
        assertEquals(tv.onPrimary, m3.onPrimary)
        assertEquals(tv.primaryContainer, m3.primaryContainer)
        assertEquals(tv.onPrimaryContainer, m3.onPrimaryContainer)
        assertEquals(tv.secondary, m3.secondary)
        assertEquals(tv.onSecondary, m3.onSecondary)
        assertEquals(tv.secondaryContainer, m3.secondaryContainer)
        assertEquals(tv.onSecondaryContainer, m3.onSecondaryContainer)
        assertEquals(tv.tertiary, m3.tertiary)
        assertEquals(tv.onTertiary, m3.onTertiary)
        assertEquals(tv.tertiaryContainer, m3.tertiaryContainer)
        assertEquals(tv.onTertiaryContainer, m3.onTertiaryContainer)
        assertEquals(tv.background, m3.background)
        assertEquals(tv.onBackground, m3.onBackground)
        assertEquals(tv.surface, m3.surface)
        assertEquals(tv.onSurface, m3.onSurface)
        assertEquals(tv.surfaceVariant, m3.surfaceVariant)
        assertEquals(tv.onSurfaceVariant, m3.onSurfaceVariant)
        assertEquals(tv.inverseSurface, m3.inverseSurface)
        assertEquals(tv.inverseOnSurface, m3.inverseOnSurface)
        assertEquals(tv.error, m3.error)
        assertEquals(tv.onError, m3.onError)
        assertEquals(tv.errorContainer, m3.errorContainer)
        assertEquals(tv.onErrorContainer, m3.onErrorContainer)
        assertEquals(tv.border, m3.outline)
        assertEquals(tv.borderVariant, m3.outlineVariant)
        assertEquals(tv.scrim, m3.scrim)
    }

    @Test fun m3AndTvShapesMatchAcrossScreenScales() {
        fun assertShapesMatch() {
            val m3 = m3Shapes()
            val tv = tvShapes()
            assertEquals(tv.extraSmall, m3.extraSmall)
            assertEquals(tv.small, m3.small)
            assertEquals(tv.medium, m3.medium)
            assertEquals(tv.large, m3.large)
            assertEquals(tv.extraLarge, m3.extraLarge)
        }

        Sizing.update(960, 540)
        assertShapesMatch()
        val shapes960 = m3Shapes()

        Sizing.update(1280, 720)
        assertShapesMatch()
        val shapes1280 = m3Shapes()

        assertNotEquals(shapes960.large, shapes1280.large)
    }

    @Test fun m3AndTvTypographyMatchAcrossScreenScales() {
        fun assertTypographyMatch() {
            val m3 = m3Typography()
            val tv = tvTypography()
            assertEquals(tv.displayLarge, m3.displayLarge)
            assertEquals(tv.displayMedium, m3.displayMedium)
            assertEquals(tv.displaySmall, m3.displaySmall)
            assertEquals(tv.headlineLarge, m3.headlineLarge)
            assertEquals(tv.headlineMedium, m3.headlineMedium)
            assertEquals(tv.headlineSmall, m3.headlineSmall)
            assertEquals(tv.titleLarge, m3.titleLarge)
            assertEquals(tv.titleMedium, m3.titleMedium)
            assertEquals(tv.titleSmall, m3.titleSmall)
            assertEquals(tv.bodyLarge, m3.bodyLarge)
            assertEquals(tv.bodyMedium, m3.bodyMedium)
            assertEquals(tv.bodySmall, m3.bodySmall)
            assertEquals(tv.labelLarge, m3.labelLarge)
            assertEquals(tv.labelMedium, m3.labelMedium)
            assertEquals(tv.labelSmall, m3.labelSmall)
        }

        Sizing.update(960, 540)
        assertTypographyMatch()
        assertEquals(48.sp, m3Typography().displayLarge.fontSize)

        Sizing.update(1280, 720)
        assertTypographyMatch()
        assertEquals(64.sp, m3Typography().displayLarge.fontSize)
    }

    // ------------------------------------------------------------ Reveal and shimmer (upstream PR #22)

    @Test fun itemsAppearOneAfterTheOther() {
        val m = FsMotion.Standard
        assertEquals(0f, m.revealFraction(0f, 0), 0f)
        assertEquals(0f, m.revealFraction(FsMotion.STAGGER_MS.toFloat(), 1), 0f)
        assertTrue(m.revealFraction(100f, 0) > m.revealFraction(100f, 1))
        assertEquals(1f, m.revealFraction(FsMotion.MEDIUM_MS.toFloat(), 0), 0.001f)
    }

    @Test fun everythingHasAppearedWhenTheClockStops() {
        for (i in listOf(0, 1, FsMotion.STAGGER_CAP, 500)) {
            assertEquals(1f, FsMotion.Standard.revealFraction(REVEAL_END_MS.toFloat(), i), 0.001f)
        }
    }

    @Test fun reducedMotionShowsItemsAtOnce() = assertEquals(1f, FsMotion.Reduced.revealFraction(0f, 8), 0f)

    @Test fun theWaveCrossesTheWholeScreenThenRests() {
        assertTrue(shimmerStart(0f) + SHIMMER_BAND <= 0.001f)
        assertEquals(1f, shimmerStart(0.75f), 0.001f)
        assertEquals(1f, shimmerStart(1f), 0.001f)
    }
}
