package app.freesail.tv.ui

import android.app.Application
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.util.AdultLock
import app.freesail.tv.util.Loader
import app.freesail.tv.util.LockStore
import app.freesail.tv.util.PinResult
import app.freesail.tv.util.t
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// =============================================================== 18+ apps (decisions 0017 and 0020)

/** The button in Settings that opens the section, for returning focus to it. */
internal const val ADULT_OPEN = "adult-open"

/** [AdultLock]'s values (and [app.freesail.tv.util.RatePrompts]'), each in a preferences [file] of their own. */
class PrefsLockStore(context: Context, file: String = "adult") : LockStore {
    private val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
    override fun read(key: String): String? = prefs.getString(key, null)
    // commit, not apply: a wrong try must be on disk before the next one.
    override fun write(values: Map<String, String?>) {
        prefs.edit().apply { values.forEach { (k, v) -> if (v == null) remove(k) else putString(k, v) } }.commit()
    }
}

/** Belongs to the page (RouteStack), so the list is gone from memory when the section is left. */
class AdultVm(app: Application) : AndroidViewModel(app) {
    val apps = Loader(viewModelScope, { OFFLINE }) { Services.catalog.adultApps() }.also { it.load() }
}

/**
 * Shows [content] only while the section is unlocked; otherwise asks. Once the page isn't
 * [showing] any more (it locked, and is fading out) it stays as it was: the number pad
 * would take the focus from the page that comes next.
 */
@Composable
fun AdultOnly(showing: Boolean, onBack: () -> Unit, content: @Composable () -> Unit) {
    val last = remember { booleanArrayOf(false) }
    val unlocked = if (showing) Services.adult.unlocked.also { last[0] = it } else last[0]
    if (unlocked) content() else AdultGate(Services.adult, onBack)

    // The number pad goes away with the focus on it, which then drops to the top bar: bring it back into the page.
    var asked by remember { mutableStateOf(false) }
    val topBarHasFocus = LocalTopBarHasFocus.current
    val downTargets = LocalDownTargets.current
    val screenKey = LocalScreenKey.current
    LaunchedEffect(unlocked) {
        if (!unlocked) { asked = true; return@LaunchedEffect }
        if (!asked) return@LaunchedEffect
        asked = false
        repeat(10) {
            withFrameNanos { }
            if (topBarHasFocus.value && downTargets[screenKey]?.requestWhenReady(frames = 1) == true) return@LaunchedEffect
        }
    }
}

@Composable
fun AdultScreen(onOpenApp: (String) -> Unit, onBack: () -> Unit) {
    val vm: AdultVm = pageViewModel("adult")
    val first = remember { FocusRequester() }
    val lockButton = remember { FocusRequester() }
    var turningOff by remember { mutableStateOf(false) }
    val offFocus = remember { FocusRequester() }
    RestoreFocusOnClose(turningOff, offFocus)

    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(FsSpacing.Md)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.px)) {
                Text(t(R.string.adult_title), style = FsType.Title)
                Text(t(R.string.adult_private), style = FsType.Small)
            }
            FsButton(t(R.string.adult_lock), onBack, Modifier.focusRequester(lockButton).topBarDownTarget(existing = lockButton).testTag("adult-lock"), icon = Icons.Rounded.Lock)
            FsButton(t(R.string.adult_off), { turningOff = true }, Modifier.focusRequester(offFocus), kind = ButtonKind.Ghost, icon = Icons.Rounded.DeleteOutline)
        }
        // Up goes to Lock and Turn off, which are too far right to be the nearest thing above.
        Box(Modifier.weight(1f).upExit(lockButton)) {
            Loaded(
                vm.apps,
                skeleton = { FsLoadingGrid(4, 4) },
                isEmpty = { it.isEmpty() },
                emptyRecovery = {
                    RecoveryConfig(
                        icon = Icons.Rounded.Lock,
                        title = t(R.string.adult_none),
                        body = t(R.string.adult_none_body),
                        primaryAction = RecoveryAction(t(R.string.try_again), Icons.Rounded.Refresh, vm.apps::retry),
                        registerTopBarDownTarget = false,
                        upToTopBar = false,
                    )
                },
                upToTopBar = false,
                contentFocus = first,
            ) { apps ->
                val returning = LocalReturnFocus.current
                LaunchedEffect(Unit) { if (returning.value == null) first.requestWhenReady() }
                LazyVerticalGrid(
                    columns = GridCells.Fixed(4),
                    modifier = Modifier.focusRestorer().testTag("adult-grid"),
                    contentPadding = PaddingValues(
                        start = FsSpacing.FocusSafePadding, top = FsSpacing.FocusSafePadding,
                        end = FsSpacing.FocusSafePadding, bottom = FsSpacing.ScreenBottom,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(22.px),
                    verticalArrangement = Arrangement.spacedBy(22.px),
                ) {
                    items(apps.size, key = { apps[it].id }) { i ->
                        val a = apps[i]
                        AppBannerCard(
                            name = a.name, developer = a.developerName, icon = a.iconUrl, cover = a.coverUrl, adult = true,
                            modifier = Modifier
                                .then(if (i == 0) Modifier.focusRequester(first) else Modifier)
                                .returnFocusTarget(a.id),
                            onClick = { onOpenApp(a.id) },
                        )
                    }
                }
            }
        }
    }
    if (turningOff) TurnOffDialog(onOff = { Services.adult.turnOff(); onBack() }, onClose = { turningOff = false })
}

@Composable
private fun TurnOffDialog(onOff: () -> Unit, onClose: () -> Unit) {
    val cancel = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onClose, width = 760.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.px)) {
            Text(t(R.string.adult_off), style = FsType.Title)
            Text(t(R.string.adult_off_body), style = FsType.Body)
            Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                FsButton(t(R.string.cancel), onClose, Modifier.focusRequester(cancel), icon = Icons.Rounded.Close)
                FsButton(t(R.string.adult_off), onOff, destructive = true, icon = Icons.Rounded.DeleteOutline)
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { cancel.requestFocus() } }
}

private enum class GateStep { Age, Choose, Repeat, Enter }

/**
 * First time: "I'm over 18", then a new PIN, twice. After that: the PIN.
 * No birth date is asked for. "Not now" has the focus on the first question.
 */
@Composable
internal fun AdultGate(lock: AdultLock, onBack: () -> Unit) {
    var step by remember { mutableStateOf(if (lock.enabled) GateStep.Enter else GateStep.Age) }
    var chosen by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableStateOf(lock.waitSeconds()) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(wait > 0) {
        while (wait > 0) { delay(500); wait = lock.waitSeconds() }
        if (step == GateStep.Enter) message = null
    }

    if (step == GateStep.Age) {
        val notNow = remember { FocusRequester() }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(
                Modifier.width(820.px).tonalCard(FsShapes.Hero, FsColors.SurfaceContainer).padding(48.px),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(FsSpacing.Md),
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(40.px))
                Text(t(R.string.adult_age_title), style = FsType.Title, textAlign = TextAlign.Center)
                Text(t(R.string.adult_age_body), style = FsType.Body, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                    FsButton(t(R.string.adult_not_now), onBack, Modifier.focusRequester(notNow).topBarDownTarget(existing = notNow), icon = Icons.Rounded.Close)
                    FsButton(t(R.string.adult_over_18), { step = GateStep.Choose }, Modifier.testTag("adult-over-18"), kind = ButtonKind.Primary, icon = Icons.Rounded.Check)
                }
            }
        }
        LaunchedEffect(Unit) { notNow.requestWhenReady() }
        return
    }

    PinPad(
        title = t(when (step) { GateStep.Choose -> R.string.adult_pin_new; GateStep.Repeat -> R.string.adult_pin_repeat; else -> R.string.adult_pin_enter }),
        message = if (wait > 0) t(R.string.adult_pin_wait, waitLabel(wait)) else message ?: if (step == GateStep.Enter) t(R.string.adult_pin_forgot, t(R.string.reset_data)) else t(R.string.adult_pin_keep),
        warn = wait > 0 || message != null,
        enabled = !busy && wait <= 0,
        // Each step starts with empty boxes.
        stepKey = step,
        onTyping = { message = null },
    ) { pin ->
        when (step) {
            GateStep.Choose -> { chosen = pin; step = GateStep.Repeat }
            GateStep.Repeat -> if (pin != chosen) {
                chosen = ""; step = GateStep.Choose; message = t(R.string.adult_pin_differs)
            } else {
                busy = true
                scope.launch { withContext(Dispatchers.Default) { lock.create(pin) }; busy = false }
            }
            else -> {
                busy = true
                scope.launch {
                    when (val r = withContext(Dispatchers.Default) { lock.open(pin) }) {
                        PinResult.Opened -> {}
                        is PinResult.Wrong -> message = t(R.string.adult_pin_wrong, r.left)
                        is PinResult.Wait -> wait = r.seconds
                    }
                    busy = false
                }
            }
        }
    }
}

/** "4:05". */
internal fun waitLabel(seconds: Long): String = "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"

/** Four boxes and a number pad, like Enter a code. Digits show as dots; the fourth one sends the PIN. */
@Composable
private fun PinPad(
    title: String,
    message: String,
    warn: Boolean,
    enabled: Boolean,
    stepKey: Any,
    onTyping: () -> Unit,
    onPin: (String) -> Unit,
) {
    var digits by remember(stepKey) { mutableStateOf("") }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { first.requestWhenReady() }

    fun press(d: Char) {
        if (!enabled || digits.length >= AdultLock.PIN_LENGTH) return
        if (digits.isEmpty()) onTyping()
        digits += d
        if (digits.length == AdultLock.PIN_LENGTH) { val pin = digits; digits = ""; onPin(pin) }
    }

    Column(
        Modifier.fillMaxSize().onPreviewKeyEvent { e ->
            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
            val digit = when (val native = e.key.nativeKeyCode) {
                in 7..16 -> native - 7
                in 144..153 -> native - 144
                else -> -1
            }
            when {
                digit in 0..9 -> { press('0' + digit); true }
                e.key == Key.Backspace || e.key == Key.Delete -> { digits = digits.dropLast(1); true }
                else -> false
            }
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            Icon(Icons.Rounded.Lock, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(28.px))
            Text(title, style = FsType.Title)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.px)) {
            repeat(AdultLock.PIN_LENGTH) { i ->
                val filled = i < digits.length
                Box(
                    Modifier.size(54.px, 66.px).clip(FsShapes.Small)
                        .background(if (filled) FsColors.PrimaryContainer else FsColors.SurfaceContainer)
                        .then(if (enabled && i == digits.length) Modifier.border(FocusBorder, FsColors.Accent, FsShapes.Small) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { if (filled) Text("•", style = FsType.Title.copy(color = FsColors.OnPrimaryContainer)) }
            }
        }
        Box(Modifier.heightIn(min = 52.px).widthIn(max = 720.px), contentAlignment = Alignment.Center) {
            Text(message, style = FsType.Small.copy(color = if (warn) FsColors.Warning else FsColors.TextDim), textAlign = TextAlign.Center)
        }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", BACKSPACE).chunked(3).forEachIndexed { r, keys ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.px)) {
                keys.forEachIndexed { c, k ->
                    if (k.isEmpty()) Box(Modifier.width(104.px).heightIn(min = 62.px)) else TonalSurface(
                        onClick = { if (k == BACKSPACE) digits = digits.dropLast(1) else press(k[0]) },
                        modifier = Modifier.width(104.px).heightIn(min = 62.px).testTag("pin-$k")
                            .then(if (r == 0 && c == 0) Modifier.focusRequester(first).topBarDownTarget(existing = first) else Modifier),
                        shape = FsShapes.Button,
                        container = FsColors.SurfaceContainerHigh,
                        focusedContainer = FsColors.SurfaceContainerHighest,
                    ) {
                        if (k == BACKSPACE) Icon(
                            Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = t(R.string.code_delete),
                            tint = FsColors.TextNav,
                            modifier = Modifier.align(Alignment.Center).size(24.px),
                        ) else Text(k, style = grotesk(26, 700, if (enabled) FsColors.Text else FsColors.TextFaint), modifier = Modifier.align(Alignment.Center))
                    }
                }
            }
        }
    }
}

private const val BACKSPACE = "⌫"
