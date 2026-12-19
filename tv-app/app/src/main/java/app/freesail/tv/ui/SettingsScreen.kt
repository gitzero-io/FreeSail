package app.freesail.tv.ui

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
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Settings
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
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
import app.freesail.tv.R
import app.freesail.tv.Services
import app.freesail.tv.install.UnknownSources
import app.freesail.tv.update.UpdateInfo
import app.freesail.tv.util.Lang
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
fun SettingsScreen() {
    val context = LocalContext.current
    val up = Services.updates
    val scope = rememberCoroutineScope()
    val first = remember { FocusRequester() }
    var confirmReset by remember { mutableStateOf(false) }
    var focusResetCancel by remember { mutableStateOf(false) }
    var focusResetButton by remember { mutableStateOf(false) }
    val resetButton = remember { FocusRequester() }

    var allowed by remember { mutableStateOf(UnknownSources.allowed(context)) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { allowed = UnknownSources.allowed(context) }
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
                if (up.checking || up.progress != null) {
                    FsWavyBar(Modifier.fillMaxWidth(), progress = up.progress)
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
                val primaryActionEnabled = u != null || !up.checking
                Row(
                    Modifier.topBarDownTarget(existing = first),
                    horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                ) {
                    if (u != null) {
                        // While downloading, the same button cancels: press once to arm, again to confirm.
                        val downloading = up.progress != null
                        var armed by remember { mutableStateOf(false) }
                        LaunchedEffect(armed) { if (armed) { delay(3_000); armed = false } }
                        FsButton(
                            text = when { !downloading -> t(R.string.update_now); armed -> t(R.string.press_again_cancel); else -> t(R.string.cancel) },
                            onClick = {
                                when {
                                    !downloading -> scope.launch { up.update() }
                                    armed -> { armed = false; up.cancel() }
                                    else -> armed = true
                                }
                            },
                            modifier = Modifier.focusRequester(first),
                            kind = if (downloading) ButtonKind.Secondary else ButtonKind.Primary,
                            icon = if (downloading) Icons.Rounded.Close else Icons.Rounded.SystemUpdate,
                        )
                        if (up.highlight) {
                            FsButton(t(R.string.later), up::later, kind = ButtonKind.Ghost)
                        }
                    } else {
                        FsButton(
                            text = t(R.string.check_updates),
                            onClick = { scope.launch { up.check() } },
                            modifier = if (primaryActionEnabled) Modifier.focusRequester(first) else Modifier,
                            enabled = !up.checking,
                            icon = Icons.Rounded.Refresh,
                        )
                    }
                }

                ListItem(
                    selected = false,
                    onClick = { up.changeAutoCheck(!up.autoCheck) },
                    modifier = if (!primaryActionEnabled) Modifier.focusRequester(first) else Modifier,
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
                        Icon(Icons.Rounded.Autorenew, contentDescription = null, tint = FsColors.Accent, modifier = Modifier.size(22.px))
                    },
                    headlineContent = {
                        Text(t(R.string.auto_check), style = inter(16, 600))
                    },
                    supportingContent = {
                        Text(t(R.string.upd_note), style = FsType.Small)
                    },
                    trailingContent = {
                        Switch(
                            checked = up.autoCheck,
                            onCheckedChange = null,
                            thumbContent = if (up.autoCheck) {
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

            // ---- Language (native M3 FilterChips)
            Section(t(R.string.language), Icons.Rounded.Translate) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.px), verticalArrangement = Arrangement.spacedBy(10.px)) {
                    (listOf<Pair<String?, String>>(null to t(R.string.language_system)) + Lang.CHOICES).forEach { (tag, name) ->
                        val selected = Lang.chosen == tag
                        FilterChip(
                            selected = selected,
                            onClick = { Lang.choose(tag) },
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
                }
            }

            // ---- Installing apps
            Section(t(R.string.installing_apps), Icons.Rounded.Security) {
                if (allowed) {
                    FsStatusBadge(
                        text = t(R.string.allowed_yes),
                        containerColor = FsColors.PrimaryContainer,
                        contentColor = FsColors.OnPrimaryContainer,
                        icon = Icons.Rounded.CheckCircle,
                    )
                } else {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = null,
                            tint = FsColors.Warning,
                            modifier = Modifier.padding(top = 2.px).size(20.px),
                        )
                        Text(t(R.string.allowed_no), style = FsType.Body)
                    }
                }
                FsButton(
                    text = if (allowed) t(R.string.open_android_settings) else t(R.string.allow_android_settings),
                    onClick = { UnknownSources.openSettings(context) },
                    kind = if (allowed) ButtonKind.Secondary else ButtonKind.Primary,
                    icon = Icons.AutoMirrored.Rounded.OpenInNew,
                )
            }

            // ---- This TV / reset
            Section(t(R.string.this_tv), Icons.Rounded.Tv) {
                Text(t(R.string.this_tv_text), style = FsType.Body)
                if (!confirmReset) {
                    FsButton(
                        text = t(R.string.reset_data),
                        onClick = {
                            confirmReset = true
                            focusResetCancel = true
                        },
                        modifier = Modifier.focusRequester(resetButton),
                        kind = ButtonKind.Ghost,
                        icon = Icons.Rounded.DeleteOutline,
                    )
                    LaunchedEffect(focusResetButton) {
                        if (!focusResetButton) return@LaunchedEffect
                        focusResetButton = false
                        withFrameNanos { }
                        runCatching { resetButton.requestFocus() }
                    }
                } else {
                    val cancel = remember { FocusRequester() }
                    Text(
                        t(R.string.reset_confirm),
                        style = FsType.Small.copy(fontWeight = FontWeight(500), color = FsColors.Destructive),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                        FsButton(
                            t(R.string.cancel),
                            {
                                confirmReset = false
                                focusResetCancel = false
                                focusResetButton = true
                            },
                            Modifier.focusRequester(cancel),
                            icon = Icons.Rounded.Close,
                        )
                        FsButton(t(R.string.erase_close), { resetAppData(context) }, destructive = true, icon = Icons.Rounded.DeleteOutline)
                    }
                    LaunchedEffect(focusResetCancel) {
                        if (!focusResetCancel) return@LaunchedEffect
                        focusResetCancel = false
                        withFrameNanos { }
                        runCatching { cancel.requestFocus() }
                    }
                }
            }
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
