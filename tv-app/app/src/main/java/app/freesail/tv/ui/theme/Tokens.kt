package app.freesail.tv.ui.theme

import androidx.compose.ui.graphics.Color
import app.freesail.tv.ui.FsColors
import app.freesail.tv.ui.FsType
import app.freesail.tv.ui.px

/*
 * Design tokens (Phase 1 plan §6.6, roadmap PR 14). Sizes are design px on the
 * 1280x720 canvas and go through Sizing (ui/Theme.kt), so they're getters:
 * a size kept in a `val` would keep the scale of the moment its class loaded.
 * New UI takes its values from here; screens move over in roadmap PRs 18-20.
 */

/** Spacing scale: 4, 8, 12, 16, 20, 24, 32, 48 design px. */
object FsSpace {
    val xxs get() = 4.px
    val xs get() = 8.px
    val sm get() = 12.px
    val md get() = 16.px
    val lg get() = 20.px
    val xl get() = 24.px
    val xxl get() = 32.px
    val xxxl get() = 48.px

    /** The scale in design px, smallest first. */
    val scalePx = listOf(4, 8, 12, 16, 20, 24, 32, 48)
}

/** Corner radius scale: 12, 16, 22, 28 design px and full (see FsShapes). */
object FsRadius {
    const val SMALL = 12
    const val MEDIUM = 16
    const val CARD = 22
    const val LARGE = 28
    /** The designs' button corner. Off the scale on purpose: buttons keep their look. */
    const val BUTTON = 14
    /** A focused card or button grows its corners by this much (22 -> 28 for cards). */
    const val FOCUS_GROWTH = 6

    val scalePx = listOf(SMALL, MEDIUM, CARD, LARGE)
}

/**
 * Colour roles, named as in Material 3, with today's values (FsColors is the
 * palette). Green and red mean only "works" and "broken" (SPEC §7).
 */
object FsRoles {
    val primary: Color get() = FsColors.Accent
    val onPrimary: Color get() = FsColors.OnAccent
    val surface: Color get() = FsColors.Background
    val onSurface: Color get() = FsColors.Text
    /** Body copy. */
    val onSurfaceVariant: Color get() = FsColors.TextDim
    /** Idle navigation and secondary text. */
    val onSurfaceMuted: Color get() = FsColors.TextNav
    /** Captions, metadata, disabled text. */
    val onSurfaceFaint: Color get() = FsColors.TextFaint
    /** Glass levels: cards, controls, focused. */
    val surfaceContainerLow: Color get() = FsColors.Glass
    val surfaceContainer: Color get() = FsColors.Control
    val surfaceContainerHigh: Color get() = FsColors.GlassFocused
    /** Card edges. */
    val outline: Color get() = FsColors.GlassBorder
    /** Control edges (buttons, pills): a little stronger than [outline]. */
    val outlineControl: Color get() = FsColors.ControlBorder
    /** The focus edge; on a [primary] fill it's white (black in the light look), since blue on blue can't be seen. */
    val focus: Color get() = FsColors.Accent
    val focusOnPrimary: Color get() = FsColors.FocusRingOnAccent
    val working: Color get() = FsColors.Working
    val broken: Color get() = FsColors.Broken
    val trustClean: Color get() = FsColors.TrustClean
    val trustWarn: Color get() = FsColors.TrustWarn
    val trustFlagged: Color get() = FsColors.TrustFlagged
}

/**
 * Compatibility alias over [FsType], the single authoritative 10-foot type scale.
 * All tokens stay dynamic getters so [app.freesail.tv.ui.Sizing.scale] updates apply immediately.
 */
object FsTypeScale {
    val Display get() = FsType.Display
    val Headline get() = FsType.Headline
    val Title get() = FsType.Title
    val TitleSmall get() = FsType.SectionTitle
    val Heading get() = FsType.Heading
    val Body get() = FsType.Body
    val Label get() = FsType.Label
    val LabelSmall get() = FsType.Small
    /** Uppercase accent line above big titles ("#1 THIS WEEK · MEDIA"). */
    val Eyebrow get() = FsType.Eyebrow
}
