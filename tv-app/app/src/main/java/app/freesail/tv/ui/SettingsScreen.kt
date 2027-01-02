package app.freesail.tv.ui

import app.freesail.tv.update.UpdateNotification
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.compose.material.icons.rounded.Notifications
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.os.Build
import android.Manifest
import android.app.ActivityManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.SendToMobile
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.tv.material3.Border
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.FilterChip
import androidx.tv.material3.FilterChipDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.ListItem
import androidx.tv.material3.ListItemDefaults
import androidx.tv.material3.Switch
import androidx.tv.material3.SwitchDefaults
import androidx.tv.material3.Text
import app.freesail.tv.BuildConfig
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.install.ShizukuInstalls
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.update.UpdateInfo
import app.freesail.tv.util.Lang
import app.freesail.tv.util.Look
import app.freesail.tv.util.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =============================================================== Settings (M3 Expressive)

internal enum class UpdateMessageTone { Error, Neutral }

internal data class UpdateMessagePresentation(
    val text: String,
    val tone: UpdateMessageTone,
)

internal fun updateMessagePresentation(
    available: UpdateInfo?,
    message: String?,
    failed: Boolean,
): UpdateMessagePresentation? {
    val text = message?.takeIf { it.isNotBlank() } ?: return null
    return UpdateMessagePresentation(
        text = text,
        tone = if (failed) UpdateMessageTone.Error else UpdateMessageTone.Neutral,
    )
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(onAdult: () -> Unit = {}, onLinkTv: () -> Unit = {}) {
    val context = LocalContext.current
    val up = Services.updates
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }

    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context); Services.shizuku.refresh() }
    }
    // A failed self-update (also one from before a restart) shows below; once seen, it's forgotten.
    LaunchedEffect(up.message, up.failed) { if (up.message != null && up.failed) up.failureShown() }

    Row(
        Modifier.fillMaxWidth().topBarDownTarget(first),
        horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xxl),
    ) {
        Column(Modifier.widthIn(max = 360.px), verticalArrangement = Arrangement.spacedBy(FsSpacing.Md)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                Icon(Icons.Rounded.Settings, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(32.px))
                Text(t(R.string.settings), style = FsType.Display)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FsSpacing.Xs)) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = FsColors.TextDim, modifier = Modifier.size(18.px))
                Text("FreeSail ${up.installedName}", style = inter(17, 500, FsColors.TextDim))
            }
            Text(
                t(R.string.no_hosting),
                style = FsType.Small,
            )
            Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
                Text(t(R.string.open_source), style = FsType.Small)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                    Icon(Icons.Rounded.Code, contentDescription = null, tint = FsColors.TextNav, modifier = Modifier.size(16.px))
                    Text("github.com/gitzero-io/FreeSail", style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.TextNav), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = FsSpacing.Xs, end = FsSpacing.Xs, top = FsSpacing.Xxs, bottom = 40.px),
            verticalArrangement = Arrangement.spacedBy(18.px),
        ) {
            // ---- Updates (with native M3 Switch)
            Section(t(R.string.updates), Icons.Rounded.SystemUpdate) {
                val u = up.available
                val status = when {
                    up.progress != null -> t(R.string.upd_downloading, u?.versionName.orEmpty(), ((up.progress ?: 0f) * 100).toInt())
                    up.checking -> t(R.string.upd_checking)
                    u != null -> t(R.string.upd_available, u.versionName) + (if (u.notes.isNotBlank()) " ${u.notes}" else "")
                    else -> t(R.string.upd_have, up.installedName)
                }
                Text(status, style = inter(16, 400, if (u != null) FsColors.Text else FsColors.TextDim, lineHeight = 1.45f))
                val progress = up.progress
                if (progress != null) {
                    FreeSailWaveProgress(progress, Modifier.widthIn(max = 520.px).fillMaxWidth())
                } else if (up.checking) {
                    FsWavyBar(Modifier.fillMaxWidth(), progress = null)
                }
                updateMessagePresentation(u, up.message, up.failed)?.let { presentation ->
                    when (presentation.tone) {
                        UpdateMessageTone.Error -> Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tonalCard(FsShapes.Small, FsColors.DestructiveContainer)
                                .padding(horizontal = 14.px, vertical = 10.px),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.px),
                        ) {
                            Icon(
                                Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = FsColors.OnDestructiveContainer,
                                modifier = Modifier.size(18.px),
                            )
                            Text(
                                text = presentation.text,
                                style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.OnDestructiveContainer),
                            )
                        }
                        UpdateMessageTone.Neutral -> Text(
                            text = presentation.text,
                            style = FsType.Small.copy(color = FsColors.TextNav),
                        )
                    }
                }
                UpdateActions(
                    available = u != null,
                    highlight = up.highlight,
                    downloading = up.progress != null,
                    checking = up.checking,
                    main = first,
                    onCheck = { scope.launch { up.check() } },
                    onUpdate = { scope.launch { up.update() } },
                    onCancel = up::cancel,
                    onLater = up::later,
                )

                SettingSwitch(Icons.Rounded.Autorenew, t(R.string.auto_check), t(R.string.upd_note), up.autoCheck, up::changeAutoCheck)
            }

            // ---- Sounds
            Section(t(R.string.sounds), Icons.Rounded.NotificationsActive) {
                val bells = Services.bells
                SettingSwitch(Icons.AutoMirrored.Rounded.VolumeUp, t(R.string.sounds_bell), t(R.string.sounds_text), bells.on, bells::change, Modifier.testTag("sounds"))
            }

            // ---- Notifications about updates
            Section(t(R.string.notices), Icons.Rounded.Notifications) { NoticesSetting() }

            // ---- Dark or light
            Section(t(R.string.look), Icons.Rounded.Contrast) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
                    listOf(Look.Choice.Dark to R.string.look_dark, Look.Choice.Light to R.string.look_light, Look.Choice.System to R.string.look_system).forEach { (choice, name) ->
                        ChoiceChip(t(name), Look.chosen == choice, Modifier.testTag("look-${choice.key}")) { Look.choose(choice) }
                    }
                }
            }

            // ---- Language
            Section(t(R.string.language), Icons.Rounded.Translate) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
                    (listOf<Pair<String?, String>>(null to t(R.string.language_system)) + Lang.CHOICES).forEach { (tag, name) ->
                        val selected = Lang.chosen == tag
                        ChoiceChip(name, selected) { Lang.choose(tag) }
                    }
                }
            }

            // ---- Installing apps
            Section(t(R.string.installing_apps), Icons.Rounded.Security) {
                InstallPermission(allowed)
                FsButton(
                    text = if (allowed) t(R.string.open_android_settings) else t(R.string.allow_android_settings),
                    onClick = { UnknownSources.openSettings(context) },
                    kind = if (allowed) ButtonKind.Secondary else ButtonKind.Primary,
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                )
                if (Services.shizuku.offered) ShizukuSetting()
            }

            // ---- Lighthouse (decision 0033): how apps are checked
            Section(t(R.string.lighthouse), Icons.Rounded.Shield) {
                Text(t(R.string.lighthouse_text), style = FsType.Body)
                Text(t(R.string.lighthouse_limits), style = FsType.Small)
            }

            // ---- Send to my TV (decision 0022)
            if (SEND_TO_TV) Section(t(R.string.tv_link_title), Icons.Rounded.SendToMobile) {
                Text(t(R.string.tv_link_text), style = FsType.Body)
                FsButton(t(R.string.tv_link_open), onLinkTv, Modifier.returnFocusTarget(TV_LINK_OPEN).testTag(TV_LINK_OPEN), icon = Icons.Rounded.Link)
            }

            // ---- 18+ apps (not in the Google Play build, which may not have them)
            if (BuildConfig.ADULT_SECTION) Section(t(R.string.adult_title), Icons.Rounded.Lock) {
                Text(t(if (Services.adult.enabled) R.string.adult_settings_on else R.string.adult_settings_off), style = FsType.Body)
                FsButton(t(R.string.adult_open), onAdult, Modifier.returnFocusTarget(ADULT_OPEN).testTag(ADULT_OPEN), icon = Icons.Rounded.Lock)
            }

            // ---- This TV / reset
            Section(t(R.string.this_tv), Icons.Rounded.Tv) {
                Text(t(R.string.this_tv_text), style = FsType.Body)
                ResetActions(onErase = { resetAppData(context) })
            }
        }
    }
}

/** The notification about updates. On only if Android allows it too; turning it on asks Android. */
@Composable
private fun NoticesSetting() {
    val context = LocalContext.current
    val notices = Services.notices
    var allowed by remember { mutableStateOf(UpdateNotification.allowed(context)) }
    var refused by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) { allowed = UpdateNotification.allowed(context); onPauseOrDispose { } }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    SettingSwitch(
        Icons.Rounded.Notifications, t(R.string.notices_title_setting), t(R.string.notices_text), notices.on && allowed,
        onChange = { on ->
            notices.change(on)
            if (on && !allowed) if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else refused = true
        },
        Modifier.testTag("notices"),
    )
    if (refused && !allowed) Text(t(R.string.notices_refused), style = FsType.Small)
}

/** Installing without Android's question (decision 0038), and what is still missing for it. */
@Composable
private fun ShizukuSetting() {
    val shizuku = Services.shizuku
    if (shizuku.status == ShizukuInstalls.Status.MISSING) {
        Text(t(R.string.shizuku_missing), style = FsType.Small)
        return
    }
    SettingSwitch(Icons.Rounded.Bolt, t(R.string.shizuku_title), t(R.string.shizuku_text), shizuku.on, shizuku::change, Modifier.testTag("shizuku"))
    if (shizuku.on) when (shizuku.status) {
        ShizukuInstalls.Status.STOPPED -> {
            Text(t(R.string.shizuku_stopped), style = FsType.Small)
            FsButton(t(R.string.shizuku_open), shizuku::open, icon = Icons.AutoMirrored.Rounded.OpenInNew)
        }
        ShizukuInstalls.Status.NOT_ALLOWED -> {
            Text(t(R.string.shizuku_not_allowed), style = FsType.Small)
            FsButton(t(R.string.shizuku_allow), shizuku::ask, icon = Icons.Rounded.Check)
        }
        else -> Text(t(R.string.shizuku_ready), style = FsType.Small)
    }
}

/** A setting that is on or off, with a line about what it does. */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
internal fun SettingSwitch(icon: ImageVector, title: String, text: String, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        selected = false,
        onClick = { onChange(!checked) },
        modifier = modifier,
        shape = ListItemDefaults.shape(FsShapes.Media),
        colors = ListItemDefaults.colors(
            containerColor = FsColors.SurfaceContainerHigh,
            contentColor = FsColors.Text,
            focusedContainerColor = FsColors.SurfaceContainerHighest,
            focusedContentColor = FsColors.Text,
        ),
        border = ListItemDefaults.border(
            border = Border.None,
            focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Media),
        ),
        scale = ListItemDefaults.scale(focusedScale = 1f),
        leadingContent = {
            Icon(icon, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
        },
        headlineContent = {
            Text(title, style = inter(16, 600))
        },
        supportingContent = {
            Text(text, style = FsType.Small)
        },
        trailingContent = {
            Switch(
                checked = checked,
                onCheckedChange = null,
                thumbContent = if (checked) {
                    { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
                } else {
                    null
                },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = FsColors.OnAccent,
                    checkedTrackColor = FsColors.Accent,
                    checkedIconColor = FsColors.Accent,
                    uncheckedThumbColor = FsColors.TextDim,
                    uncheckedTrackColor = FsColors.SurfaceContainerHighest,
                    uncheckedBorderColor = FsColors.Outline,
                ),
            )
        },
    )
}

/**
 * "Reset app data", then its question with Cancel and Erase. The remote's focus goes
 * to Cancel (the safe answer) when the question appears, and back to Reset after Cancel.
 */
@Composable
internal fun ResetActions(onErase: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val reset = remember { FocusRequester() }
    val cancel = remember { FocusRequester() }
    Column(
        Modifier.keepFocus(confirming, if (confirming) cancel else reset),
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        if (!confirming) {
            FsButton(
                text = t(R.string.reset_data),
                onClick = { confirming = true },
                modifier = Modifier.focusRequester(reset),
                kind = ButtonKind.Ghost,
                icon = Icons.Rounded.DeleteOutline,
            )
        } else {
            Text(
                t(R.string.reset_confirm),
                style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.Destructive),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                FsButton(t(R.string.cancel), { confirming = false }, Modifier.focusRequester(cancel), icon = Icons.Rounded.Close)
                FsButton(t(R.string.erase_close), onErase, destructive = true, icon = Icons.Rounded.DeleteOutline)
            }
        }
    }
}

/**
 * The update buttons: "Check for updates", then "Update now" and "Later".
 *
 * [main] is always on the main button, also while checking, when it looks switched
 * off but keeps the remote's focus. If the focused button is replaced, focus goes to
 * the new main button; focus anywhere else on the page stays where it is.
 */
@Composable
internal fun UpdateActions(
    available: Boolean,
    highlight: Boolean,
    downloading: Boolean,
    checking: Boolean,
    main: FocusRequester,
    onCheck: () -> Unit,
    onUpdate: () -> Unit,
    onCancel: () -> Unit,
    onLater: () -> Unit,
) {
    Row(
        Modifier.topBarDownTarget(existing = main).keepFocus(available to highlight, main),
        horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
    ) {
        if (available) {
            // While downloading, the same button cancels: press once to arm, again to confirm.
            var armed by remember { mutableStateOf(false) }
            LaunchedEffect(armed) { if (armed) { delay(3_000); armed = false } }
            FsButton(
                text = when { !downloading -> t(R.string.update_now); armed -> t(R.string.press_again_cancel); else -> t(R.string.cancel) },
                onClick = {
                    when {
                        !downloading -> onUpdate()
                        armed -> { armed = false; onCancel() }
                        else -> armed = true
                    }
                },
                modifier = Modifier.focusRequester(main),
                kind = if (downloading) ButtonKind.Secondary else ButtonKind.Primary,
                icon = if (downloading) Icons.Rounded.Close else Icons.Rounded.SystemUpdate,
            )
            if (highlight) {
                FsButton(t(R.string.later), onLater, kind = ButtonKind.Ghost)
            }
        } else {
            FsButton(
                text = t(R.string.check_updates),
                onClick = onCheck,
                modifier = Modifier.focusRequester(main),
                enabled = !checking,
                icon = Icons.Rounded.Refresh,
            )
        }
    }
}

@Composable
private fun Section(title: String, icon: ImageVector, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().tonalCard(FsShapes.Card, FsColors.SurfaceContainer).padding(24.px),
        verticalArrangement = Arrangement.spacedBy(14.px),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px)) {
            Icon(icon, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
            Text(title, style = FsType.SectionTitle)
        }
        content()
    }
}

private fun resetAppData(context: Context) {
    (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).clearApplicationUserData()
}

/** Whether FreeSail may install apps. "Not yet" is a whole sentence, so it wraps instead of sitting in a badge. */
@Composable
internal fun InstallPermission(allowed: Boolean) {
    if (allowed) {
        FsStatusBadge(t(R.string.allowed_yes), FsColors.PrimaryContainer, FsColors.OnPrimaryContainer, icon = Icons.Rounded.CheckCircle)
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalAlignment = Alignment.Top) {
            Icon(Icons.Rounded.WarningAmber, contentDescription = null, tint = FsColors.Warning, modifier = Modifier.padding(top = 2.px).size(20.px))
            Text(t(R.string.allowed_no), style = FsType.Body)
        }
    }
}

/** One of a few choices of which one is on (native M3 FilterChip). */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun ChoiceChip(name: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = modifier,
        leadingIcon = if (selected) {
            { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.px)) }
        } else {
            null
        },
        shape = FilterChipDefaults.shape(FsShapes.Pill),
        colors = FilterChipDefaults.colors(
            containerColor = FsColors.SurfaceContainerHigh,
            contentColor = FsColors.TextNav,
            focusedContainerColor = FsColors.SurfaceContainerHighest,
            focusedContentColor = FsColors.Text,
            selectedContainerColor = FsColors.PrimaryContainer,
            selectedContentColor = FsColors.OnPrimaryContainer,
            focusedSelectedContainerColor = FsColors.Accent,
            focusedSelectedContentColor = FsColors.OnAccent,
        ),
        border = FilterChipDefaults.border(
            border = Border.None,
            selectedBorder = Border.None,
            focusedBorder = Border(BorderStroke(FocusBorder, FsColors.Accent), shape = FsShapes.Pill),
            focusedSelectedBorder = Border(BorderStroke(FocusBorder, FsColors.FocusRingOnAccent), shape = FsShapes.Pill),
        ),
        scale = FilterChipDefaults.scale(focusedScale = 1.04f),
    ) {
        Text(name, style = FsType.Button.copy(fontWeight = FontWeight(if (selected) 700 else 500), color = Color.Unspecified))
    }
}
