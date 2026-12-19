package app.freesail.tv.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.util.t
import kotlinx.coroutines.delay

/** Has this TV seen the welcome screen? ("Reset app data" clears it, like everything else.) */
object Welcome {
    private fun prefs(context: Context) = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    fun seen(context: Context): Boolean = prefs(context).getBoolean("welcomed", false)
    fun markSeen(context: Context) = prefs(context).edit().putBoolean("welcomed", true).apply()
}

@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(50); runCatching { focus.requestFocus() } }
    val finish = { Welcome.markSeen(context); onDone() }

    Row(
        Modifier.fillMaxSize().background(FsColors.Background).padding(horizontal = 96.px, vertical = 56.px),
        horizontalArrangement = Arrangement.spacedBy(64.px),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(FsSpacing.Lg)) {
            FreeSailBrandMark(iconSize = 48.px, iconRadius = 12.px, textSizePx = 26, textWeight = 700, gap = 14.px)
            Text(t(R.string.tagline), style = grotesk(44, 700, tracking = -0.02f, lineHeight = 1.08f))
            Column(verticalArrangement = Arrangement.spacedBy(18.px), modifier = Modifier.widthIn(max = 760.px)) {
                Point(Icons.Rounded.Explore, t(R.string.point1_title), t(R.string.point1_text))
                Point(Icons.Rounded.Verified, t(R.string.point2_title), t(R.string.point2_text))
                Point(Icons.Rounded.DownloadDone, t(R.string.point3_title), t(R.string.point3_text))
            }
            Text(
                t(R.string.no_hosting),
                style = FsType.Small,
            )
        }

        Column(
            Modifier.width(500.px).tonalCard(FsShapes.Hero, FsColors.SurfaceContainer).padding(36.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.px)) {
                Icon(Icons.Rounded.Security, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(18.px))
                Text(t(R.string.one_setting), style = FsType.Eyebrow)
            }
            Text(t(R.string.let_install), style = grotesk(32, 700, tracking = -0.01f))
            Text(t(R.string.let_install_text), style = FsType.Body)
            if (allowed) {
                FsStatusBadge(t(R.string.can_install), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, icon = Icons.Rounded.CheckCircle)
            } else {
                Text(t(R.string.do_later), style = FsType.Small)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), modifier = Modifier.padding(top = 6.px)) {
                FsButton(
                    text = if (allowed) t(R.string.start_browsing) else t(R.string.allow_installs),
                    onClick = { if (allowed) finish() else UnknownSources.openSettings(context) },
                    modifier = Modifier.focusRequester(focus),
                    kind = ButtonKind.Primary,
                    icon = if (allowed) Icons.AutoMirrored.Rounded.ArrowForward else Icons.Rounded.Security,
                )
                if (!allowed) FsButton(t(R.string.later), finish)
            }
        }
    }
}

@Composable
private fun Point(icon: ImageVector, title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Md), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.padding(top = 2.px).size(34.px).clip(CircleShape).background(FsColors.PrimaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = FsColors.OnPrimaryContainer, modifier = Modifier.size(18.px))
        }
        Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Xxs)) {
            Text(title, style = FsType.Heading.copy(fontWeight = FontWeight(700)))
            Text(text, style = inter(16, 400, FsColors.TextDim, lineHeight = 1.4f))
        }
    }
}
