package app.freesail.tv.ui

import app.freesail.tv.R
import app.freesail.tv.util.t
import app.freesail.tv.util.tn
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.freesail.tv.util.formatCount
import coil3.compose.AsyncImage
import kotlin.math.abs

val CardShape = RoundedCornerShape(22.px)

/**
 * The one focusable building block. Focus = 2dp accent border + scale
 * (1.05 per SPEC §7; full-width list rows use 1.0, as in the leaderboard design).
 */
@Composable
fun GlassSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    container: Color = FsColors.Glass,
    focusedContainer: Color = FsColors.GlassFocused,
    border: Color = FsColors.GlassBorder,
    borderWidth: Dp = 1.dp,
    focusedBorder: Color = FsColors.Accent,
    focusedScale: Float = 1.05f,
    content: @Composable BoxScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = ClickableSurfaceDefaults.shape(shape),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = container,
            focusedContainerColor = focusedContainer,
            pressedContainerColor = focusedContainer,
            contentColor = FsColors.Text,
            focusedContentColor = FsColors.Text,
        ),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(borderWidth, border), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, focusedBorder), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        content = content,
    )
}

/** Non-focusable glass panel. */
fun Modifier.glass(shape: Shape = CardShape, fill: Color = FsColors.Glass, border: Color = FsColors.GlassBorder): Modifier =
    this.clip(shape).background(fill).border(1.dp, border, shape)

enum class ButtonKind { Primary, Secondary, Ghost }

/** Buttons from the designs: 14px corners, 14px vertical padding, 16px text. */
@Composable
fun FsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    kind: ButtonKind = if (primary) ButtonKind.Primary else ButtonKind.Secondary,
    enabled: Boolean = true,
    sizePx: Int = 16,
    padH: Int = if (kind == ButtonKind.Primary) 30 else 24,
) {
    val fill: Color; val border: Color; val color: Color; val weight: Int
    when {
        !enabled -> { fill = FsColors.Control; border = FsColors.ControlBorder; color = FsColors.TextFaint; weight = 600 }
        kind == ButtonKind.Primary -> { fill = FsColors.Accent; border = FsColors.Accent; color = FsColors.OnAccent; weight = 700 }
        kind == ButtonKind.Secondary -> { fill = FsColors.Control; border = FsColors.ControlBorder; color = FsColors.Text; weight = 600 }
        else -> { fill = Color.Transparent; border = FsColors.ControlBorder; color = FsColors.TextNav; weight = 500 }
    }
    GlassSurface(
        onClick = { if (enabled) onClick() },
        modifier = modifier,
        shape = RoundedCornerShape(14.px),
        container = fill,
        focusedContainer = if (kind == ButtonKind.Primary && enabled) fill else FsColors.GlassFocused,
        border = border,
        // A blue ring on a blue button can't be seen: primary buttons get a white one.
        focusedBorder = if (kind == ButtonKind.Primary && enabled) Color.White else FsColors.Accent,
    ) {
        Text(
            text, style = inter(sizePx, weight, color), maxLines = 1,
            modifier = Modifier.align(Alignment.Center).padding(horizontal = padH.px, vertical = 14.px),
        )
    }
}

// Letter tiles for apps without an icon, in the designs' tile colors.
private val TILE_COLORS = listOf(
    Color(0xFFE5484D) to Color.White, Color(0xFF3B82F6) to Color.White, Color(0xFF8B5CF6) to Color.White,
    Color(0xFFF59E0B) to Color(0xFF2A1700), Color(0xFF14B8A6) to Color(0xFF03211D),
    Color(0xFF64748B) to Color.White, Color(0xFF0EA5E9) to Color(0xFF031A26),
)

fun tileColors(name: String): Pair<Color, Color> = TILE_COLORS[abs(name.lowercase().hashCode() % TILE_COLORS.size)]

/** App icon, or a colored letter tile. [radius] defaults to the designs' ~0.29 ratio. */
@Composable
fun AppIcon(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, radius: Dp = size * 0.29f) {
    val (bg, fg) = tileColors(name)
    Box(modifier.size(size).clip(RoundedCornerShape(radius)).background(bg), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = grotesk(20, color = fg).copy(fontSize = (size.value * 0.45f).sp))
        val src = app.freesail.tv.util.resolveStorageUrl(url, app.freesail.tv.BuildConfig.SUPABASE_URL)
        if (src != null) AsyncImage(model = src, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    }
}

@Composable
fun Heart(sizePx: Int, color: Color = FsColors.Accent) =
    Text("♥︎", style = inter(sizePx, 600, color)) // text-style heart, not the red emoji

/** "♥ 4,812 likes" in accent. */
@Composable
fun Likes(count: Int, sizePx: Int = 15) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        Heart(sizePx)
        Text(tn(R.plurals.count_likes, count), style = inter(sizePx, 600, FsColors.Accent))
    }
}

fun workingColor(pct: Double) = if (pct >= 50) FsColors.Working else FsColors.Broken

/** "● 96% working" (green/red only here, SPEC §7). */
@Composable
fun WorkingDot(pct: Double?, sizePx: Int = 15) {
    if (pct == null) { Text(t(R.string.not_enough_reports_yet), style = inter(sizePx, 400, FsColors.TextFaint)); return }
    val c = workingColor(pct)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        Box(Modifier.size(8.px).clip(CircleShape).background(c))
        Text(t(R.string.pct_working, pct.toInt()), style = inter(sizePx, 600, c))
    }
}

/** Tinted pill, leaderboard rows. */
@Composable
fun WorkingChip(pct: Double?) {
    if (pct == null) { Text(t(R.string.no_reports_short), style = inter(13, 500, FsColors.TextFaint)); return }
    val c = workingColor(pct)
    Text(
        t(R.string.pct_working, pct.toInt()), style = inter(13, 600, c),
        modifier = Modifier.clip(RoundedCornerShape(50)).background(c.copy(alpha = 0.12f)).padding(horizontal = 10.px, vertical = 6.px),
    )
}

/** Green/red split bar. [single] draws one colored bar on a faint track (home tiles). */
@Composable
fun SplitBar(pct: Double?, heightPx: Int, modifier: Modifier = Modifier, single: Boolean = false) {
    Row(modifier.fillMaxWidth().height(heightPx.px).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.1f))) {
        if (pct == null) return@Row
        val w = (pct / 100).toFloat().coerceIn(0f, 1f)
        if (w > 0f) Box(Modifier.weight(w).fillMaxHeight().background(if (single) workingColor(pct) else FsColors.Working))
        if (w < 1f) Box(Modifier.weight(1f - w).fillMaxHeight().background(if (single) Color.Transparent else FsColors.Broken))
    }
}

/** "Code 40271". */
@Composable
fun CodeText(code: String?, sizePx: Int = 15) {
    if (code == null) return
    Row {
        Text(t(R.string.code_label) + " ", style = inter(sizePx, 400, FsColors.TextDim))
        Text(code, style = inter(sizePx, 700).copy(letterSpacing = 0.06.em))
    }
}

/** Home "Most liked" tile and Browse grid tile. */
@Composable
fun AppTile(name: String, icon: String?, likes: Int, pct: Double?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    GlassSurface(onClick, modifier, shape = RoundedCornerShape(20.px)) {
        Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            AppIcon(icon, name, 48.px, radius = 14.px)
            Text(name, style = inter(15, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatCount(likes), style = inter(13, 600, FsColors.Accent))
                Text(pct?.let { "${it.toInt()}%" } ?: "–", style = inter(13, 400, pct?.let(::workingColor) ?: FsColors.TextFaint))
            }
            SplitBar(pct, 4, single = true)
        }
    }
}

/** Top bar: logo left, floating pill nav centered (SPEC §7). */
enum class Tab(@StringRes val label: Int) {
    Home(R.string.tab_home), Leaderboard(R.string.tab_leaderboard), Browse(R.string.tab_browse),
    Categories(R.string.tab_categories), Code(R.string.tab_code), MyApps(R.string.tab_myapps),
}

@Composable
fun TopBar(
    current: Tab?, onSelect: (Tab) -> Unit,
    onPost: () -> Unit, postSelected: Boolean,
    onSettings: () -> Unit, settingsSelected: Boolean, updateReady: Boolean,
    modifier: Modifier = Modifier,
) {
    val downTarget = LocalDownTarget.current
    // Down from anywhere in the bar goes to the page's main button, if it has one.
    Box(modifier.fillMaxWidth().height(48.px).focusProperties { downTarget.value?.let { down = it } }) {
        Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            // Brand sails icon (docs/brand), in the design's 34px rounded square.
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(app.freesail.tv.R.drawable.fs_sails),
                contentDescription = null,
                modifier = Modifier.size(34.px).clip(RoundedCornerShape(10.px)),
            )
            Row {
                Text("Free", style = grotesk(18, 600))
                Text("Sail", style = grotesk(18, 600, FsColors.Accent))
            }
        }
        Row(
            Modifier.align(Alignment.Center).glass(RoundedCornerShape(50), FsColors.Control).padding(5.px),
            horizontalArrangement = Arrangement.spacedBy(4.px),
        ) {
            Tab.entries.forEach { tab ->
                val selected = tab == current
                GlassSurface(
                    onClick = { onSelect(tab) },
                    shape = RoundedCornerShape(50),
                    container = if (selected) FsColors.Text else Color.Transparent,
                    focusedContainer = if (selected) FsColors.Text else FsColors.GlassFocused,
                    border = Color.Transparent,
                ) {
                    Text(
                        t(tab.label),
                        style = inter(14, if (selected) 600 else 500, if (selected) FsColors.Background else FsColors.TextNav),
                        modifier = Modifier.padding(horizontal = 20.px, vertical = 10.px),
                    )
                }
            }
        }
        Row(Modifier.align(Alignment.CenterEnd), horizontalArrangement = Arrangement.spacedBy(10.px), verticalAlignment = Alignment.CenterVertically) {
        // Settings: a quiet pill that turns accent-outlined when FreeSail has an update.
        GlassSurface(
            onClick = onSettings,
            shape = RoundedCornerShape(50),
            container = if (settingsSelected) FsColors.Text else FsColors.Control,
            focusedContainer = if (settingsSelected) FsColors.Text else FsColors.GlassFocused,
            border = if (updateReady && !settingsSelected) FsColors.Accent else FsColors.ControlBorder,
        ) {
            Text(
                t(if (updateReady) R.string.nav_update else R.string.nav_settings),
                style = inter(14, 600, when {
                    settingsSelected -> FsColors.Background
                    updateReady -> FsColors.Accent
                    else -> FsColors.TextNav
                }),
                modifier = Modifier.padding(horizontal = 18.px, vertical = 11.px),
            )
        }
        // Design 4: accent pill on the right. Outlined while its screen is open.
        GlassSurface(
            onClick = onPost,
            shape = RoundedCornerShape(50),
            container = if (postSelected) Color.Transparent else FsColors.Accent,
            focusedContainer = if (postSelected) FsColors.GlassFocused else FsColors.Accent,
            border = if (postSelected) FsColors.Accent else Color.Transparent,
        ) {
            Text(
                t(R.string.nav_post),
                style = inter(14, 700, if (postSelected) FsColors.Accent else FsColors.OnAccent),
                modifier = Modifier.padding(horizontal = 18.px, vertical = 11.px),
            )
        }
        }
    }
}

/** Segmented pill control (leaderboard periods). */
@Composable
fun <T> Segmented(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.glass(RoundedCornerShape(50), FsColors.Control).padding(4.px), horizontalArrangement = Arrangement.spacedBy(4.px)) {
        options.forEach { o ->
            val on = o == selected
            GlassSurface(
                onClick = { onSelect(o) }, shape = RoundedCornerShape(50),
                container = if (on) FsColors.Accent else Color.Transparent,
                focusedContainer = if (on) FsColors.Accent else FsColors.GlassFocused,
                border = Color.Transparent,
            ) {
                Text(
                    label(o), style = inter(13, if (on) 700 else 500, if (on) FsColors.OnAccent else FsColors.TextNav),
                    modifier = Modifier.padding(horizontal = 16.px, vertical = 8.px),
                )
            }
        }
    }
}

@Composable
fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
        Text(text, style = FsType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Focus return after Back. Opening an app stores its id here; when the list
 * underneath is shown again, the tile/row with that id takes focus once.
 * (Screens are rebuilt on Back, so without this focus lands on the nav.)
 */
val LocalReturnFocus = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.runtime.mutableStateOf<String?>(null) }

/** Where Down from the top bar lands: set by a page's main button, null to go by position. */
val LocalDownTarget = androidx.compose.runtime.staticCompositionLocalOf { androidx.compose.runtime.mutableStateOf<androidx.compose.ui.focus.FocusRequester?>(null) }

/** Marks the page's main button, where Down from the top bar lands. */
@Composable
fun Modifier.topBarDownTarget(): Modifier {
    val target = LocalDownTarget.current
    val requester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.DisposableEffect(target, requester) {
        target.value = requester
        onDispose { if (target.value === requester) target.value = null }
    }
    return this.focusRequester(requester)
}

@Composable
fun Modifier.returnFocusTarget(key: String): Modifier {
    val target = LocalReturnFocus.current
    val requester = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(target.value) {
        if (target.value == key) {
            kotlinx.coroutines.yield() // let the item finish laying out first
            if (runCatching { requester.requestFocus() }.isSuccess) target.value = null
        }
    }
    return this.focusRequester(requester)
}
