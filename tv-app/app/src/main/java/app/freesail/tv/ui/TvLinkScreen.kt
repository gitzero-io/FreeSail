package app.freesail.tv.ui

import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SendToMobile
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.data.SentApp
import app.freesail.tv.data.TvLink
import app.freesail.tv.data.repo.LinkedStore
import app.freesail.tv.util.spacedCode
import app.freesail.tv.util.t
import app.freesail.tv.util.tvLinkLink
import app.freesail.tv.util.typeableAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =============================================================== Send to my TV (decision 0022)

/** The button in Settings; also its focus key. */
const val TV_LINK_OPEN = "tv-link-open"

/** "Send to my TV" is switched off for now: no section in Settings and no asking the server (decision 0022). */
internal const val SEND_TO_TV = false

class PrefsLinkedStore(context: Context) : LinkedStore {
    private val prefs = context.getSharedPreferences("freesail", Context.MODE_PRIVATE)
    override var linked: Boolean
        get() = prefs.getBoolean("tv_linked", false)
        set(value) { if (value != linked) prefs.edit().putBoolean("tv_linked", value).apply() }
}

/** A code for one phone or computer, what became of it, and the ones linked already. */
@Composable
fun TvLinkScreen() {
    val tv = Services.tvLinks
    val scope = rememberCoroutineScope()
    var attempt by remember { mutableIntStateOf(0) }
    var code by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var linked by remember { mutableStateOf<TvLink?>(null) }

    LaunchedEffect(attempt) {
        code = null; failed = false; linked = null
        try {
            val before = tv.loadLinks().map { it.id }.toSet()
            while (true) {
                code = tv.newCode().code
                // Looks for the new link; a new code just before the old one runs out.
                repeat(CODE_POLLS) {
                    delay(CODE_POLL_MS)
                    val new = try { tv.loadLinks() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                    linked = new?.firstOrNull { it.id !in before }
                    if (linked != null) return@LaunchedEffect
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    TvLinkContent(
        code, linked, failed, tv.links.orEmpty(),
        onNew = { attempt++ },
        onUnlink = { link ->
            scope.launch {
                try { tv.unlink(link) } catch (e: CancellationException) { throw e } catch (_: Exception) { Services.notify(t(R.string.tv_link_failed)) }
            }
        },
    )
}

private const val CODE_POLL_MS = 3_000L
private const val CODE_POLLS = 280 // 14 of the code's 15 minutes

@Composable
internal fun TvLinkContent(code: String?, linked: TvLink?, failed: Boolean, links: List<TvLink>, onNew: () -> Unit, onUnlink: (TvLink) -> Unit) {
    val main = remember { FocusRequester() }
    // Opened from a button in Settings, which is gone now: without this the focus drops to the top bar.
    LaunchedEffect(Unit) { main.requestWhenReady() }
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xxl), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(FsSpacing.Xs), verticalArrangement = Arrangement.spacedBy(22.px)) {
            Column(verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                Icon(Icons.Rounded.SendToMobile, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px))
                Text(t(R.string.tv_link_title), style = FsType.Display)
                Text(t(R.string.tv_link_text), style = inter(17, 400, FsColors.TextDim, lineHeight = 1.5f), modifier = Modifier.widthIn(max = 560.px))
            }
            Column(verticalArrangement = Arrangement.spacedBy(10.px)) {
                Text(t(R.string.tv_link_list), style = FsType.Eyebrow)
                if (links.isEmpty()) Text(t(R.string.tv_link_none), style = FsType.Small)
                links.forEach { link ->
                    // The button it was on is gone after this: focus goes to the card.
                    FsButton(t(R.string.tv_link_remove, link.browser), { runCatching { main.requestFocus() }; onUnlink(link) },
                        Modifier.testTag("unlink-${link.id}"), kind = ButtonKind.Ghost, icon = Icons.Rounded.DeleteOutline, compact = true)
                }
            }
        }
        val phase = when { failed -> "error"; linked != null -> "linked"; code == null -> "loading"; else -> "code" }
        Box(
            Modifier.width(400.px).tonalCard(FsShapes.Hero, FsColors.SurfaceContainer).padding(30.px)
                .topBarDownTarget(main).focusSlot(stateKey = phase + code, target = main),
            contentAlignment = Alignment.Center,
        ) {
            // As on PostCard: a card that fades out keeps its button, and the focus on it, until the next is there.
            AnimatedContent(
                targetState = Triple(phase, code, linked),
                contentKey = { it.first + it.second },
                transitionSpec = { fadeIn(FsMotion.fastEffects()) togetherWith fadeOut(FsMotion.fastEffects()) },
                contentAlignment = Alignment.Center,
                label = "tvLinkCard",
            ) { (shown, shownCode, shownLink) ->
            val action = if (shown == phase && shownCode == code) Modifier.focusRequester(main) else Modifier
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.px)) {
                when (shown) {
                    "error" -> {
                        Text(t(R.string.no_code), style = grotesk(28, 700), textAlign = TextAlign.Center)
                        Text(t(R.string.tv_link_failed), style = FsType.Small, textAlign = TextAlign.Center)
                        FsButton(t(R.string.try_again), onNew, action, kind = ButtonKind.Primary, icon = Icons.Rounded.Refresh)
                    }
                    "loading" -> {
                        // Holds the remote's focus until the button is there.
                        FsSkeletonBox(action.focusable().size(220.px), FsShapes.Tile)
                        Text(t(R.string.getting_code), style = FsType.Small, textAlign = TextAlign.Center)
                    }
                    "linked" -> {
                        Box(Modifier.size(72.px).clip(FsShapes.Pill).background(FsColors.PrimaryContainer), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.Check, contentDescription = null, tint = FsColors.OnPrimaryContainer, modifier = Modifier.size(34.px))
                        }
                        Text(t(R.string.tv_link_done, shownLink?.browser.orEmpty()), style = grotesk(28, 700), textAlign = TextAlign.Center)
                        Text(t(R.string.tv_link_done_text), style = FsType.Small, textAlign = TextAlign.Center)
                        FsButton(t(R.string.tv_link_another), onNew, action, icon = Icons.Rounded.Link)
                    }
                    else -> {
                        Box(Modifier.size(200.px).clip(FsShapes.Tile).background(Color.White).padding(FsSpacing.Md)) {
                            QrCodeImage(tvLinkLink(BuildConfig.LINK_PAGE_URL, shownCode.orEmpty()), Modifier.fillMaxSize())
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.px)) {
                            Text(t(R.string.tv_link_scan), style = FsType.Small, textAlign = TextAlign.Center)
                            Text(typeableAddress(BuildConfig.LINK_PAGE_URL), style = inter(16, 600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t(R.string.and_enter), style = FsType.Small, textAlign = TextAlign.Center)
                            Text(spacedCode(shownCode.orEmpty()), style = FsType.Code, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.testTag("tv-link-code"))
                        }
                        Text(t(R.string.tv_link_15), style = FsType.Small, textAlign = TextAlign.Center)
                        FsButton(t(R.string.new_code), onNew, action, kind = ButtonKind.Ghost, icon = Icons.Rounded.Refresh, compact = true)
                    }
                }
            }
            }
        }
    }
}

/** Someone sent an app here. Nothing happens without Install, and Android asks again after that. */
@Composable
fun SentAppDialog(sent: SentApp, onInstall: () -> Unit, onNotNow: () -> Unit) {
    val focus = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onNotNow, width = 820.px) {
        val name = sent.name
        if (name != null) AppIcon(sent.iconUrl, name, 132.px)
        else Box(Modifier.size(132.px).clip(FsShapes.Tile).background(FsColors.SurfaceContainerHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = FsColors.TextDim, modifier = Modifier.size(48.px))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.px)) {
            Text(t(R.string.tv_sent_title), style = FsType.Eyebrow)
            Text(name ?: t(R.string.tv_sent_adult), style = grotesk(36, 700, tracking = -0.02f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(t(R.string.tv_sent_from, sent.browser), style = FsType.Body)
            Row(Modifier.padding(top = 8.px), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                FsButton(t(R.string.install), onInstall, Modifier.testTag("sent-install"), kind = ButtonKind.Primary, icon = Icons.Rounded.Download)
                // Focus starts here: a stray OK while watching something else installs nothing.
                FsButton(t(R.string.adult_not_now), onNotNow, Modifier.focusRequester(focus).testTag("sent-not-now"), icon = Icons.Rounded.Close)
            }
        }
    }
    LaunchedEffect(sent.id) { delay(50); runCatching { focus.requestFocus() } }
}
