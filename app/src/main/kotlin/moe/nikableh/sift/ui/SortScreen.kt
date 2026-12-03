package moe.nikableh.sift.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.text.format.Formatter
import android.view.HapticFeedbackConstants
import android.view.View
import android.webkit.MimeTypeMap
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorPosition
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import moe.nikableh.sift.Dest
import moe.nikableh.sift.Dialog
import moe.nikableh.sift.Gate
import moe.nikableh.sift.MediaView
import moe.nikableh.sift.R
import moe.nikableh.sift.Scanner
import moe.nikableh.sift.Screen
import moe.nikableh.sift.SiftViewModel
import moe.nikableh.sift.Store
import moe.nikableh.sift.VideoPlayer

/**
 * The sorting screen: one photo or video, one tap on a folder button queues it and shows the next.
 * [settled] is false while the screen is still sliding in or out
 */
@Composable
fun SortScreen(vm: SiftViewModel, snackbar: SnackbarHostState, settled: Boolean) {
    val context = LocalContext.current
    // Held above the two layouts, so turning the phone doesn't start the video over
    val player = remember { VideoPlayer(context.applicationContext) }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    // Reading, Empty, End and None all show the sorter, so a read doesn't slide it in over itself
    val step = when (vm.gate) {
        Gate.Permission -> Step.Access
        Gate.Setup -> Step.Welcome
        else -> Step.Content
    }
    val steps = updateTransition(step, label = "step")
    Playback(vm, player, settled && !steps.isRunning)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
        PaneSwap(step, steps) { shown ->
            when (shown) {
                Step.Access -> AccessScreen(vm)

                Step.Welcome -> SetupWelcome(vm)

                Step.Content -> BoxWithConstraints(Modifier.fillMaxSize()) {
                    // From the window width, not the orientation, so a portrait tablet gets the side panel
                    // and a narrow landscape window doesn't
                    val wide = maxWidth >= 600.dp
                    // Under the header and the folder buttons and as large as the screen, so an open photo
                    // can come up over them. Shared by the two layouts, so turning the phone keeps the zoom
                    val stage = remember { Stage() }
                    Media(vm, player, stage)
                    if (wide) {
                        // The fixed pane is 360dp at expanded window widths
                        val panelWidth = if (maxWidth >= 840.dp) 360.dp else 280.dp
                        Row(Modifier.fillMaxSize()) {
                            Viewer(vm, player, stage, Modifier.weight(1f).fillMaxHeight())
                            Panel(vm, landscape = true, Modifier.width(panelWidth).fillMaxHeight())
                        }
                    } else {
                        Column(Modifier.fillMaxSize()) {
                            Viewer(vm, player, stage, Modifier.weight(1f).fillMaxWidth())
                            Panel(vm, landscape = false, Modifier.fillMaxWidth())
                        }
                    }
                    PillsOverlay(vm, player, stage, snackbar, landscape = wide)
                    // Over the open video, which draws over everything above
                    VideoBarOverlay(vm, player, stage, Modifier.zIndex(2f))
                }
            }
        }
    }
}

/** How long the video on screen has to stay there before it starts. */
private const val VIDEO_START_MS = 200L

/** Starts the video on screen a moment after landing on it, and lets go of it when the screen moves on. */
@Composable
private fun Playback(vm: SiftViewModel, player: VideoPlayer, settled: Boolean) {
    val path = vm.current?.takeIf { it.video && vm.gate == Gate.None && !vm.busy && settled }?.path
    // The delay means tapping through an album at speed never gets as far as setting up a decoder
    VideoPlayback(player, path, vm.videoMuted, VIDEO_START_MS)
}

fun sharePhoto(context: Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val type = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
        ?: if (Scanner.isVideo(file.name)) "video/*" else "image/*"
    val send = Intent(Intent.ACTION_SEND).apply {
        setType(type)
        putExtra(Intent.EXTRA_STREAM, uri)
        // ClipData carries the read grant through the chooser and lets it show a preview
        clipData = ClipData.newRawUri(null, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, null))
}

/** Albums come first, because Destinations only holds where their photos go. */
@Composable
fun SetupWelcome(vm: SiftViewModel) {
    if (vm.sources.isEmpty()) {
        Welcome(
            icon = R.drawable.ic_photo_library_48,
            title = "Pick your albums",
            body = "Choose the albums whose photos you want to sort.",
            action = "Add albums",
        ) { vm.pickAlbums() }
    } else {
        Welcome(
            icon = R.drawable.ic_folder_open_48,
            title = "Pick your destinations",
            body = "Choose the folders the photos can go to. Each destination becomes a button under the photo.",
            action = "Set up destinations",
        ) { vm.open(Screen.Setup) }
    }
}

@Composable
fun Welcome(@DrawableRes icon: Int, title: String, body: String, action: String, onAction: () -> Unit) {
    Box(
        Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 480.dp).padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier.size(128.dp).clip(MaterialShapes.Cookie9Sided.toShape())
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(28.dp))
            Text(
                title,
                Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMediumEmphasized,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            BigButton(action, onAction)
        }
    }
}

@Composable
private fun BigButton(label: String, onClick: () -> Unit) {
    val size = ButtonDefaults.MediumContainerHeight
    Button(
        onClick = onClick,
        shapes = ButtonDefaults.shapesFor(size),
        modifier = Modifier.heightIn(size),
        contentPadding = ButtonDefaults.contentPaddingFor(size),
    ) {
        Text(label, style = ButtonDefaults.textStyleFor(size))
    }
}

/** Ties the photo's view, which covers the screen, to the room the header and the folder buttons leave for it. */
private class Stage {
    var view: MediaView? = null
    var screen: LayoutCoordinates? = null
    var slot: LayoutCoordinates? = null
    var raised by mutableStateOf(false)

    /** Opening or open, and not yet on its way back. Unlike [raised] it turns false as the close starts */
    var open by mutableStateOf(false)

    /** Whether the open video shows its bar. It opens without one, and a tap on the video flips it */
    var controls by mutableStateOf(false)

    /** On the way back after being open. A pinch also raises the photo before it opens, and only this tells the two apart */
    var closing by mutableStateOf(false)

    /** The room the video bar keeps under a photo that isn't open. */
    var barRoom: LayoutCoordinates? = null

    /** [barRoom] in the screen's coordinates, where [VideoBarOverlay] draws the bar. Null until both are laid out */
    var barSlot by mutableStateOf<IntRect?>(null)

    var barHeight by mutableIntStateOf(0)

    /** The slot in the screen's coordinates, where [PillsOverlay] lays out. Null until both are laid out */
    var slotRect by mutableStateOf<IntRect?>(null)

    /** The black the photo draws over the rest of the screen while it is out of its slot. */
    var scrim by mutableFloatStateOf(0f)

    /** Each pill under the photo, the flash pill too. Gone ones stay until [startClose] finds them detached */
    val pills = mutableSetOf<LayoutCoordinates>()

    /** [scrim] as the close began, and whether the photo then lay over most of the pills. */
    private var closeScrim = 1f
    private var closeCovered = false

    fun startClose() {
        closeScrim = scrim
        pills.removeAll { !it.isAttached }
        val screen = screen?.takeIf { it.isAttached }
        val page = view?.pager?.drawnPage
        if (screen == null || page == null || pills.isEmpty()) {
            closeCovered = false
            return
        }
        val photo = Rect(page.left, page.top, page.right, page.bottom)
        var area = 0f
        var hidden = 0f
        for (pill in pills) {
            val box = screen.localBoundingBoxOf(pill, clipBounds = false)
            val hit = box.intersect(photo)
            area += box.width * box.height
            if (hit.width > 0f && hit.height > 0f) hidden += hit.width * hit.height
        }
        // A photo dragged up only to the pills' top edge leaves them in sight, and hiding them for the fade would blink
        closeCovered = hidden > area / 2f
    }

    /** Over the photo, where they couldn't be seen until now, the lifted pills fade in from nothing. */
    fun pillsAlpha() = if (closeCovered) (1f - scrim / closeScrim.coerceAtLeast(0.01f)).coerceIn(0f, 1f) else 1f

    /** Out in the black the lifted pills get the same black over them, so they look as they did under it. */
    fun pillsDim() = if (closeCovered) 0f else scrim

    /** Straight to the view and not through state, which would show the photo in the wrong place for a frame. */
    fun place() {
        val screen = screen?.takeIf { it.isAttached } ?: return
        placeBar()
        val slot = slot?.takeIf { it.isAttached } ?: return
        val box = screen.localBoundingBoxOf(slot, clipBounds = false)
        view?.setSlot(box.left.roundToInt(), box.top.roundToInt(), box.right.roundToInt(), box.bottom.roundToInt())
        slotRect = box.roundToIntRect()
    }

    // An equal rect writes nothing, so a screen sliding in with both inside it recomposes nothing
    fun placeBar() {
        val screen = screen?.takeIf { it.isAttached } ?: return
        val room = barRoom?.takeIf { it.isAttached } ?: return
        barSlot = screen.localBoundingBoxOf(room, clipBounds = false).roundToIntRect()
    }
}

@Composable
private fun Media(vm: SiftViewModel, player: VideoPlayer, stage: Stage) {
    val gate = vm.gate
    val video = gate == Gate.None && vm.current?.video == true
    val raised = stage.raised
    // The header's back button is under the open photo, and leaving the screen from there would come as a surprise
    BackHandler(enabled = raised) { stage.view?.pager?.close() }
    if (raised && !isSystemInDarkTheme()) PaleBarIcons()

    AndroidView(
        factory = { context ->
            MediaView(context).apply {
                // The slot over it in Photo carries the description
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                pager.onSwipe = { vm.go(it) }
                pager.onZoomIn = { vm.loadSharper() }
                // An open photo has no bar, so flipping it there changes nothing anyone sees
                pager.onTap = { stage.controls = !stage.controls }
                pager.onRaise = {
                    stage.raised = it
                    if (!it) stage.closing = false
                }
                pager.onOpen = {
                    stage.open = it
                    stage.closing = !it && stage.raised
                    if (stage.closing) stage.startClose()
                    if (it) stage.controls = false
                }
                pager.onScrim = { stage.scrim = it }
                player.attach(surface)
                stage.view = this
                stage.place()
            }
        },
        update = {
            val pages = !vm.busy && (gate == Gate.None || gate == Gate.End)
            val bitmap = vm.bitmap
            it.pager.show(
                vm.bitmapPath, bitmap, vm.prevBitmap, vm.nextBitmap,
                canPrev = pages && vm.index > 0,
                canNext = pages && vm.index < vm.photos.size,
                animation = vm.animation,
            )
            // If the page under an open photo or video turns into a status card, it belongs under the header
            if (gate != Gate.None) it.pager.close()
            // The still frame's shape stands in until the decoder reports the video's own
            val aspect = player.aspect.takeIf { a -> a > 0f } ?: bitmap?.let { b -> b.width / b.height.toFloat() } ?: 0f
            it.video(aspect, show = video && player.showing && player.path == vm.bitmapPath)
        },
        onRelease = {
            player.detach(it.surface)
            stage.view = null
        },
        modifier = Modifier
            .fillMaxSize()
            // An open photo draws over the header and the buttons, and takes the touches meant for them
            .zIndex(if (raised) 1f else 0f)
            .onGloballyPositioned {
                stage.screen = it
                stage.place()
            },
    )
}

/** The light theme's dark clock and status icons can't be seen on the black behind an open photo. */
@Composable
fun PaleBarIcons() {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, view)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = false
        onDispose {
            // Read now, because a switch to the dark theme is one of the ways to get here
            val night = (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
            bars.isAppearanceLightStatusBars = !night
            bars.isAppearanceLightNavigationBars = !night
        }
    }
}

@Composable
private fun Viewer(vm: SiftViewModel, player: VideoPlayer, stage: Stage, modifier: Modifier) {
    val folder = vm.albumsLabel

    Column(modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Start))) {
        TopBar(vm, folder)
        Photo(
            vm, player, stage, folder,
            Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
                stage.slot = it
                stage.place()
            },
        )
    }
}

/** What lies over the photo, apart from [PillsOverlay]. The photo itself is [Media], under all of this. */
@Composable
private fun Photo(
    vm: SiftViewModel,
    player: VideoPlayer,
    stage: Stage,
    folder: String,
    modifier: Modifier,
) {
    val gate = vm.gate
    val video = gate == Gate.None && vm.current?.video == true
    val dayFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val current = vm.current
    // The picture itself is a plain view that TalkBack can't see, so the space it shows through names it
    val description = if (gate == Gate.None && current != null) {
        val kind = when {
            current.video -> vm.duration?.let { "Video, ${clock(it)}," } ?: "Video"
            vm.animation != null -> "Animated GIF"
            else -> "Photo"
        }
        "$kind ${(vm.index + 1).grouped()} of ${vm.photos.size.grouped()}, " + dayFormat.format(Date(current.mtime))
    } else {
        null
    }
    // The same pages a swipe may turn to. An open photo takes no swipes, so it offers no actions either
    val raised = stage.raised
    val pages = !raised && !vm.busy && (gate == Gate.None || gate == Gate.End)
    val turns = listOfNotNull(
        if (pages && vm.index > 0) CustomAccessibilityAction("Previous") { vm.go(-1); true } else null,
        if (pages && vm.index < vm.photos.size) CustomAccessibilityAction("Next") { vm.go(1); true } else null,
    )
    val tapLabel = when {
        gate != Gate.None || current == null -> null
        raised -> if (video && stage.open) (if (stage.controls) "Hide controls" else "Show controls") else null
        vm.bitmap == null -> null
        else -> "Open"
    }

    Box(
        modifier.semantics {
            if (description != null) contentDescription = description
            if (turns.isNotEmpty()) customActions = turns
            if (tapLabel != null) onClick(label = tapLabel) { stage.view?.pager?.performClick() ?: false }
            if (raised) paneTitle = if (video) "Video viewer" else "Photo viewer"
        },
    ) {
        when (gate) {
            Gate.Reading -> Status(Modifier.align(Alignment.Center), "Reading $folder") {
                Loading(Modifier.semantics { contentDescription = "Reading $folder" })
            }
            Gate.Empty -> Status(
                Modifier.align(Alignment.Center),
                if (vm.allSorted) "All sorted" else "No photos or videos in $folder",
                if (vm.allSorted) "Nothing is left in ${if (vm.sources.size == 1) folder else "these albums"}" else null,
            ) {
                BigButton("Add albums") { vm.pickAlbums() }
            }
            Gate.End -> Status(
                Modifier.align(Alignment.Center),
                "That was the last one",
                "${vm.queuedHere.grouped()} queued to move, ${vm.leftHere.grouped()} left",
            ) {
                if (vm.queued > 0) BigButton(reviewLabel(vm)) { vm.reviewSelections() }
            }
            else -> when {
                video && player.failed -> Status(Modifier.align(Alignment.Center), "Can't play this video", "You can still sort it with the destination buttons") {}
                // A video without a still frame can play all the same, and then it shows itself
                vm.decodeFailed && !(video && player.showing) -> {
                    Status(Modifier.align(Alignment.Center), "Can't display ${vm.current?.file?.name}", "You can still sort it with the destination buttons") {}
                }
            }
        }
    }
}

/**
 * The pills and the video bar's room at the bottom of the photo's slot, in a layer of their own. The photo draws over
 * them while it is out, and they come up over it as soon as it starts back. Otherwise the photo lands on them and
 * covers them until its glide ends
 */
@Composable
private fun PillsOverlay(vm: SiftViewModel, player: VideoPlayer, stage: Stage, snackbar: SnackbarHostState, landscape: Boolean) {
    val slot = stage.slotRect ?: return
    val view = LocalView.current
    val density = LocalDensity.current
    val video = vm.gate == Gate.None && vm.current?.video == true
    val lifted = stage.closing
    Box(
        Modifier
            .zIndex(if (lifted) 1.5f else 0f)
            .offset { IntOffset(slot.left, slot.top) }
            .size(with(density) { slot.width.toDp() }, with(density) { slot.height.toDp() })
            .graphicsLayer {
                if (lifted) {
                    alpha = stage.pillsAlpha()
                    // Keeps the black below to the pills' own pixels
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }
            .drawWithContent {
                drawContent()
                val dim = if (lifted) stage.pillsDim() else 0f
                if (dim > 0f) drawRect(Color.Black.copy(alpha = dim), blendMode = BlendMode.SrcAtop)
            },
    ) {
        Column(
            // Beside the folder panel nothing else keeps the pill and the bar off the navigation bar
            Modifier.align(Alignment.BottomCenter)
                .then(if (landscape) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier)
                .padding(bottom = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Above the pill and the video bar, so a snackbar never covers them or the folder buttons
            SnackbarHost(snackbar)
            val assigned = vm.assigned
            if (assigned.isNotEmpty()) {
                // Anchored at the bottom, so a pill that doesn't fit starts a row below and lifts the full ones
                FlowRow(
                    // The vertical padding keeps one row as tall as the flash pill, so a pill doesn't jump when it replaces it
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // The 48dp touch height would put 12dp more between rows
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        for (dest in assigned) {
                            FolderPill(Store.labelFor(dest), vm.colorOf(dest), Modifier.onGloballyPositioned { stage.pills += it }) {
                                if (vm.unassign(dest)) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                            }
                        }
                    }
                }
            } else {
                FlashPill(vm, Modifier.onGloballyPositioned { stage.pills += it })
            }
            if (video && !player.failed) {
                // Only room for the bar. VideoBarOverlay draws it above the photo, which would cover it as it opens
                val height = stage.barHeight.takeIf { it > 0 }?.let { with(LocalDensity.current) { it.toDp() } } ?: FloatingToolbarDefaults.ContainerSize
                Spacer(
                    Modifier.padding(horizontal = 16.dp).widthIn(max = 480.dp).fillMaxWidth().height(height)
                        .onGloballyPositioned {
                            stage.barRoom = it
                            stage.placeBar()
                        },
                )
            }
        }
    }
}

private enum class BarPlace { Under, Shown, Hidden }

/**
 * The one video bar, over everything so the open video never cuts it off. It slides between its room under the photo,
 * the bottom of the screen over the open video, and below the screen once a tap hides it
 */
@Composable
private fun VideoBarOverlay(vm: SiftViewModel, player: VideoPlayer, stage: Stage, modifier: Modifier) {
    val video = vm.gate == Gate.None && vm.current?.video == true && !player.failed
    val slot = stage.barSlot
    if (!video || slot == null) return
    val motion = MaterialTheme.motionScheme
    // Reduced motion puts the bar straight in its place
    val animationsOn = rememberAnimationsOn()
    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val insets = WindowInsets.safeDrawing
    val place = when {
        !stage.raised || stage.closing -> BarPlace.Under
        stage.open && stage.controls -> BarPlace.Shown
        else -> BarPlace.Hidden
    }
    BoxWithConstraints(modifier.fillMaxSize()) {
        val height = stage.barHeight.takeIf { it > 0 } ?: slot.height
        val left = insets.getLeft(density, layoutDirection)
        val right = insets.getRight(density, layoutDirection)
        val openX = left + (constraints.maxWidth - left - right - slot.width) / 2
        val openY = constraints.maxHeight - insets.getBottom(density) - with(density) { FloatingToolbarDefaults.ScreenOffset.roundToPx() } - height
        val target = when (place) {
            BarPlace.Under -> IntOffset(slot.left, slot.top)
            BarPlace.Shown -> IntOffset(openX, openY)
            // Clear of the screen with its shadow
            BarPlace.Hidden -> IntOffset(openX, constraints.maxHeight + with(density) { 8.dp.roundToPx() })
        }
        val offset = remember { Animatable(target, IntOffset.VectorConverter) }
        var settledPlace by remember { mutableStateOf(place) }
        LaunchedEffect(place, target) {
            val moving = place != settledPlace || offset.value != offset.targetValue
            settledPlace = place
            // A new layout with the bar where it was, such as turning the phone, puts it in its new spot at once
            when {
                !moving || !animationsOn -> offset.snapTo(target)
                // Out of the way quicker than it comes back
                place == BarPlace.Hidden -> offset.animateTo(target, motion.fastSpatialSpec())
                else -> offset.animateTo(target, motion.defaultSpatialSpec())
            }
        }
        // Off the screen once it gets there. Until the slide starts, the target is still the place it leaves
        if (place == BarPlace.Hidden && !offset.isRunning && offset.targetValue == target) return@BoxWithConstraints
        VideoBar(
            player,
            vm.videoMuted,
            vm::changeMuted,
            Modifier.offset { offset.value }
                .width(with(density) { slot.width.toDp() })
                .onSizeChanged { stage.barHeight = it.height }
                .then(
                    when (place) {
                        BarPlace.Under -> Modifier
                        // The toolbar takes no touches between its buttons, and one there would reach the video and hide the bar
                        BarPlace.Shown -> Modifier.pointerInput(Unit) {}
                        BarPlace.Hidden -> Modifier.clearAndSetSemantics {}
                    },
                ),
        )
    }
}

@Composable
private fun Status(modifier: Modifier, title: String, body: String? = null, extra: @Composable () -> Unit) {
    Column(
        modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            title,
            Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLargeEmphasized,
            textAlign = TextAlign.Center,
        )
        if (body != null) {
            Text(
                body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        extra()
    }
}

@Composable
private fun TopBar(vm: SiftViewModel, folder: String) {
    val context = LocalContext.current
    val dayFormat = remember { DateFormat.getDateInstance(DateFormat.MEDIUM) }
    val timeFormat = remember { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT) }
    val photo = vm.current
    val idle = !vm.busy && !vm.scanning
    var menu by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxWidth()) {
        val review = @Composable {
            // The end card has its own Review, and two buttons for one action is one too many
            if (vm.gate != Gate.End) {
                val label = if (vm.queued > 0) "Review, ${items(vm.queued)}" else "Review"
                val height = ButtonDefaults.MinHeight
                val padding = ButtonDefaults.contentPaddingFor(height, hasStartIcon = true)
                val direction = LocalLayoutDirection.current
                // The count lives on the badge, so the button keeps one width whatever the number. BadgedBox would
                // hang it past the anchor's end, which here is near the screen edge, so it sits on the corner.
                // The 4dp brings the edge level with the back button's pressed shape on the other side
                Box(Modifier.padding(end = 4.dp)) {
                    Button(
                        onClick = { vm.reviewSelections() },
                        shapes = ButtonDefaults.shapes(),
                        enabled = vm.queued > 0 && idle,
                        // The extra end room keeps a three digit badge off the label
                        contentPadding = PaddingValues(
                            start = padding.calculateStartPadding(direction),
                            top = padding.calculateTopPadding(),
                            end = padding.calculateEndPadding(direction) + 8.dp,
                            bottom = padding.calculateBottomPadding(),
                        ),
                        modifier = Modifier.semantics { contentDescription = label },
                    ) {
                        Icon(painterResource(R.drawable.ic_checklist), null, Modifier.size(ButtonDefaults.iconSizeFor(height)))
                        Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(height)))
                        Text("Review", Modifier.clearAndSetSemantics {})
                    }
                    if (vm.queued > 0) {
                        // Half on the button and half on the bar, no colour role stands out from both, since
                        // primary and surface sit at opposite tones. A ring in the bar's colour cuts it off
                        // from the button, so it only has to stand out from the bar
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .background(MaterialTheme.colorScheme.surface, CircleShape)
                                .padding(2.dp),
                        ) {
                            Badge(
                                Modifier.clearAndSetSemantics {},
                                containerColor = MaterialTheme.colorScheme.tertiary,
                                contentColor = MaterialTheme.colorScheme.onTertiary,
                            ) {
                                Text(if (vm.queued > 999) "999+" else vm.queued.grouped())
                            }
                        }
                    }
                }
            }
        }
        // Not tied to idle, because the system Back it mirrors works during a move too
        val back = @Composable {
            BarTooltip("Back") {
                IconButton(onClick = { vm.back() }, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_arrow_back), "Back")
                }
            }
        }
        val title = if (photo == null) folder else vm.titleOf(photo)
        // With no photo the details line is gone, and the title alone would make a thin pressed shape
        val menuTarget = Modifier
            .heightIn(min = 48.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = idle, onClickLabel = "Open menu", role = Role.Button) { menu = true }
            .semantics { stateDescription = if (menu) "Expanded" else "Collapsed" }

        TopAppBar(
            title = {
                // The menu hangs off the details, so the panel under the photo holds nothing but folder buttons
                Column(
                    Modifier.fillMaxWidth().then(menuTarget).padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The album leads. With several of them it is what changes from one photo to the next
                        Text(
                            title,
                            Modifier.weight(1f, fill = false),
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            // Album at the start and the photo's own folder at the end both say where it is
                            overflow = TextOverflow.MiddleEllipsis,
                        )
                        Icon(painterResource(R.drawable.ic_arrow_drop_down), null, Modifier.size(20.dp))
                    }
                    if (photo != null) {
                        val details = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                        val color = MaterialTheme.colorScheme.onSurfaceVariant
                        Row {
                            // The position never gets cut. When even a line of its own is too narrow it breaks
                            // after the slash, which a no-break space keeps with the first number
                            Text("${(vm.index + 1).grouped()} / ${vm.photos.size.grouped()}", style = details, color = color)
                            // A video's length, once its still frame is in
                            vm.duration?.let { Text("  ·  ${clock(it)}", style = details, color = color, maxLines = 1) }
                            // The date gives way first. The menu has it in full, with the name and the size
                            Text(
                                "  ·  ${dayFormat.format(Date(photo.mtime))}",
                                Modifier.weight(1f, fill = false),
                                style = details,
                                color = color,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            },
            navigationIcon = back,
            actions = { review() },
            // The viewer already keeps clear of the status bar and the start side
            windowInsets = WindowInsets(0),
        )
        // Hangs off the bar as a whole
        SortMenu(
            vm,
            photo?.file,
            photo?.let { "${Formatter.formatShortFileSize(context, it.size)}  ·  ${timeFormat.format(Date(it.mtime))}" },
            expanded = menu,
        ) { menu = false }
    }
}

/** Opens from the header and leads with what the header has no room for: the photo's name, size, time and folder. */
@Composable
private fun SortMenu(vm: SiftViewModel, file: File?, details: String?, expanded: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val items = buildList {
        if (file != null) add(Triple("Share", R.drawable.ic_share) { sharePhoto(context, file) })
        if (vm.photos.isNotEmpty()) {
            add(
                Triple("Go to photo", R.drawable.ic_numbers) {
                    vm.dialog = Dialog.GoToPhoto((vm.index + 1).coerceAtMost(vm.photos.size), vm.photos.size)
                },
            )
        }
        add(Triple(if (vm.sources.size == 1) "Reload album" else "Reload albums", R.drawable.ic_refresh) { vm.reload() })
    }
    DropdownMenuPopup(
        expanded = expanded,
        onDismissRequest = onDismiss,
        // The widest menu M3 allows, always. With a short name and path it shrank to a cramped box
        modifier = Modifier.width(280.dp),
        // Lines it up 12dp in from the bar's start, where the full width menu used to start
        popupPositionProvider = MenuDefaults.rememberDropdownMenuPopupPositionProvider(
            MenuAnchorPosition.Below,
            DpOffset(12.dp, 0.dp),
        ),
    ) {
        // One group with a divider: a gap between two groups let the photo show through
        DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 1), modifier = Modifier.fillMaxWidth()) {
            if (file != null) {
                Column(
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
                    Text(file.name, style = MaterialTheme.typography.titleSmall)
                    if (details != null) Text(details, style = MaterialTheme.typography.bodySmall, color = quiet)
                    // The whole path of its folder. Two albums can share a name and differ only here
                    file.parent?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = quiet) }
                }
                HorizontalDivider(Modifier.padding(MenuDefaults.HorizontalDividerPadding))
            }
            items.forEachIndexed { index, (label, icon, action) ->
                DropdownMenuItem(
                    onClick = {
                        onDismiss()
                        action()
                    },
                    text = { Text(label) },
                    shape = MenuDefaults.itemShape(index, items.size).shape,
                    leadingIcon = { Icon(painterResource(icon), null) },
                    // The details text can set a group wider than the item would take on its own
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/** Brief confirmation of the folder just tapped, placed off the middle of the next photo. */
@Composable
private fun FlashPill(vm: SiftViewModel, modifier: Modifier) {
    val flash = vm.flash ?: return
    val alpha = remember { Animatable(0f) }
    val fade = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    LaunchedEffect(flash.id) {
        alpha.snapTo(1f)
        delay(250)
        alpha.animateTo(0f, fade)
        // Consumed, so coming back to this spot later doesn't replay a stale confirmation
        vm.flashShown(flash.id)
    }
    FolderPill(
        flash.label,
        flash.colorIndex,
        modifier
            // As tall as the queued pill that takes its place, which keeps its touch height
            .minimumInteractiveComponentSize()
            .semantics { liveRegion = LiveRegionMode.Polite }
            .graphicsLayer { this.alpha = alpha.value },
    )
}

@Composable
private fun Panel(vm: SiftViewModel, landscape: Boolean, modifier: Modifier) {
    val shape = if (landscape) {
        MaterialTheme.shapes.extraLarge.copy(topEnd = ZeroCornerSize, bottomEnd = ZeroCornerSize)
    } else {
        MaterialTheme.shapes.extraLarge.copy(bottomStart = ZeroCornerSize, bottomEnd = ZeroCornerSize)
    }
    val sides = if (landscape) {
        WindowInsetsSides.Vertical + WindowInsetsSides.End
    } else {
        WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom
    }
    Surface(modifier, shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(sides)).padding(10.dp)) {
            FolderGrid(vm, landscape)
        }
    }
}

/** Columns of the folder buttons for [n] folders. Destinations lays its grid out the same way in portrait. */
fun folderColumns(n: Int, fontScale: Float, landscape: Boolean): Int = when {
    landscape -> if (n <= 5) 1 else 2
    n <= 3 -> n
    n == 4 -> 2
    n <= 6 || n == 9 -> 3
    // A quarter of a phone holds about four letters at a large font size
    fontScale >= 1.5f -> 3
    else -> 4
}.coerceAtLeast(1)

/** Rows grow with the font size, or a large font leaves no room for the label under the count. */
fun folderRowHeight(fontScale: Float): Dp = ButtonDefaults.MediumContainerHeight * fontScale.coerceAtLeast(1f).pow(0.8f)

val FolderGridGap = 8.dp

/** Folder buttons keep a fixed position per folder, so the thumb learns where each one is. */
@Composable
private fun FolderGrid(vm: SiftViewModel, landscape: Boolean) {
    FolderTiles(vm.dests, landscape) { dest, modifier ->
        FolderTile(
            dest,
            selected = dest.path in vm.assigned,
            count = vm.counts[dest.path] ?: 0,
            onTap = { vm.assign(dest) },
            onHold = { vm.hold(dest) },
            modifier = modifier,
        )
    }
}

/** The sorting panel's layout, shared with the sheet that changes a queued photo's folder. */
@Composable
fun FolderTiles(dests: List<Dest>, landscape: Boolean, tile: @Composable (Dest, Modifier) -> Unit) {
    val n = dests.size
    val fontScale = LocalDensity.current.fontScale
    val cols = folderColumns(n, fontScale, landscape)
    val rows = ceil(n / cols.toFloat()).toInt()
    val rowHeight = folderRowHeight(fontScale)
    val gap = FolderGridGap

    val grid = @Composable {
        Column(
            Modifier.semantics { collectionInfo = CollectionInfo(rows, cols) },
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (r in 0 until rows) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (c in 0 until cols) {
                        val i = r * cols + c
                        if (i < n) {
                            tile(
                                dests[i],
                                Modifier.weight(1f).height(rowHeight)
                                    .semantics { collectionItemInfo = CollectionItemInfo(r, 1, c, 1) },
                            )
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
    when {
        landscape -> Column(Modifier.fillMaxHeight().verticalScroll(rememberScrollState())) { grid() }
        // Past three rows the grid scrolls, and half a row peeks out to show there is more
        rows > 3 -> Column(Modifier.height(rowHeight * 3.5f + gap * 3).verticalScroll(rememberScrollState())) { grid() }
        else -> grid()
    }
}

/**
 * One folder button. [onTap] and [onHold] return whether anything changed, so a buzz only comes with a
 * visible change. Without [onHold] a press only taps
 */
@Composable
fun FolderTile(
    dest: Dest,
    selected: Boolean,
    count: Int,
    onTap: () -> Boolean,
    onHold: (() -> Boolean)?,
    modifier: Modifier,
) {
    val view = LocalView.current
    val color = folderColor(dest.color)
    val ink = color.ink()

    // A hold adds the folder and stays on the photo, so one photo can go to several folders.
    // The library Button has no long click, so the hold is timed from its press
    val interactions = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    val longPress = LocalViewConfiguration.current.longPressTimeoutMillis
    val hold by rememberUpdatedState(onHold)
    LaunchedEffect(interactions) {
        interactions.interactions.collectLatest { i ->
            if (i is PressInteraction.Press) {
                held = false
                val h = hold ?: return@collectLatest
                delay(longPress)
                held = true
                if (h()) view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            }
        }
    }

    Box(modifier) {
        Button(
            onClick = {
                if (held) held = false
                else if (onTap()) view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
            },
            interactionSource = interactions,
            // Past about 16dp the corner curve reaches the badge and the selection ring cuts through it
            shapes = ButtonDefaults.shapes(shape = MaterialTheme.shapes.large, pressedShape = ButtonDefaults.mediumPressedShape),
            colors = ButtonDefaults.buttonColors(containerColor = color.tile(), contentColor = ink),
            // A ring marks the queued folder. Brightness alone is too subtle on a light panel
            border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.fillMaxSize().semantics {
                this.selected = selected
                if (onHold != null) onLongClick(label = if (selected) "Take off and stay" else "Add and stay") { onHold() }
                val state = listOfNotNull(
                    if (selected) "This photo is queued here" else null,
                    if (count > 0) "${count.grouped()} queued" else null,
                ).joinToString()
                if (state.isNotEmpty()) stateDescription = state
            },
        ) {
            Column(Modifier.fillMaxSize().padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 4.dp)) {
                // The badge row is laid out even at zero, so a label never moves when its first count shows up,
                // and the badge sits above the label instead of over it
                Badge(
                    Modifier.align(Alignment.End)
                        .then(if (count > 0) Modifier else Modifier.alpha(0f))
                        .clearAndSetSemantics {},
                    containerColor = ink,
                    contentColor = color.tile(),
                ) {
                    val badge = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
                    Text(
                        if (count > 999) "999+" else count.grouped(),
                        Modifier.wrapContentHeight(Alignment.CenterVertically, unbounded = true),
                        style = badge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = shrinkToFit(badge),
                    )
                }
                Row(
                    Modifier.weight(1f).fillMaxWidth().padding(end = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // A line height relative to the size, so two shrunk lines fit where two full ones would not
                    val style = ButtonDefaults.textStyleFor(ButtonDefaults.MediumContainerHeight).copy(lineHeight = 1.25.em)
                    Text(
                        dest.label,
                        style = style,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        autoSize = shrinkToFit(style, minRatio = 0.4f),
                    )
                }
            }
        }
    }
}
