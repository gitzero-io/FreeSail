package app.freesail.tv.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.launch
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ProgressIndicatorDefaults
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.OutlinedButtonDefaults
import androidx.tv.material3.Surface
import androidx.tv.material3.Tab
import androidx.tv.material3.TabDefaults
import androidx.tv.material3.TabRow
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatLikesLabel
import app.freesail.tv.util.resolveStorageUrl
import app.freesail.tv.util.t
import app.freesail.tv.util.tn
import coil3.compose.AsyncImage
import kotlinx.coroutines.yield
import kotlin.math.abs
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** Subtle colored ambient glow around focused TV cards (inspired by Aperture FocusGlow). */
@Composable
fun Modifier.fsFocusGlow(
    isFocused: Boolean,
    shape: Shape = FsShapes.Card,
    color: Color = FsColors.Accent,
): Modifier {
    val progress by animateFloatAsState(
        targetValue = if (isFocused) 1f else 0f,
        animationSpec = if (isFocused) FsMotion.focusGlowEnter() else FsMotion.focusGlowExit(),
        label = "fsFocusGlow",
    )
    if (progress <= 0.01f) return this
    val glow = color.copy(alpha = 0.42f * progress)
    return shadow(
        elevation = 21.px * progress,
        shape = shape,
        clip = false,
        ambientColor = glow,
        spotColor = glow,
    )
}

/**
 * Official Material 3 Expressive (1.5, stable) wavy linear progress bar with thick 6dp strokes
 * and full-height wave amplitude for both determinate (`progress != null`) and indeterminate states.
 */
@Composable
fun FsWavyBar(
    modifier: Modifier = Modifier,
    progress: Float? = null,
) {
    val density = LocalDensity.current
    val thickStroke = remember(density, Sizing.scale) {
        with(density) { Stroke(width = 8.px.toPx(), cap = StrokeCap.Round) }
    }
    if (progress != null) {
        val animated by animateFloatAsState(
            targetValue = progress.coerceIn(0f, 1f),
            animationSpec = if (FsMotion.reduced) snap() else ProgressIndicatorDefaults.ProgressAnimationSpec,
            label = "wavyProgress",
        )
        LinearWavyProgressIndicator(
            progress = { animated },
            modifier = modifier.height(19.px),
            stroke = thickStroke,
            trackStroke = thickStroke,
            amplitude = { p -> if (p > 0.01f && p < 0.99f) 1f else 0f },
        )
    } else {
        LinearWavyProgressIndicator(
            modifier = modifier.height(19.px),
            stroke = thickStroke,
            trackStroke = thickStroke,
            amplitude = 1f,
        )
    }
}

/**
 * Official Material 3 Expressive (1.5, stable) contained morphing loading indicator
 * used consistently across page loading states.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun FsContainedLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 64.px,
    containerColor: Color = FsColors.PrimaryContainer,
    indicatorColor: Color = FsColors.OnPrimaryContainer,
) {
    ContainedLoadingIndicator(
        modifier = modifier.size(size),
        containerColor = containerColor,
        indicatorColor = indicatorColor,
    )
}

val CardShape get() = FsShapes.Card

/**
 * Tonal M3 focusable surface with clean hierarchy: no resting grey outline,
 * tonal elevation + 2dp focus border + smooth scale on focus.
 */
@Composable
fun TonalSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = FsShapes.Card,
    container: Color = FsColors.SurfaceContainerLow,
    focusedContainer: Color = FsColors.SurfaceContainerHigh,
    border: Border = Border.None,
    focusedBorder: Color = if (container == FsColors.Accent) FsColors.FocusRingOnAccent else FsColors.Accent,
    focusedScale: Float = 1.04f,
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
            border = border,
            focusedBorder = Border(BorderStroke(FocusBorder, focusedBorder), shape = shape),
            pressedBorder = Border(BorderStroke(FocusBorder, focusedBorder), shape = shape),
        ),
        scale = ClickableSurfaceDefaults.scale(focusedScale = focusedScale),
        content = content,
    )
}

/** Non-focusable tonal M3 container (opaque tonal step without resting grey borders). */
fun Modifier.tonalCard(
    shape: Shape = FsShapes.Card,
    fill: Color = FsColors.SurfaceContainer,
): Modifier = this.clip(shape).background(fill)

enum class ButtonKind { Primary, Secondary, Ghost }

/**
 * Native TV Material 3 action button wrapper (`Button` / `OutlinedButton`)
 * supporting optional leading icons, selected state, and destructive styling.
 */
@Composable
fun FsButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    kind: ButtonKind = if (primary) ButtonKind.Primary else ButtonKind.Secondary,
    enabled: Boolean = true,
    selected: Boolean = false,
    destructive: Boolean = false,
    compact: Boolean = false,
    selectedAccent: Color = FsColors.Accent,
    icon: ImageVector? = null,
    sizePx: Int = 16,
    padH: Int = if (compact) 18 else if (kind == ButtonKind.Primary) 28 else 24,
) {
    val contentPad = PaddingValues(horizontal = padH.px, vertical = if (compact) 10.px else 14.px)
    val sizedModifier = modifier.heightIn(min = if (compact) 40.px else 48.px)

    val targetContainer: Color
    val targetContent: Color
    val targetFocusedContainer: Color
    val targetFocusedContent: Color
    val focusedBorderColor: Color
    val weight: Int

    when {
        !enabled -> {
            targetContainer = FsColors.SurfaceContainer
            targetContent = FsColors.TextFaint
            targetFocusedContainer = FsColors.SurfaceContainer
            targetFocusedContent = FsColors.TextFaint
            focusedBorderColor = Color.Transparent
            weight = 600
        }
        destructive -> {
            targetContainer = FsColors.DestructiveContainer
            targetContent = FsColors.OnDestructiveContainer
            targetFocusedContainer = FsColors.Destructive
            targetFocusedContent = FsColors.Background
            focusedBorderColor = Color.Transparent
            weight = 600
        }
        selected -> {
            val isDefaultAccent = selectedAccent == FsColors.Accent
            targetContainer = if (isDefaultAccent) FsColors.PrimaryContainer else selectedAccent.copy(alpha = 0.20f)
            targetContent = if (isDefaultAccent) FsColors.OnPrimaryContainer else selectedAccent
            targetFocusedContainer = selectedAccent
            targetFocusedContent = FsColors.OnAccent
            focusedBorderColor = Color.Transparent
            weight = 700
        }
        kind == ButtonKind.Primary -> {
            targetContainer = FsColors.SurfaceContainerHigh
            targetContent = FsColors.Text
            targetFocusedContainer = FsColors.Accent
            targetFocusedContent = FsColors.OnAccent
            focusedBorderColor = Color.Transparent
            weight = 700
        }
        kind == ButtonKind.Ghost -> {
            targetContainer = FsColors.SurfaceContainer
            targetContent = FsColors.TextNav
            targetFocusedContainer = FsColors.Text
            targetFocusedContent = FsColors.Background
            focusedBorderColor = Color.Transparent
            weight = 500
        }
        else -> {
            targetContainer = FsColors.SurfaceContainerHigh
            targetContent = FsColors.Text
            targetFocusedContainer = FsColors.Text
            targetFocusedContent = FsColors.Background
            focusedBorderColor = Color.Transparent
            weight = 600
        }
    }

    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val isPressed by interactionSource.collectIsPressedAsState()
    var clickPulse by remember { mutableIntStateOf(0) }

    val container by animateColorAsState(targetContainer, FsMotion.fastEffects(), label = "m3BtnBg")
    val content by animateColorAsState(targetContent, FsMotion.fastEffects(), label = "m3BtnFg")
    val focusedContainer by animateColorAsState(targetFocusedContainer, FsMotion.fastEffects(), label = "m3BtnFocusBg")
    val focusedContent by animateColorAsState(targetFocusedContent, FsMotion.fastEffects(), label = "m3BtnFocusFg")

    Button(
        onClick = {
            if (enabled) {
                clickPulse++
                onClick()
            }
        },
        modifier = sizedModifier,
        enabled = enabled, // a TV button keeps its focus while disabled; screen readers say it is
        interactionSource = interactionSource,
        shape = ButtonDefaults.shape(FsShapes.Button),
        colors = ButtonDefaults.colors(
            containerColor = container,
            contentColor = content,
            focusedContainerColor = focusedContainer,
            focusedContentColor = focusedContent,
            disabledContainerColor = container,
            disabledContentColor = content,
        ),
        border = ButtonDefaults.border(
            border = Border.None,
            focusedBorder = Border.None,
            disabledBorder = Border.None,
            focusedDisabledBorder = Border(BorderStroke(FocusBorder, FsColors.Outline), shape = FsShapes.Button),
        ),
        scale = ButtonDefaults.scale(focusedScale = if (enabled) 1.06f else 1.0f, pressedScale = 0.95f),
        contentPadding = contentPad,
    ) {
        ButtonBody(text, icon, sizePx, weight, compact, isFocused, isPressed, clickPulse)
    }
}

@Composable
private fun RowScope.ButtonBody(
    text: String,
    icon: ImageVector?,
    sizePx: Int,
    weight: Int,
    compact: Boolean,
    isFocused: Boolean = false,
    isPressed: Boolean = false,
    clickPulse: Int = 0,
) {
    if (icon != null) {
        val iconSize = if (compact) 17.px else 20.px
        when (icon) {
            Icons.Rounded.Download -> AnimatedDownloadIcon(iconSize, isPressed, clickPulse)
            Icons.Rounded.Info -> AnimatedInfoIcon(iconSize, isFocused, isPressed, clickPulse)
            else -> {
                val pressScale = remember { Animatable(1f) }
                LaunchedEffect(isPressed, clickPulse) {
                    if (isPressed || clickPulse > 0) {
                        pressScale.animateTo(0.84f, FsMotion.fastEffects())
                        pressScale.animateTo(1f, FsMotion.spatial())
                    }
                }
                Icon(
                    icon,
                    contentDescription = null,
                    modifier = Modifier
                        .size(iconSize)
                        .graphicsLayer {
                            scaleX = pressScale.value
                            scaleY = pressScale.value
                        },
                )
            }
        }
        Spacer(Modifier.width(if (compact) 7.px else 10.px))
    }
    Text(
        text = text,
        style = inter(sizePx, weight, color = Color.Unspecified),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

/** Down arrow that pushes down into the tray and springs back up on press/click. */
@Composable
private fun AnimatedDownloadIcon(size: Dp, isPressed: Boolean, clickPulse: Int) {
    val drop = remember { Animatable(0f) }
    LaunchedEffect(isPressed) {
        if (isPressed) drop.animateTo(1f, FsMotion.fastEffects())
        else drop.animateTo(0f, FsMotion.spatial())
    }
    LaunchedEffect(clickPulse) {
        if (clickPulse > 0) {
            drop.animateTo(1f, FsMotion.fastEffects())
            drop.animateTo(0f, FsMotion.spatial())
        }
    }
    val tint = androidx.tv.material3.LocalContentColor.current
    val arrow = remember { androidx.compose.ui.graphics.Path() }
    androidx.compose.foundation.Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val stroke = w * 0.115f
        val offsetY = drop.value * h * 0.16f

        // Tray base line
        drawLine(
            color = tint,
            start = Offset(w * 0.18f, h * 0.82f),
            end = Offset(w * 0.82f, h * 0.82f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        // Arrow shaft
        drawLine(
            color = tint,
            start = Offset(w * 0.50f, h * 0.16f + offsetY),
            end = Offset(w * 0.50f, h * 0.62f + offsetY),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        // Arrow chevron
        arrow.apply {
            reset()
            moveTo(w * 0.27f, h * 0.44f + offsetY)
            lineTo(w * 0.50f, h * 0.66f + offsetY)
            lineTo(w * 0.73f, h * 0.44f + offsetY)
        }
        drawPath(
            path = arrow,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
    }
}

/** Circle morphing into an expressive M3E 8-lobed cookie shape while the "i" stays steady. */
@Composable
private fun AnimatedInfoIcon(size: Dp, isFocused: Boolean, isPressed: Boolean, clickPulse: Int) {
    val targetMorph = if (isFocused || isPressed) 1f else 0f
    val morph by animateFloatAsState(targetMorph, FsMotion.spatial(), label = "infoMorph")
    val spin = remember { Animatable(0f) }
    LaunchedEffect(clickPulse) {
        if (clickPulse > 0) {
            spin.snapTo(0f)
            spin.animateTo(45f, FsMotion.spatial())
            spin.animateTo(0f, FsMotion.spatial())
        }
    }
    val tint = androidx.tv.material3.LocalContentColor.current
    val ring = remember { androidx.compose.ui.graphics.Path() }
    androidx.compose.foundation.Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val baseR = w * 0.41f
        val stroke = w * 0.105f

        // Outer ring morphing smoothly between a circle (morph=0) and an 8-lobed M3E badge (morph=1)
        val steps = 64
        ring.reset()
        val rotRad = Math.toRadians(spin.value.toDouble())
        for (i in 0..steps) {
            val theta = (2.0 * PI * i) / steps
            val lobe = 1.0 + 0.09 * morph * cos(8.0 * (theta - rotRad))
            val r = (baseR * lobe).toFloat()
            val x = cx + r * cos(theta).toFloat()
            val y = cy + r * sin(theta).toFloat()
            if (i == 0) ring.moveTo(x, y) else ring.lineTo(x, y)
        }
        ring.close()
        drawPath(ring, color = tint, style = Stroke(width = stroke, join = StrokeJoin.Round))

        // Stationary "i" dot and stem
        drawCircle(color = tint, radius = stroke * 0.62f, center = Offset(cx, h * 0.30f))
        drawLine(
            color = tint,
            start = Offset(cx, h * 0.47f),
            end = Offset(cx, h * 0.72f),
            strokeWidth = stroke * 1.05f,
            cap = StrokeCap.Round,
        )
    }
}

/** Reusable transparent FreeSail vector sails mark + two-tone wordmark ("Free" white, "Sail" #3D9BFF). */
@Composable
fun FreeSailBrandMark(
    modifier: Modifier = Modifier,
    iconSize: Dp = 34.px,
    iconRadius: Dp = 10.px,
    textSizePx: Int = 18,
    textWeight: Int = 600,
    gap: Dp = 8.px,
) {
    val mainSail = remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(FreeSailPaths.MAIN_SAIL).toPath() }
    val accentSail = remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(FreeSailPaths.ACCENT_SAIL).toPath() }
    val jibSail = remember { androidx.compose.ui.graphics.vector.PathParser().parsePathString(FreeSailPaths.JIB_SAIL).toPath() }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
        androidx.compose.foundation.Canvas(modifier = Modifier.size(iconSize)) {
            val scale = size.minDimension / FreeSailPaths.VIEW_SIZE
            withTransform({
                scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero)
                translate(left = -FreeSailPaths.VIEW_X, top = -FreeSailPaths.VIEW_Y)
            }) {
                drawPath(path = mainSail, color = Color.White)
                drawPath(path = accentSail, color = FsColors.Accent)
                drawPath(path = jibSail, color = Color.White)
            }
        }
        Row {
            Text("Free", style = grotesk(textSizePx, textWeight))
            Text("Sail", style = grotesk(textSizePx, textWeight, FsColors.Accent))
        }
    }
}
/** Non-focusable tonal container (compatibility shim for upstream `glass` modifier). */
fun Modifier.glass(shape: Shape = CardShape, fill: Color = FsColors.SurfaceContainer, border: Color = Color.Transparent): Modifier =
    this.clip(shape).background(fill)

/** Tonal focusable surface compatibility shim for upstream `GlassSurface` call sites. */
@Composable
fun GlassSurface(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    container: Color = FsColors.SurfaceContainerLow,
    focusedContainer: Color = FsColors.SurfaceContainerHigh,
    border: Color = Color.Transparent,
    focusedBorder: Color = FsColors.Accent,
    focusedScale: Float = 1.04f,
    content: @Composable BoxScope.() -> Unit,
) = TonalSurface(
    onClick = onClick,
    modifier = modifier,
    shape = shape,
    container = container,
    focusedContainer = focusedContainer,
    focusedBorder = focusedBorder,
    focusedScale = focusedScale,
    content = content,
)

fun tileColors(name: String): Pair<Color, Color> =
    FsColors.TilePalette[abs(name.lowercase().hashCode() % FsColors.TilePalette.size)]

/** App icon, or a colored letter tile. [radius] defaults to the designs' ~0.29 ratio. */
@Composable
fun AppIcon(url: String?, name: String, size: Dp, modifier: Modifier = Modifier, radius: Dp = size * 0.29f) {
    val (bg, fg) = tileColors(name)
    val letterSize = with(LocalDensity.current) { (size * 0.45f).toSp() }
    Box(modifier.size(size).clip(RoundedCornerShape(radius)).background(bg), contentAlignment = Alignment.Center) {
        Text(name.take(1).uppercase(), style = grotesk(20, color = fg).copy(fontSize = letterSize))
        val src = app.freesail.tv.util.resolveStorageUrl(url, app.freesail.tv.BuildConfig.SUPABASE_URL)
        if (src != null) AsyncImage(model = src, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size))
    }
}

/** "♥ 4,812" with Material icon. */
@Composable
fun Likes(count: Int, sizePx: Int = 16) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size((sizePx + 1).px))
        Text(formatCount(count), style = inter(sizePx, 600, FsColors.Accent))
    }
}

fun workingColor(pct: Double) = if (pct >= 50) FsColors.Working else FsColors.Broken

/** Working/broken indicator with Material icon (green/red strictly here, SPEC §7). */
@Composable
fun WorkingDot(pct: Double?, sizePx: Int = 16) {
    if (pct == null) {
        Text(t(R.string.not_enough_reports_yet), style = inter(sizePx, 400, FsColors.TextFaint))
        return
    }
    val ok = pct >= 50
    val c = workingColor(pct)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = c,
            modifier = Modifier.size((sizePx + 1).px),
        )
        Text(t(R.string.pct_working, pct.toInt()), style = inter(sizePx, 600, c))
    }
}

/** Tonal pill badge for leaderboard rows. */
@Composable
fun WorkingChip(pct: Double?) {
    if (pct == null) {
        Text(t(R.string.no_reports_short), style = FsType.Small.copy(fontWeight = FontWeight(500)))
        return
    }
    val ok = pct >= 50
    val c = workingColor(pct)
    val bg = if (ok) FsColors.WorkingContainer else FsColors.BrokenContainer
    Row(
        Modifier.clip(FsShapes.Pill).background(bg).padding(horizontal = 12.px, vertical = 6.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.px),
    ) {
        Icon(
            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
            contentDescription = null,
            tint = c,
            modifier = Modifier.size(16.px),
        )
        Text(t(R.string.pct_working, pct.toInt()), style = FsType.Small.copy(fontWeight = FontWeight(600), color = c), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Tonal pill status badge (with optional icon) for My Apps & Setup status. */
@Composable
fun FsStatusBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    Row(
        modifier = modifier.clip(FsShapes.Pill).background(containerColor).padding(horizontal = 14.px, vertical = 7.px),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.px),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = contentColor, modifier = Modifier.size(16.px))
        }
        Text(text = text, style = FsType.Small.copy(fontWeight = FontWeight(600), color = contentColor), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Green/red split bar with smooth spring fill. */
@Composable
fun SplitBar(pct: Double?, heightPx: Int, modifier: Modifier = Modifier, single: Boolean = false) {
    val targetFraction = if (pct == null) 0f else (pct / 100.0).toFloat().coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(targetValue = targetFraction, animationSpec = FsMotion.spatial(), label = "splitBar")
    Row(modifier.fillMaxWidth().height(heightPx.px).clip(FsShapes.Pill).background(FsColors.Track)) {
        if (pct == null) return@Row
        if (animatedFraction > 0.001f) {
            Box(Modifier.weight(animatedFraction).fillMaxHeight().background(if (single) workingColor(pct) else FsColors.Working))
        }
        val rem = 1f - animatedFraction
        if (rem > 0.001f) {
            Box(Modifier.weight(rem).fillMaxHeight().background(if (single) Color.Transparent else FsColors.Broken))
        }
    }
}

/** "# Code 40271" with Material tag icon. */
@Composable
fun CodeText(code: String?, sizePx: Int = 16) {
    if (code == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.px)) {
        Icon(Icons.Rounded.Tag, contentDescription = null, tint = FsColors.TextDim, modifier = Modifier.size(sizePx.px))
        Text(code, style = inter(sizePx, 700).copy(letterSpacing = 0.06.em))
    }
}

/** Borderless tonal M3 app tile for Home "Most liked" and Browse/Categories grids. */
@Composable
fun AppTile(name: String, icon: String?, likes: Int, pct: Double?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    TonalSurface(onClick, modifier, shape = FsShapes.Tile) {
        Column(Modifier.padding(14.px), verticalArrangement = Arrangement.spacedBy(8.px)) {
            AppIcon(icon, name, 48.px, radius = 14.px)
            Text(name, style = FsType.CardTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.px)) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(15.px))
                    Text(formatCount(likes), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    pct?.let { "${it.toInt()}%" } ?: "–",
                    style = FsType.Small.copy(fontWeight = FontWeight(500), color = pct?.let(::workingColor) ?: FsColors.TextFaint),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            SplitBar(pct, 4, single = true)
        }
    }
}

/**
 * Aperture / Play Store style 16:9 banner card with title & metadata cleanly underneath.
 * Uses cover artwork when available, falling back to an icon-tinted expressive tonal banner.
 */
@Composable
fun AppBannerCard(
    name: String,
    developer: String,
    icon: String?,
    cover: String?,
    likes: Int,
    pct: Double?,
    modifier: Modifier = Modifier,
    /** [likes] are this week's only, shown as "+12". */
    isPeriodLikes: Boolean = false,
    /** Average stars; null while nobody has rated it. */
    rating: Double? = null,
    onClick: () -> Unit,
) {
    var isFocused by remember { mutableStateOf(false) }
    val resolvedCover = remember(cover) { resolveStorageUrl(cover, BuildConfig.SUPABASE_URL) }
    val (brandTint, _) = remember(name) { tileColors(name) }

    Column(
        modifier = modifier.graphicsLayer { clip = false },
        verticalArrangement = Arrangement.spacedBy(10.px),
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .fsFocusGlow(isFocused, FsShapes.Card)
                .onFocusChanged { isFocused = it.isFocused },
            shape = ClickableSurfaceDefaults.shape(FsShapes.Card),
            colors = ClickableSurfaceDefaults.colors(
                containerColor = FsColors.SurfaceContainerLow,
                focusedContainerColor = FsColors.SurfaceContainerHigh,
                pressedContainerColor = FsColors.SurfaceContainerHigh,
                contentColor = FsColors.Text,
                focusedContentColor = FsColors.Text,
            ),
            border = ClickableSurfaceDefaults.border(
                border = Border.None,
                focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Card),
                pressedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Card),
            ),
            scale = ClickableSurfaceDefaults.scale(focusedScale = 1.06f, pressedScale = 0.97f),
        ) {
            Box(Modifier.fillMaxSize()) {
                if (resolvedCover != null) {
                    AsyncImage(
                        model = resolvedCover,
                        contentDescription = name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        lerp(FsColors.SurfaceContainer, brandTint, 0.28f),
                                        FsColors.SurfaceContainerLow,
                                    ),
                                ),
                            ),
                    )
                    AppIcon(
                        url = icon,
                        name = name,
                        size = 64.px,
                        radius = 18.px,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                if (pct != null) {
                    val ok = pct >= 50
                    Row(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.px)
                            .clip(FsShapes.Pill)
                            .background(if (ok) FsColors.WorkingContainer else FsColors.BrokenContainer)
                            .padding(horizontal = 10.px, vertical = 5.px),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.px),
                    ) {
                        Icon(
                            if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = workingColor(pct),
                            modifier = Modifier.size(15.px),
                        )
                        Text("${pct.toInt()}%", style = FsType.Small.copy(fontWeight = FontWeight(700), color = workingColor(pct)), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Column(Modifier.padding(horizontal = 4.px), verticalArrangement = Arrangement.spacedBy(4.px)) {
            Text(
                text = name,
                style = FsType.CardTitle.copy(color = if (isFocused) Color.White else FsColors.Text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.px),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = developer.ifBlank { " " },
                    style = FsType.Small.copy(color = FsColors.TextDim),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                RatingLabel(rating)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.px)) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(15.px))
                    Text(formatLikesLabel(likes, isPeriodLikes), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Accent), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Top navigation tabs — Play Store layout, clean text labels, focus-to-switch. */
enum class Tab(@StringRes val label: Int) {
    Home(R.string.tab_home),
    Apps(R.string.tab_apps),
    Charts(R.string.tab_leaderboard),
    MyApps(R.string.tab_myapps),
}

internal enum class TopBarFocusTarget {
    Tab,
    Search,
    Code,
    Settings,
    Post,
}

internal fun resolveTopBarFocusTarget(
    current: Tab?,
    searchSelected: Boolean,
    codeSelected: Boolean,
    settingsSelected: Boolean,
    postSelected: Boolean,
): TopBarFocusTarget = when {
    current != null -> TopBarFocusTarget.Tab
    searchSelected -> TopBarFocusTarget.Search
    codeSelected -> TopBarFocusTarget.Code
    settingsSelected -> TopBarFocusTarget.Settings
    postSelected -> TopBarFocusTarget.Post
    else -> TopBarFocusTarget.Tab
}

/**
 * Play Store inspired TopBar built on native [TabRow] + [Tab] + animated [FsPillIndicator].
 * Focus moves seamlessly between text tabs and switches active pages immediately.
 */
@Composable
fun TopBar(
    current: Tab?,
    onSelect: (Tab) -> Unit,
    onSearch: () -> Unit = {},
    searchSelected: Boolean = false,
    onCode: () -> Unit,
    codeSelected: Boolean,
    onPost: () -> Unit,
    postSelected: Boolean,
    onSettings: () -> Unit,
    settingsSelected: Boolean,
    updateReady: Boolean,
    overlay: Boolean = false,
    onTopBarFocusChanged: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val downTargets = LocalDownTargets.current
    val activeScreenKey = LocalScreenKey.current
    val downTarget = downTargets[activeScreenKey]
    val upTarget = LocalTopBarFocus.current
    val upTargetOwner = resolveTopBarFocusTarget(
        current = current,
        searchSelected = searchSelected,
        codeSelected = codeSelected,
        settingsSelected = settingsSelected,
        postSelected = postSelected,
    )
    val trackFill = if (overlay) FsColors.Background.copy(alpha = 0.64f) else FsColors.SurfaceContainer
    val inactiveTabFill = if (overlay) FsColors.PrimaryContainer.copy(alpha = 0.90f) else FsColors.PrimaryContainer
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 60.px)
            .onFocusChanged { onTopBarFocusChanged(it.hasFocus) }
            .focusProperties { downTarget?.let { down = it } },
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val selectedIdx = when {
            searchSelected -> 0
            current != null -> current.ordinal + 1
            else -> 1
        }
        val tabRowFocus = remember { FocusRequester() }
        var focusedTabIndex by remember { mutableIntStateOf(selectedIdx) }
        var tabRowHasFocus by remember { mutableStateOf(false) }
        var lastSelectedByTabRow by remember { mutableStateOf<Tab?>(null) }
        LaunchedEffect(current) {
            val selectedByTabRow = lastSelectedByTabRow
            if (selectedByTabRow != null) {
                if (current == selectedByTabRow) lastSelectedByTabRow = null
                return@LaunchedEffect
            }
            if (tabRowHasFocus && current != null && focusedTabIndex != current.ordinal + 1) {
                yield()
                if (tabRowHasFocus && lastSelectedByTabRow == null && focusedTabIndex != current.ordinal + 1) {
                    runCatching { tabRowFocus.requestFocus() }
                }
            }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(24.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FreeSailBrandMark(iconSize = 36.px, textSizePx = 19)
            Box(
                Modifier
                    .tonalCard(FsShapes.Pill, trackFill)
                    .padding(horizontal = 8.px, vertical = 6.px),
            ) {
            TabRow(
                selectedTabIndex = selectedIdx,
                modifier = Modifier
                    .onFocusChanged { tabRowHasFocus = it.hasFocus }
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown) {
                            val target = downTargets[activeScreenKey]
                            if (target != null && runCatching { target.requestFocus() }.getOrDefault(false)) {
                                return@onPreviewKeyEvent true
                            }
                        }
                        false
                    }
                    .focusRestorer(tabRowFocus),
                separator = { Spacer(Modifier.width(6.px)) },
                indicator = { tabPositions, doesTabRowHaveFocus ->
                    val indicatorIdx = when {
                        doesTabRowHaveFocus -> focusedTabIndex
                        searchSelected || current != null -> selectedIdx
                        else -> -1
                    }
                    if (indicatorIdx >= 0) {
                        tabPositions.getOrNull(indicatorIdx)?.let { pos ->
                            FsPillIndicator(
                                currentTabPosition = pos,
                                doesTabRowHaveFocus = doesTabRowHaveFocus,
                                activeColor = FsColors.Text,
                                inactiveColor = inactiveTabFill,
                            )
                        }
                    }
                },
            ) {
                val attachSearchUp = upTarget != null && upTargetOwner == TopBarFocusTarget.Search
                Tab(
                    selected = searchSelected,
                    onFocus = {
                        focusedTabIndex = 0
                        if (tabRowHasFocus && current != null && !searchSelected) {
                            onSearch()
                        }
                    },
                    onClick = onSearch,
                    modifier = Modifier
                        .then(if (searchSelected) Modifier.focusRequester(tabRowFocus) else Modifier)
                        .then(if (attachSearchUp) Modifier.focusRequester(upTarget) else Modifier)
                        .focusProperties { downTarget?.let { down = it } },
                    colors = TabDefaults.pillIndicatorTabColors(
                        contentColor = FsColors.TextNav,
                        inactiveContentColor = FsColors.TextNav,
                        selectedContentColor = FsColors.OnPrimaryContainer,
                        focusedContentColor = FsColors.Background,
                        focusedSelectedContentColor = FsColors.Background,
                    ),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 22.px, vertical = 13.px),
                        horizontalArrangement = Arrangement.spacedBy(8.px),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            modifier = Modifier.size(22.px),
                        )
                        Text(
                            text = t(R.string.tab_search),
                            style = FsType.Heading.copy(fontWeight = FontWeight(if (searchSelected) 600 else 500), color = Color.Unspecified),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Tab.entries.forEach { tab ->
                    val tabIndex = tab.ordinal + 1
                    val selected = tab == current
                    val isFallbackTab = !searchSelected && tabIndex == selectedIdx
                    val attachUpTarget = upTarget != null && upTargetOwner == TopBarFocusTarget.Tab && isFallbackTab
                    Tab(
                        selected = selected,
                        onFocus = {
                            focusedTabIndex = tabIndex
                            if (tabRowHasFocus && (searchSelected || current != null) && current != tab) {
                                lastSelectedByTabRow = tab
                                onSelect(tab)
                            }
                        },
                        onClick = {
                            if (current != tab) lastSelectedByTabRow = tab
                            onSelect(tab)
                        },
                        modifier = Modifier
                            .then(if (isFallbackTab) Modifier.focusRequester(tabRowFocus) else Modifier)
                            .then(if (attachUpTarget) Modifier.focusRequester(upTarget) else Modifier)
                            .focusProperties { downTarget?.let { down = it } },
                        colors = TabDefaults.pillIndicatorTabColors(
                            contentColor = FsColors.TextNav,
                            inactiveContentColor = FsColors.TextNav,
                            selectedContentColor = FsColors.OnPrimaryContainer,
                            focusedContentColor = FsColors.Background,
                            focusedSelectedContentColor = FsColors.Background,
                        ),
                    ) {
                        Text(
                            text = t(tab.label),
                            style = FsType.Heading.copy(fontWeight = FontWeight(if (selected) 600 else 500), color = Color.Unspecified),
                            modifier = Modifier.padding(horizontal = 24.px, vertical = 13.px),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.px),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FsButton(
                text = t(R.string.tab_code),
                onClick = onCode,
                modifier = Modifier
                    .then(if (upTarget != null && upTargetOwner == TopBarFocusTarget.Code) Modifier.focusRequester(upTarget) else Modifier)
                    .focusProperties { downTarget?.let { down = it } },
                kind = ButtonKind.Secondary,
                selected = codeSelected,
                compact = true,
                icon = Icons.Rounded.Dialpad,
                padH = 16,
            )

            Box {
                IconButton(
                    onClick = onSettings,
                    modifier = Modifier
                        .size(44.px)
                        .then(if (upTarget != null && upTargetOwner == TopBarFocusTarget.Settings) Modifier.focusRequester(upTarget) else Modifier)
                        .focusProperties { downTarget?.let { down = it } },
                    shape = IconButtonDefaults.shape(CircleShape),
                    colors = IconButtonDefaults.colors(
                        containerColor = if (settingsSelected) FsColors.PrimaryContainer else trackFill,
                        contentColor = if (settingsSelected) FsColors.OnPrimaryContainer else FsColors.TextNav,
                        focusedContainerColor = FsColors.Text,
                        focusedContentColor = FsColors.Background,
                    ),
                    border = IconButtonDefaults.border(
                        border = if (updateReady && !settingsSelected) Border(BorderStroke(Hairline * 1.5f, FsColors.Accent), shape = CircleShape) else Border.None,
                        focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = CircleShape),
                    ),
                    scale = IconButtonDefaults.scale(focusedScale = 1.06f),
                ) {
                    Icon(Icons.Rounded.Settings, contentDescription = t(R.string.nav_settings), modifier = Modifier.size(20.px))
                }
                if (updateReady) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(2.px)
                            .size(9.px)
                            .clip(CircleShape)
                            .background(FsColors.Accent),
                    )
                }
            }

            FsButton(
                text = t(R.string.nav_post),
                onClick = onPost,
                modifier = Modifier
                    .then(if (upTarget != null && upTargetOwner == TopBarFocusTarget.Post) Modifier.focusRequester(upTarget) else Modifier)
                    .focusProperties { downTarget?.let { down = it } },
                kind = ButtonKind.Primary,
                selected = postSelected,
                compact = true,
                icon = Icons.Rounded.Add,
                padH = 18,
            )
        }
    }
}

/** Expressive spring pill indicator so tab focus glides cleanly without lag. */
@Composable
private fun FsPillIndicator(
    currentTabPosition: DpRect,
    doesTabRowHaveFocus: Boolean,
    activeColor: Color,
    inactiveColor: Color,
) {
    val width by animateDpAsState(currentTabPosition.width, FsMotion.pillSpring(), label = "pillW")
    val leftOffset by animateDpAsState(currentTabPosition.left, FsMotion.pillSpring(), label = "pillL")
    val pillColor by animateColorAsState(if (doesTabRowHaveFocus) activeColor else inactiveColor, FsMotion.timed(110), label = "pillC")
    Box(
        Modifier
            .fillMaxWidth()
            .wrapContentSize(Alignment.BottomStart)
            .offset { IntOffset(x = leftOffset.roundToPx(), y = currentTabPosition.top.roundToPx()) }
            .width(width)
            .height(currentTabPosition.height)
            .background(color = pillColor, shape = FsShapes.Pill)
            .zIndex(-1f),
    )
}

/** Native M3 pill TabRow for segmented selections (e.g. Charts period filter), switching on focus. */
@Composable
fun <T> Segmented(
    options: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    onFocusSelect: (T) -> Unit = onSelect,
) {
    val selectedIdx = options.indexOf(selected).coerceAtLeast(0)
    Box(
        Modifier
            .tonalCard(FsShapes.Pill, FsColors.SurfaceContainer)
            .padding(horizontal = 5.px, vertical = 4.px),
    ) {
        TabRow(
            selectedTabIndex = selectedIdx,
            modifier = Modifier.focusRestorer(),
            separator = { Spacer(Modifier.width(4.px)) },
            indicator = { tabPositions, doesTabRowHaveFocus ->
                tabPositions.getOrNull(selectedIdx)?.let { pos ->
                    FsPillIndicator(
                        currentTabPosition = pos,
                        doesTabRowHaveFocus = doesTabRowHaveFocus,
                        activeColor = FsColors.Accent,
                        inactiveColor = FsColors.PrimaryContainer,
                    )
                }
            },
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Tab(
                    selected = isSelected,
                    onFocus = { onFocusSelect(option) },
                    onClick = { onSelect(option) },
                    colors = TabDefaults.pillIndicatorTabColors(
                        contentColor = FsColors.TextNav,
                        inactiveContentColor = FsColors.TextNav,
                        selectedContentColor = FsColors.OnPrimaryContainer,
                        focusedContentColor = FsColors.OnAccent,
                        focusedSelectedContentColor = FsColors.OnAccent,
                    ),
                ) {
                    Text(
                        label(option),
                        style = FsType.Small.copy(fontWeight = FontWeight(if (isSelected) 700 else 500), color = Color.Unspecified),
                        modifier = Modifier.padding(horizontal = 14.px, vertical = 7.px),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
fun Message(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 48.px).padding(48.px), contentAlignment = Alignment.Center) {
        Text(text, style = FsType.Body, maxLines = 3, overflow = TextOverflow.Ellipsis)
    }
}

/** A focusable recovery action (primary CTA, suggestion chip, or navigation shortcut). */
data class RecoveryAction(
    val label: String,
    val icon: ImageVector? = null,
    val onClick: () -> Unit,
)

/** Configuration for [FsRecoverySurface]. */
data class RecoveryConfig(
    val icon: ImageVector,
    val title: String,
    val body: String,
    val primaryAction: RecoveryAction,
    val alternativesTitle: String = "",
    val chips: List<RecoveryAction> = emptyList(),
    val shortcuts: List<RecoveryAction> = emptyList(),
    val isError: Boolean = false,
    val autoFocusPrimary: Boolean = true,
    val registerTopBarDownTarget: Boolean = autoFocusPrimary,
    val upToTopBar: Boolean = true,
)

/**
 * Material 3 Expressive 60/40 split-panel recovery surface for empty and error states.
 * Left (60%): elevated tonal diagnostic card with circular icon badge, headline, body, and primary CTA.
 * Right (40%): deeper tonal alternatives panel with focusable chips and full-width shortcut rows.
 */
@Composable
fun FsRecoverySurface(
    config: RecoveryConfig,
    modifier: Modifier = Modifier,
    primaryFocus: FocusRequester = remember { FocusRequester() },
) {
    val topBarHasFocus = LocalTopBarHasFocus.current
    val firstRightFocus = remember { FocusRequester() }
    val hasAlternatives = config.chips.isNotEmpty() || config.shortcuts.isNotEmpty()

    LaunchedEffect(config.title, config.autoFocusPrimary) {
        // Never out of the top bar: someone may be moving along it, past this page.
        if (config.autoFocusPrimary && !topBarHasFocus.value) {
            runCatching { primaryFocus.requestFocus() }
        }
    }

    val iconBg = if (config.isError) FsColors.DestructiveContainer else FsColors.PrimaryContainer
    val iconTint = if (config.isError) FsColors.OnDestructiveContainer else FsColors.Accent

    val primaryMod = Modifier
        .focusRequester(primaryFocus)
        .then(if (config.registerTopBarDownTarget) Modifier.topBarDownTarget(primaryFocus) else Modifier)
        .then(if (config.upToTopBar) Modifier.upToTopBar() else Modifier)
        .then(if (hasAlternatives) Modifier.focusProperties { right = firstRightFocus } else Modifier)

    if (!hasAlternatives) {
        Box(
            modifier.fillMaxSize().padding(bottom = FsSpacing.Lg),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                Modifier
                    .widthIn(max = 680.px)
                    .fillMaxWidth()
                    .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
                    .padding(horizontal = 40.px, vertical = 36.px),
                verticalArrangement = Arrangement.spacedBy(20.px),
            ) {
                Box(
                    Modifier.size(72.px).clip(CircleShape).background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(config.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(36.px))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                    Text(
                        config.title,
                        style = grotesk(34, 700, FsColors.Text, tracking = -0.02f, lineHeight = 1.15f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (config.body.isNotEmpty()) Text(
                        config.body,
                        style = inter(17, 400, FsColors.TextDim, lineHeight = 1.45f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.padding(top = 8.px)) {
                    FsButton(
                        text = config.primaryAction.label,
                        onClick = config.primaryAction.onClick,
                        modifier = primaryMod,
                        kind = ButtonKind.Primary,
                        icon = config.primaryAction.icon,
                    )
                }
            }
        }
        return
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = FsSpacing.Lg),
        horizontalArrangement = Arrangement.spacedBy(24.px),
    ) {
        // Left column (60%): primary diagnostic tonal card
        Column(
            modifier = Modifier
                .weight(0.6f)
                .fillMaxHeight()
                .tonalCard(FsShapes.Hero, FsColors.SurfaceContainer)
                .padding(horizontal = 40.px, vertical = 36.px),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(24.px)) {
                Box(
                    Modifier.size(72.px).clip(CircleShape).background(iconBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(config.icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(36.px))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                    Text(
                        config.title,
                        style = grotesk(34, 700, FsColors.Text, tracking = -0.02f, lineHeight = 1.15f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (config.body.isNotEmpty()) Text(
                        config.body,
                        style = inter(17, 400, FsColors.TextDim, lineHeight = 1.45f),
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            FsButton(
                text = config.primaryAction.label,
                onClick = config.primaryAction.onClick,
                modifier = primaryMod,
                kind = ButtonKind.Primary,
                icon = config.primaryAction.icon,
            )
        }

        // Right column (40%): deeper tonal alternatives panel
        Column(
            modifier = Modifier
                .weight(0.4f)
                .fillMaxHeight()
                .tonalCard(FsShapes.Hero, FsColors.SurfaceContainerLow)
                .padding(28.px),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(18.px)) {
                Text(
                    config.alternativesTitle.ifBlank { t(R.string.recovery_try_instead) },
                    style = grotesk(22, 700, FsColors.Text),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                if (config.chips.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                        config.chips.chunked(2).forEachIndexed { rowIdx, rowChips ->
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.px),
                            ) {
                                rowChips.forEachIndexed { colIdx, chip ->
                                    val isFirstRight = rowIdx == 0 && colIdx == 0
                                    val chipMod = Modifier
                                        .weight(1f)
                                        .then(if (isFirstRight) Modifier.focusRequester(firstRightFocus) else Modifier)
                                        .then(if (colIdx == 0) Modifier.focusProperties { left = primaryFocus } else Modifier)
                                        .then(if (rowIdx == 0 && config.upToTopBar) Modifier.upToTopBar() else Modifier)
                                    TonalSurface(
                                        onClick = chip.onClick,
                                        modifier = chipMod,
                                        shape = FsShapes.Pill,
                                        container = FsColors.SurfaceContainerHigh,
                                        focusedContainer = FsColors.SurfaceContainerHighest,
                                        focusedScale = 1.05f,
                                    ) {
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.px, vertical = 13.px),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.px),
                                        ) {
                                            chip.icon?.let { ic ->
                                                Icon(
                                                    ic,
                                                    contentDescription = null,
                                                    tint = FsColors.Accent,
                                                    modifier = Modifier.size(18.px),
                                                )
                                            }
                                            Text(
                                                chip.label,
                                                style = FsType.Button.copy(color = FsColors.Text),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                if (rowChips.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            if (config.shortcuts.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.px)) {
                    config.shortcuts.forEachIndexed { index, shortcut ->
                        val isFirstRight = config.chips.isEmpty() && index == 0
                        val rowMod = Modifier
                            .fillMaxWidth()
                            .then(if (isFirstRight) Modifier.focusRequester(firstRightFocus) else Modifier)
                            .focusProperties { left = primaryFocus }
                            .then(if (isFirstRight && config.upToTopBar) Modifier.upToTopBar() else Modifier)
                        TonalSurface(
                            onClick = shortcut.onClick,
                            modifier = rowMod,
                            shape = FsShapes.Pill,
                            container = FsColors.SurfaceContainerHigh,
                            focusedContainer = FsColors.SurfaceContainerHighest,
                            focusedScale = 1.03f,
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.px, vertical = 14.px),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.px),
                                ) {
                                    shortcut.icon?.let { ic ->
                                        Icon(
                                            ic,
                                            contentDescription = null,
                                            tint = FsColors.Accent,
                                            modifier = Modifier.size(20.px),
                                        )
                                    }
                                    Text(
                                        shortcut.label,
                                        style = inter(16, 500, FsColors.Text),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = FsColors.TextDim,
                                    modifier = Modifier.size(22.px),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Subtle tonal skeleton pulse for loading states; still when animations are off. */
@Composable
fun FsSkeletonBox(modifier: Modifier = Modifier, shape: Shape = FsShapes.Media) {
    if (FsMotion.reduced) {
        Box(modifier.clip(shape).background(FsColors.SkeletonHighlight))
        return
    }
    val transition = rememberInfiniteTransition(label = "skeleton")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FsMotion.Emphasized),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeletonPulse",
    )
    val color = lerp(FsColors.SkeletonBase, FsColors.SkeletonHighlight, pulse)
    Box(modifier.clip(shape).background(color))
}

@Composable
fun FsLoadingGrid(columns: Int, count: Int, itemHeight: Dp = 152.px, modifier: Modifier = Modifier) {
    val rows = (count + columns - 1) / columns
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().padding(
                start = FsSpacing.FocusSafePadding,
                top = FsSpacing.FocusSafePadding,
                end = FsSpacing.FocusSafePadding,
                bottom = 10.px,
            ),
            verticalArrangement = Arrangement.spacedBy(22.px),
        ) {
            repeat(rows) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.px)) {
                    repeat(columns) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.px)) {
                            FsSkeletonBox(Modifier.fillMaxWidth().aspectRatio(16f / 9f), shape = FsShapes.Card)
                            FsSkeletonBox(Modifier.width(140.px).height(16.px), shape = FsShapes.Small)
                            FsSkeletonBox(Modifier.width(96.px).height(12.px), shape = FsShapes.Small)
                        }
                    }
                }
            }
        }
        FsContainedLoadingIndicator(Modifier.align(Alignment.Center))
    }
}

@Composable
fun FsLoadingList(count: Int, itemHeight: Dp = 76.px, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.px, vertical = 8.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            repeat(count) {
                FsSkeletonBox(Modifier.fillMaxWidth().height(itemHeight), shape = FsShapes.Tile)
            }
        }
        FsContainedLoadingIndicator(Modifier.align(Alignment.Center))
    }
}

/** Shared modal dialog shell using M3 high tonal surface (no harsh border). */
@Composable
fun FsDialogShell(
    onDismissRequest: () -> Unit,
    width: Dp = 980.px,
    content: @Composable RowScope.() -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, FsMotion.fastEffects(), label = "dialogAlpha")
    val scale by animateFloatAsState(if (visible) 1f else 0.96f, FsMotion.spatial(), label = "dialogScale")

    Dialog(onDismissRequest = onDismissRequest, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(FsColors.Scrim.copy(alpha = 0.78f * alpha)),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                Modifier
                    .width(width)
                    .graphicsLayer {
                        this.alpha = alpha
                        scaleX = scale
                        scaleY = scale
                    }
                    .tonalCard(FsShapes.Dialog, FsColors.SurfaceContainer)
                    .padding(40.px),
                horizontalArrangement = Arrangement.spacedBy(40.px),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

// Not static: these change on every page change, and a static one would rebuild the page that is fading out.
val LocalReturnFocus = compositionLocalOf { mutableStateOf<String?>(null) }
val LocalDownTargets = staticCompositionLocalOf<MutableMap<String, FocusRequester>> { mutableStateMapOf() }
val LocalScreenKey = compositionLocalOf { "root" }
val LocalTopBarFocus = staticCompositionLocalOf<FocusRequester?> { null }
val LocalTopBarHasFocus = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(false) }

/**
 * Pure state machine for [Modifier.focusSlot]: remembers whether a dynamic action
 * container held focus before a state key transition so focus is restored to the
 * replacement control only when the user was already inside that container.
 */
internal class FocusSlotState(initialKey: Any?) {
    var hasFocus: Boolean = false
        private set
    var lastKey: Any? = initialKey
        private set
    var pendingRestore: Boolean = false
        private set

    fun onFocusChanged(focused: Boolean) {
        hasFocus = focused
        if (focused) pendingRestore = false
    }

    fun onKeyChanged(newKey: Any?) {
        if (newKey == lastKey) return
        if (hasFocus) pendingRestore = true
        lastKey = newKey
    }

    fun onTopBarFocusChanged(topBarFocused: Boolean) {
        if (topBarFocused) pendingRestore = false
    }

    fun consumeRestore(succeeded: Boolean) {
        if (succeeded) pendingRestore = false
    }
}

/**
 * Tracks whether focus sits inside a dynamic action container via [onFocusChanged].
 * When [stateKey] changes while this container holds focus, restores focus to [target]
 * as soon as it is on screen; never steals focus from [TopBar] or other regions.
 */
@Composable
fun Modifier.focusSlot(stateKey: Any?, target: FocusRequester): Modifier {
    val topBarHasFocus = LocalTopBarHasFocus.current
    val state = remember { FocusSlotState(stateKey) }
    state.onKeyChanged(stateKey)

    LaunchedEffect(topBarHasFocus.value) {
        state.onTopBarFocusChanged(topBarHasFocus.value)
    }

    LaunchedEffect(stateKey) {
        // The new control may not be on screen yet, and a refused request is not an error: ask until it has focus.
        if (!state.pendingRestore || topBarHasFocus.value) return@LaunchedEffect
        state.consumeRestore(target.requestWhenReady())
    }

    return this.onFocusChanged { state.onFocusChanged(it.hasFocus) }
}

@Composable
fun Modifier.upToTopBar(): Modifier {
    val upTarget = LocalTopBarFocus.current ?: return this
    return this.focusProperties { up = upTarget }
}

/** Up from the top of this part of a page goes to [target], not to whatever is nearest above. */
fun Modifier.upExit(target: FocusRequester?): Modifier = if (target == null) this else this
    .focusProperties { onExit = { if (requestedFocusDirection == FocusDirection.Up) target.requestFocus() } }
    .focusGroup()

@Composable
fun Modifier.topBarDownTarget(existing: FocusRequester? = null): Modifier {
    val targets = LocalDownTargets.current
    val key = LocalScreenKey.current
    val requester = existing ?: remember { FocusRequester() }
    DisposableEffect(targets, key, requester) {
        targets[key] = requester
        onDispose {
            if (targets[key] === requester) targets.remove(key)
        }
    }
    return if (existing != null) this else this.focusRequester(requester)
}

/**
 * Around a page's content. Only the page being shown sees [returnFocus]: one that is
 * fading out still has the card that was just opened, and would use the note up at once.
 */
@Composable
internal fun ReturnFocusScope(showing: Boolean, returnFocus: MutableState<String?>, content: @Composable () -> Unit) {
    val none = remember { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalReturnFocus provides (if (showing) returnFocus else none), content = content)
}

/** Asks for focus, waiting a few frames for the target to be on screen. False if it never was. */
internal suspend fun FocusRequester.requestWhenReady(frames: Int = 10): Boolean {
    repeat(frames) {
        // False when refused, an exception when the target isn't on screen yet.
        if (runCatching { requestFocus(FocusDirection.Enter) }.getOrDefault(false)) return true
        withFrameNanos { }
    }
    return false
}

@Composable
fun Modifier.returnFocusTarget(key: String): Modifier {
    val target = LocalReturnFocus.current
    val requester = remember { FocusRequester() }
    LaunchedEffect(target, target.value) {
        if (target.value == key) {
            yield()
            if (requester.requestWhenReady()) target.value = null
        }
    }
    return this.focusRequester(requester)
}

/** The card that was opened is no longer here ([gone]): focus goes where Down from the top bar would. */
@Composable
internal fun ReturnFocusFallback(gone: Boolean) {
    val target = LocalReturnFocus.current
    val downTargets = LocalDownTargets.current
    val key = LocalScreenKey.current
    LaunchedEffect(gone) {
        if (!gone) return@LaunchedEffect
        repeat(10) {
            if (downTargets[key]?.requestWhenReady(frames = 1) == true) {
                target.value = null
                return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }
}

/**
 * The text part of a dialog. When it is too long to fit it scrolls with Up and Down while it has
 * focus, and at its end Down goes on to the button below. The edges fade where there is more.
 */
@Composable
internal fun DialogBody(
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val scrolls = scroll.maxValue in 1 until Int.MAX_VALUE // MAX_VALUE: not measured yet
    var focused by remember { mutableStateOf(false) }
    var heading by remember { mutableIntStateOf(0) } // where the last press is scrolling to, so quick presses add up
    val step = with(LocalDensity.current) { 110.px.roundToPx() }
    fun move(by: Int): Boolean {
        val from = if (scroll.isScrollInProgress) heading else scroll.value
        val to = (from + by).coerceIn(0, scroll.maxValue)
        if (to == from) return false
        heading = to
        scope.launch { scroll.animateScrollTo(to, FsMotion.spatial()) }
        return true
    }
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!focused) return@drawBehind
                val out = 8.px.toPx() // around the text, which keeps its place
                drawRoundRect(
                    FsColors.Accent, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out),
                    CornerRadius(12.px.toPx()), style = Stroke(FocusBorder.toPx()),
                )
            }
            .heightIn(max = 320.px)
            .onFocusChanged { focused = it.isFocused }
            .onPreviewKeyEvent { e ->
                if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (e.key) {
                    Key.DirectionDown -> move(step)
                    Key.DirectionUp -> move(-step)
                    else -> false
                }
            }
            .focusable(enabled = scrolls)
            .drawWithContent {
                drawContent()
                val fade = 32.px.toPx()
                val solid = FsColors.SurfaceContainer // the dialog's own color
                if (scroll.canScrollForward) drawRect(Brush.verticalGradient(listOf(solid.copy(alpha = 0f), solid), size.height - fade, size.height), Offset(0f, size.height - fade))
                if (scroll.canScrollBackward) drawRect(Brush.verticalGradient(listOf(solid, solid.copy(alpha = 0f)), 0f, fade), size = Size(size.width, fade))
            }
            .verticalScroll(scroll),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** A column that shows its items from the top while they fit whole, and leaves out the rest. */
@Composable
internal fun WholeItems(gap: Dp, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val items = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)) }
        var y = 0
        val tops = items.map { item -> y.also { y += item.height + gap.roundToPx() } }
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else (y - gap.roundToPx()).coerceAtLeast(0)
        layout(constraints.maxWidth, height) {
            items.zip(tops).takeWhile { (item, top) -> top + item.height <= height }.forEach { (item, top) -> item.placeRelative(0, top) }
        }
    }
}

/**
 * [top], [flexible] and [bottom] under each other, with [bottom] always whole. When there is too
 * little height, [flexible] (one item) gets what is left, and then the items of [top] go, last one first.
 */
@Composable
internal fun KeepLast(modifier: Modifier, gap: Dp, flexible: @Composable () -> Unit, top: @Composable () -> Unit, bottom: @Composable () -> Unit) {
    Layout(listOf(top, flexible, bottom), modifier.fillMaxWidth()) { (tops, flexibles, bottoms), constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0, maxHeight = Constraints.Infinity)
        val space = gap.roundToPx()
        val last = bottoms.map { it.measure(loose) }
        val lastHeight = last.sumOf { it.height }
        val height = constraints.maxHeight
        var y = 0
        val first = tops.map { it.measure(loose) }.takeWhile { p -> (y + p.height + space + lastHeight <= height).also { fits -> if (fits) y += p.height + space } }
        val middle = flexibles.single().measure(loose.copy(maxHeight = (height - y - space - lastHeight).coerceAtLeast(0)))
        layout(constraints.maxWidth, height) {
            var at = 0
            first.forEach { it.placeRelative(0, at); at += it.height + space }
            middle.placeRelative(0, at)
            at = height - lastHeight
            last.forEach { it.placeRelative(0, at); at += it.height }
        }
    }
}
