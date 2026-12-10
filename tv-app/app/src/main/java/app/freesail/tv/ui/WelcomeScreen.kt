package app.freesail.tv.ui

import android.content.Context
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.install.UnknownSources
import kotlinx.coroutines.delay

/** Has this TV seen the welcome screen? ("Reset app data" clears it, like everything else.) */
object Welcome {
    private fun prefs(context: Context) = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    fun seen(context: Context): Boolean = prefs(context).getBoolean("welcomed", false)
    fun markSeen(context: Context) = prefs(context).edit().putBoolean("welcomed", true).apply()
}

/**
 * First launch only: what FreeSail is, and the one Android setting it needs.
 * Allowing installs here is optional; the app asks again at the first Install.
 */
@Composable
fun WelcomeScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    // The setting is changed in Android's own screen: re-read it when we come back.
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(24.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                Image(painterResource(R.drawable.fs_sails), null, Modifier.size(48.px).clip(RoundedCornerShape(12.px)).background(Color.Black))
                Text("FreeSail", style = grotesk(26, 700))
            }
            Text("Apps for your TV, picked by the people who use them", style = grotesk(46, 700, tracking = -0.02f, lineHeight = 1.08f))
            Column(verticalArrangement = Arrangement.spacedBy(18.px), modifier = Modifier.widthIn(max = 760.px)) {
                Point("Find apps", "See what's popular this week, or type the short code you saw online.")
                Point("Know before you install", "People say whether an app works on their TV, and what to watch out for.")
                Point("Install with one press", "Every download is checked against the file that was posted before it installs.")
            }
            Text(
                "FreeSail lists and installs apps. It doesn't host or stream any videos, films or TV.",
                style = inter(15, 400, FsColors.TextFaint, lineHeight = 1.5f),
            )
        }

        Column(
            Modifier.width(500.px).glass(RoundedCornerShape(28.px), FsColors.GlassHero, FsColors.HeroBorder).padding(36.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            Text("ONE SETTING", style = inter(13, 600, FsColors.Accent))
            Text("Let FreeSail install apps", style = grotesk(32, 700, tracking = -0.01f))
            Text(
                "Android TV only installs from the Play Store until you allow another app. " +
                    "Turn on FreeSail in the list that opens, then press Back.",
                style = inter(16, 400, FsColors.TextDim, lineHeight = 1.5f),
            )
            Text(
                if (allowed) "✓ FreeSail can install apps." else "You can also do this later, the first time you install something.",
                style = inter(15, if (allowed) 600 else 400, if (allowed) FsColors.Accent else FsColors.TextFaint, lineHeight = 1.45f),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.px), modifier = Modifier.padding(top = 6.px)) {
                // One main button whose job changes, so the remote stays on it when the setting does.
                FsButton(
                    if (allowed) "Start browsing" else "Allow installs",
                    { if (allowed) finish() else UnknownSources.openSettings(context) },
                    Modifier.focusRequester(focus), kind = ButtonKind.Primary,
                )
                if (!allowed) FsButton("Later", finish)
            }
        }
    }
}

@Composable
private fun Point(title: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.px), verticalAlignment = Alignment.Top) {
        Box(Modifier.padding(top = 8.px).size(10.px).clip(CircleShape).background(FsColors.Accent))
        Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
            Text(title, style = inter(19, 700))
            Text(text, style = inter(16, 400, FsColors.TextDim, lineHeight = 1.4f))
        }
    }
}
