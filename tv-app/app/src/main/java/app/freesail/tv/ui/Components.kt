package app.freesail.tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import app.freesail.tv.util.formatCount
import coil3.compose.AsyncImage

val CardShape = RoundedCornerShape(20.dp)

/**
 * The one focusable building block. Focus = 2dp accent border + scale 1.05
 * (SPEC §7), so every screen behaves the same with a D-pad.
 */
@Composable
fun GlassSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    container: Color = FsColors.Glass,
    focusedContainer: Color = FsColors.GlassFocused,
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
            border = Border(BorderStroke(1.dp, FsColors.GlassBorder), shape = shape),
            focusedBorder = Border(BorderStroke(2.dp, FsColors.Accent), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.05f),
        content = content,
    )
}

/** Non-focusable glass panel. */
fun Modifier.glass(shape: Shape = CardShape): Modifier =
    this.clip(shape).background(FsColors.Glass).border(1.dp, FsColors.GlassBorder, shape)

@Composable
fun FsButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true) {
    val shape = RoundedCornerShape(50)
    GlassSurface(
        onClick = { if (enabled) onClick() },
        modifier = modifier.height(36.dp),
        shape = shape,
        container = if (primary && enabled) FsColors.Accent else FsColors.Glass,
        focusedContainer = if (primary && enabled) FsColors.Accent.copy(alpha = 0.9f) else FsColors.GlassFocused,
    ) {
        Text(
            text,
            style = FsType.Label.copy(color = if (enabled) FsColors.Text else FsColors.TextFaint),
            modifier = Modifier.align(Alignment.Center).padding(horizontal = 18.dp),
        )
    }
}

@Composable
fun AppIcon(url: String?, name: String, size: Dp, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(size * 0.22f)
    Box(modifier.size(size).clip(shape).background(FsColors.Accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = FsType.Title.copy(color = FsColors.Accent))
        if (url != null) {
            AsyncImage(model = url, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
        }
    }
}

@Composable
fun Likes(count: Int, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("\u2665\uFE0E", style = FsType.Number.copy(color = FsColors.Accent))
        Text(formatCount(count), style = FsType.Number)
    }
}

@Composable
fun CodeBadge(code: String?) {
    if (code == null) return
    Text(code, style = FsType.Code, modifier = Modifier.glass(RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 3.dp))
}

/** "Is it working?" bar. Green/red only here (SPEC §7). */
@Composable
fun WorkingBar(pct: Double?, modifier: Modifier = Modifier, width: Dp = 140.dp) {
    if (pct == null) {
        Text("Not enough reports yet", style = FsType.Small, modifier = modifier)
        return
    }
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.width(width).height(6.dp).clip(CircleShape)) {
            val w = (pct / 100).toFloat().coerceIn(0f, 1f)
            if (w > 0f) Box(Modifier.weight(w).fillMaxHeight().background(FsColors.Working))
            if (w < 1f) Box(Modifier.weight(1f - w).fillMaxHeight().background(FsColors.Broken))
        }
        Text("${pct.toInt()}% working", style = FsType.Label.copy(color = if (pct >= 50) FsColors.Working else FsColors.Broken))
    }
}

/** Floating pill-shaped top nav (SPEC §7). */
enum class Tab(val label: String) { Home("Home"), Leaderboard("Leaderboard"), Browse("Browse"), Code("Enter code"), MyApps("My apps") }

@Composable
fun PillNav(current: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.glass(RoundedCornerShape(50)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab == current
            GlassSurface(
                onClick = { onSelect(tab) },
                shape = RoundedCornerShape(50),
                container = if (selected) FsColors.Accent.copy(alpha = 0.18f) else Color.Transparent,
                focusedContainer = FsColors.GlassFocused,
            ) {
                Text(
                    tab.label,
                    style = FsType.Label.copy(color = if (selected) FsColors.Accent else FsColors.TextDim),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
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
