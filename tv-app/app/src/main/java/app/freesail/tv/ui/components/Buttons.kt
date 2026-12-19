package app.freesail.tv.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Text
import app.freesail.tv.ui.inter
import app.freesail.tv.ui.px
import app.freesail.tv.ui.theme.FsRadius
import app.freesail.tv.ui.theme.FsRoles

/**
 * Primary: the one main action (accent fill). Tonal: other actions (glass fill).
 * Ghost: quiet actions (outline only). Toggle: on/off (Primary look when on, Tonal when off).
 */
enum class ButtonKind { Primary, Tonal, Ghost, Toggle }

/** How a button looks for its kind and state. */
data class ButtonStyle(val colors: SurfaceColors, val text: Color, val weight: Int)

fun buttonStyle(kind: ButtonKind, enabled: Boolean = true, selected: Boolean = false): ButtonStyle {
    val look = if (kind == ButtonKind.Toggle) (if (selected) ButtonKind.Primary else ButtonKind.Tonal) else kind
    return when {
        !enabled -> ButtonStyle(SurfaceColors(FsRoles.surfaceContainer, FsRoles.surfaceContainerHigh, FsRoles.outlineControl), FsRoles.onSurfaceFaint, 600)
        // A blue edge on a blue button can't be seen: primary buttons get a white one.
        look == ButtonKind.Primary -> ButtonStyle(SurfaceColors(FsRoles.primary, FsRoles.primary, FsRoles.primary, FsRoles.focusOnPrimary), FsRoles.onPrimary, 700)
        look == ButtonKind.Tonal -> ButtonStyle(SurfaceColors(FsRoles.surfaceContainer, FsRoles.surfaceContainerHigh, FsRoles.outlineControl), FsRoles.onSurface, 600)
        else -> ButtonStyle(SurfaceColors(Color.Transparent, FsRoles.surfaceContainerHigh, FsRoles.outlineControl), FsRoles.onSurfaceMuted, 500)
    }
}

/** Buttons from the designs: 14px corners (20px when focused), 14px vertical padding, 16px text. */
@Composable
fun FsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    kind: ButtonKind = if (primary) ButtonKind.Primary else ButtonKind.Tonal,
    enabled: Boolean = true,
    selected: Boolean = false,
    sizePx: Int = 16,
    padH: Int = if (kind == ButtonKind.Primary) 30 else 24,
) {
    val style = buttonStyle(kind, enabled, selected)
    FsSurface(
        onClick = onClick, modifier = modifier, colors = style.colors,
        radius = FsRadius.BUTTON, enabled = enabled, contentAlignment = Alignment.Center,
    ) {
        Text(
            text, style = inter(sizePx, style.weight, style.text), maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = padH.px, vertical = 14.px),
        )
    }
}
