package app.freesail.tv.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.tv.material3.Text
import app.freesail.tv.ui.FsType
import app.freesail.tv.ui.glass
import app.freesail.tv.ui.px
import app.freesail.tv.ui.theme.FsFocusGroup
import app.freesail.tv.ui.theme.FsRoles
import app.freesail.tv.ui.theme.FsShapes

/** A selectable pill (filters, sort, periods). Selected: accent fill. */
@Composable
fun FsChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    FsSurface(
        onClick = onClick, modifier = modifier, pill = true,
        colors = SurfaceColors(
            container = if (selected) FsRoles.primary else Color.Transparent,
            focusedContainer = if (selected) FsRoles.primary else FsRoles.surfaceContainerHigh,
            border = Color.Transparent,
            focusedBorder = if (selected) FsRoles.focusOnPrimary else FsRoles.focus,
        ),
    ) {
        Text(
            text,
            style = FsType.Small.copy(
                fontWeight = FontWeight(if (selected) 700 else 500),
                color = if (selected) FsRoles.onPrimary else FsRoles.onSurfaceMuted,
            ),
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.px, vertical = 8.px),
        )
    }
}

/**
 * Chips in a glass pill, dimming the others while one has focus. When they don't
 * fit (long words in some languages), the row scrolls to the focused chip.
 */
@Composable
fun ChipRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    FsFocusGroup {
        Row(
            modifier.glass(FsShapes.Pill, FsRoles.surfaceContainer).horizontalScroll(rememberScrollState()).padding(4.px),
            horizontalArrangement = Arrangement.spacedBy(4.px), content = content,
        )
    }
}
