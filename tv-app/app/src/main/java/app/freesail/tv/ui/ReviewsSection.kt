package app.freesail.tv.ui

import androidx.compose.ui.draw.clip
import app.freesail.tv.data.RatingCount
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.HowToReg
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.StarHalf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import app.freesail.tv.R
import app.freesail.tv.data.Review
import app.freesail.tv.data.ReviewReportReason
import app.freesail.tv.util.LoadState
import app.freesail.tv.util.ageLabel
import app.freesail.tv.util.formatCount
import app.freesail.tv.util.formatRating
import app.freesail.tv.util.t
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** "128 ratings". */
private fun ratingsText(count: Int): String = if (count == 1) t(R.string.rating_one) else t(R.string.ratings_n, formatCount(count))

/** "★ 4.6", with "· 128 ratings" when [count] is given. Nothing while nobody has rated the app. */
@Composable
fun RatingLabel(avg: Double?, count: Int = 0) {
    if (avg == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.px)) {
        Icon(Icons.Rounded.Star, contentDescription = null, tint = FsColors.Star, modifier = Modifier.size(16.px))
        Text(formatRating(avg), style = FsType.Small.copy(fontWeight = FontWeight(700), color = FsColors.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (count > 0) Text("· " + ratingsText(count), style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** "★ 4.6 (128)" for app cards and lists: the average and how many reviews it comes from. */
@Composable
fun CardRating(avg: Double?, count: Int) {
    if (avg == null) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.px)) {
        Icon(Icons.Rounded.Star, contentDescription = null, tint = FsColors.Star, modifier = Modifier.size(16.px))
        Text(formatRating(avg), style = FsType.Small.copy(fontWeight = FontWeight(700), color = FsColors.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("(${formatCount(count)})", style = FsType.Small.copy(color = FsColors.TextDim), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Five stars, filled to [value] in halves. */
@Composable
internal fun Stars(value: Double, sizePx: Int) {
    val halves = (value * 2).roundToInt()
    val label = t(R.string.stars_of_5, if (value % 1.0 == 0.0) value.toInt().toString() else formatRating(value))
    Row(Modifier.clearAndSetSemantics { contentDescription = label }) {
        for (i in 1..5) Icon(
            when { halves >= i * 2 -> Icons.Rounded.Star; halves == i * 2 - 1 -> Icons.Rounded.StarHalf; else -> Icons.Rounded.StarBorder },
            contentDescription = null,
            tint = if (halves >= i * 2 - 1) FsColors.Star else FsColors.Outline,
            modifier = Modifier.size(sizePx.px),
        )
    }
}

/** The app page's average, beside the developer: goes to the ratings and reviews below. */
@Composable
internal fun RatingButton(avg: Double?, count: Int, onClick: () -> Unit) {
    TonalSurface(
        onClick = onClick,
        modifier = Modifier.testTag("rating-button"),
        shape = FsShapes.Pill,
        container = FsColors.SurfaceContainerHigh,
        focusedContainer = FsColors.SurfaceContainerHighest,
        focusedScale = 1.03f,
    ) {
        Box(Modifier.padding(horizontal = 12.px, vertical = 4.px)) {
            if (avg != null) RatingLabel(avg, count)
            else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.px)) {
                Icon(Icons.Rounded.StarBorder, contentDescription = null, tint = FsColors.Star, modifier = Modifier.size(16.px))
                Text(t(R.string.rate_it), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The average, this TV's own stars, and what people wrote. The remote sets the stars; writing happens on a phone, from a QR code. */
@Composable
internal fun ReviewsSection(
    m: ReviewsModel,
    appName: String,
    avg: Double?,
    count: Int,
    canReview: Boolean,
    rateFocus: FocusRequester,
    modifier: Modifier = Modifier,
    /** The phone hand-off (a fake in tests). */
    writeDialog: @Composable (onClose: () -> Unit) -> Unit = { close ->
        ReviewDialog(appName, m.id, m.mine, onSaved = m::saved, onClose = close)
    },
) {
    var writing by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val writeFocus = remember { FocusRequester() }
    val deleteFocus = remember { FocusRequester() }
    var fromList by remember { mutableStateOf(false) }
    val listFocus = remember { FocusRequester() }
    RestoreFocusOnClose(writing, if (fromList) listFocus else writeFocus)
    // Deleting takes its own button away, so focus goes to the stars, which stay.
    var deleted by remember { mutableStateOf(false) }
    RestoreFocusOnClose(deleting, if (deleted) rateFocus else deleteFocus)

    Row(modifier, horizontalArrangement = Arrangement.spacedBy(18.px)) {
        Column(
            Modifier.width(430.px).fillMaxHeight().tonalCard(FsShapes.Hero, FsColors.SurfaceContainer).padding(28.px),
            verticalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
        ) {
            CardTitle(t(R.string.ratings_reviews), Icons.Rounded.Star)
            if (avg == null) {
                Text(t(R.string.no_ratings), style = grotesk(28, 700))
            } else if (m.breakdown.sumOf { it.ratings } == count) { // not while a review saved a moment ago is in only one of them
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
                        Text(formatRating(avg), style = grotesk(64, tracking = -0.03f, lineHeight = 0.95f))
                        Stars(avg, 20)
                        Text(ratingsText(count), style = FsType.Small.copy(color = FsColors.TextDim))
                    }
                    Breakdown(m.breakdown, count, Modifier.weight(1f))
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.px)) {
                    Text(formatRating(avg), style = grotesk(72, tracking = -0.03f, lineHeight = 0.95f))
                    Column(verticalArrangement = Arrangement.spacedBy(4.px)) {
                        Stars(avg, 24)
                        Text(ratingsText(count), style = FsType.Small.copy(color = FsColors.TextDim))
                    }
                }
            }
            Box(Modifier.padding(vertical = 4.px).fillMaxWidth().height(1.px).background(FsColors.OutlineVariant))
            val mine = m.mine
            Text(t(R.string.your_rating), style = FsType.CardTitle)
            StarPicker(m.stars, rateFocus) { m.rate(it, canReview) }
            Text(
                t(m.note.text),
                style = FsType.Small.copy(color = if (m.note.isProblem) FsColors.Warning else FsColors.TextDim),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            FlowRow(
                Modifier.padding(top = 4.px),
                horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm),
                verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs),
            ) {
                FsButton(
                    t(if (mine?.body == null) R.string.write_review else R.string.edit_review),
                    { if (m.mayWrite(canReview)) { fromList = false; writing = true } },
                    Modifier.focusRequester(writeFocus).testTag("write-review"),
                    compact = true, icon = Icons.Rounded.QrCode2,
                )
                if (mine != null) FsButton(
                    t(R.string.delete), { deleted = false; deleting = true }, Modifier.focusRequester(deleteFocus).testTag("delete-review"),
                    kind = ButtonKind.Ghost, compact = true, icon = Icons.Rounded.DeleteOutline,
                )
            }
        }
        Box(Modifier.weight(1f).fillMaxHeight().tonalCard(FsShapes.Hero, FsColors.SurfaceContainerLow)) {
            ReviewList(m, Modifier.focusRequester(listFocus), onEditMine = { if (m.mayWrite(canReview)) { fromList = true; writing = true } })
        }
    }

    if (writing) writeDialog { writing = false }
    if (deleting) ConfirmDelete(onDelete = { deleted = true; deleting = false; m.delete() }, onClose = { deleting = false })
}

/** How the ratings split over the stars, five first. */
@Composable
internal fun Breakdown(split: List<RatingCount>, total: Int, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().testTag("breakdown"), verticalArrangement = Arrangement.spacedBy(3.px)) {
        for (s in 5 downTo 1) {
            val n = split.firstOrNull { it.stars == s }?.ratings ?: 0
            val label = t(R.string.stars_of_5, s) + ": " + ratingsText(n)
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.px),
            ) {
                Text(s.toString(), style = FsType.Small.copy(color = FsColors.TextDim), modifier = Modifier.width(12.px))
                Box(Modifier.weight(1f).height(8.px).clip(FsShapes.Pill).background(FsColors.OutlineVariant)) {
                    if (n > 0 && total > 0) Box(Modifier.fillMaxWidth(n / total.toFloat()).fillMaxHeight().clip(FsShapes.Pill).background(FsColors.Star))
                }
            }
        }
    }
}

/** Five stars to press. They fill up to the focused one, and go back to the saved rating when focus leaves. */
@Composable
internal fun StarPicker(stars: Int, focus: FocusRequester, onRate: (Int) -> Unit) {
    var focused by remember { mutableIntStateOf(0) }
    val filled = if (focused > 0) focused else stars
    val entry = if (stars > 0) stars else 3 // [focus] is the saved rating, or the middle
    Row(horizontalArrangement = Arrangement.spacedBy(8.px)) {
        for (i in 1..5) {
            val label = t(R.string.stars_of_5, i)
            TonalSurface(
                onClick = { onRate(i) },
                modifier = Modifier
                    .size(60.px)
                    .then(if (i == entry) Modifier.focusRequester(focus) else Modifier)
                    .onFocusChanged { if (it.isFocused) focused = i else if (focused == i) focused = 0 }
                    .semantics { contentDescription = label; selected = stars == i }
                    .testTag("star-$i"),
                shape = FsShapes.Pill,
                container = FsColors.SurfaceContainerHigh,
                focusedContainer = FsColors.SurfaceContainerHighest,
                focusedScale = 1.1f,
            ) {
                Icon(
                    if (i <= filled) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = null,
                    tint = if (i <= filled) FsColors.Star else FsColors.TextDim,
                    modifier = Modifier.align(Alignment.Center).size(34.px),
                )
            }
        }
    }
}

@Composable
private fun ReviewList(m: ReviewsModel, modifier: Modifier, onEditMine: () -> Unit) {
    var reading by remember { mutableStateOf<Review?>(null) }
    val readFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    // A new review goes on top; the list would otherwise stay on the one that was first.
    val newest = m.list.value?.firstOrNull()?.id
    LaunchedEffect(newest) { listState.scrollToItem(0) }
    RestoreFocusOnClose(reading != null, readFocus)
    when (val s = m.list.state) {
        LoadState.Loading -> Column(Modifier.fillMaxSize().padding(24.px), verticalArrangement = Arrangement.spacedBy(14.px)) {
            repeat(4) { FsSkeletonBox(Modifier.fillMaxWidth().height(96.px), FsShapes.Tile) }
        }
        is LoadState.Failed -> Column(
            Modifier.fillMaxSize().padding(28.px),
            verticalArrangement = Arrangement.spacedBy(16.px, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(OFFLINE, style = FsType.Body)
            FsButton(t(R.string.try_again), m::load, icon = Icons.Rounded.Refresh)
        }
        is LoadState.Loaded -> if (s.value.isEmpty()) Message(t(R.string.no_reviews), Modifier.fillMaxHeight()) else LazyColumn(
            modifier.fillMaxSize().focusRestorer(),
            state = listState,
            contentPadding = PaddingValues(24.px),
            verticalArrangement = Arrangement.spacedBy(12.px),
        ) {
            itemsIndexed(s.value, key = { _, r -> r.id }) { i, r ->
                if (i >= s.value.size - 4) LaunchedEffect(r.id, s.value.size) { m.more() }
                val own = r.id == m.mine?.id
                ReviewRow(
                    r, own, if (reading?.id == r.id) Modifier.focusRequester(readFocus) else Modifier,
                    onClick = { if (own) onEditMine() else reading = r },
                )
            }
        }
    }
    // Kept while its row takes focus back: the row holds the requester only while `reading` names it.
    reading?.let { ReadReviewDialog(it, report = { why -> m.report(it.id, why) }, onClose = { reading = null }) }
}

@Composable
private fun ReviewRow(r: Review, own: Boolean, modifier: Modifier, onClick: () -> Unit) {
    TonalSurface(
        onClick = onClick,
        modifier = modifier.fillMaxWidth().testTag("review-${r.id}"),
        shape = FsShapes.Tile,
        container = FsColors.SurfaceContainer,
        focusedContainer = FsColors.SurfaceContainerHigh,
        focusedScale = 1.01f,
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.px, vertical = 14.px), verticalArrangement = Arrangement.spacedBy(6.px)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.px)) {
                Stars(r.stars.toDouble(), 18)
                r.author?.let { Text(it, style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.TextNav), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
                if (r.verified) Icon(Icons.Rounded.HowToReg, contentDescription = t(R.string.badge_user), tint = FsColors.Accent, modifier = Modifier.size(16.px))
                Text(ageLabel(r.updatedAt), style = FsType.Small)
                if (own) Text(t(R.string.your_review), style = FsType.Small.copy(fontWeight = FontWeight(600), color = FsColors.Accent))
            }
            Text(r.body, style = FsType.Small.copy(color = FsColors.Text), maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

private enum class Reporting { No, Why, Sent, Failed }

/** A whole review, with a way to report it. */
@Composable
internal fun ReadReviewDialog(r: Review, report: suspend (ReviewReportReason) -> Boolean, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    var step by remember { mutableStateOf(Reporting.No) }
    val scope = rememberCoroutineScope()
    // The first button is the same one at every step and takes focus before the others go:
    // focus is lost when its button is removed.
    var sending by remember { mutableStateOf(false) }
    val send = { why: ReviewReportReason ->
        if (!sending) {
            sending = true
            runCatching { focus.requestFocus() }
            scope.launch { step = if (report(why)) Reporting.Sent else Reporting.Failed; sending = false }
        }
    }
    FsDialogShell(onDismissRequest = onClose, width = 860.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.px)) {
            Text(t(R.string.review_one), style = FsType.Eyebrow)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.px)) {
                Stars(r.stars.toDouble(), 28)
                r.author?.let { Text(it, style = FsType.Label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false)) }
                if (r.verified) Icon(Icons.Rounded.HowToReg, contentDescription = t(R.string.badge_user), tint = FsColors.Accent, modifier = Modifier.size(16.px))
                Text(ageLabel(r.updatedAt), style = FsType.Small)
            }
            DialogBody { Text(r.body, style = FsType.Body.copy(color = FsColors.Text)) }
            when (step) {
                Reporting.Why -> Text(t(R.string.report_why), style = FsType.Label)
                Reporting.Sent -> Text(t(R.string.report_sent), style = FsType.Label)
                Reporting.Failed -> Text(t(R.string.save_failed), style = FsType.Label.copy(color = FsColors.Warning))
                else -> {}
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm), verticalArrangement = Arrangement.spacedBy(FsSpacing.Xs)) {
                val asking = step == Reporting.Why
                val sent = step == Reporting.Sent
                FsButton(
                    t(if (asking) R.string.report_spam else if (sent) R.string.done else R.string.close),
                    { if (asking) send(ReviewReportReason.Spam) else onClose() },
                    Modifier.focusRequester(focus),
                    icon = if (asking) null else if (sent) Icons.Rounded.Check else Icons.Rounded.Close,
                )
                if (asking) {
                    FsButton(t(R.string.report_abusive), { send(ReviewReportReason.Abusive) })
                    FsButton(t(R.string.report_off_topic), { send(ReviewReportReason.OffTopic) })
                    FsButton(t(R.string.close), onClose, kind = ButtonKind.Ghost, icon = Icons.Rounded.Close)
                } else if (!sent) {
                    FsButton(t(R.string.report), { runCatching { focus.requestFocus() }; step = Reporting.Why }, kind = ButtonKind.Ghost, icon = Icons.Rounded.Flag)
                }
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { focus.requestFocus() } }
}

@Composable
private fun ConfirmDelete(onDelete: () -> Unit, onClose: () -> Unit) {
    val keep = remember { FocusRequester() }
    FsDialogShell(onDismissRequest = onClose, width = 640.px) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.px)) {
            Text(t(R.string.delete_review), style = grotesk(34, 700, tracking = -0.02f))
            Text(t(R.string.delete_review_text), style = FsType.Body)
            Row(Modifier.padding(top = 6.px), horizontalArrangement = Arrangement.spacedBy(FsSpacing.Sm)) {
                FsButton(t(R.string.cancel_delete), onClose, Modifier.focusRequester(keep))
                FsButton(t(R.string.delete), onDelete, Modifier.testTag("confirm-delete"), destructive = true, icon = Icons.Rounded.DeleteOutline)
            }
        }
    }
    LaunchedEffect(Unit) { delay(50); runCatching { keep.requestFocus() } }
}
