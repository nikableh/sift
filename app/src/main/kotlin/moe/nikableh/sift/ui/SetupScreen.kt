package moe.nikableh.sift.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SmallExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import moe.nikableh.sift.Dest
import moe.nikableh.sift.Dialog
import moe.nikableh.sift.Screen
import moe.nikableh.sift.SiftViewModel
import kotlin.math.ceil
import kotlin.math.roundToInt

/** The destination folders, drawn as the buttons under the photo. The albums are handled on Home. */
@Composable
fun SetupScreen(vm: SiftViewModel, snackbar: SnackbarHostState) {
    val scroll = TopAppBarDefaults.pinnedScrollBehavior()
    // By path, so a sheet whose destination was removed closes by itself
    var sheetFor by remember { mutableStateOf<String?>(null) }

    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text("Destinations", Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = { vm.back() }, shapes = IconButtonDefaults.shapes()) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") }
                },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = {
            SmallExtendedFloatingActionButton(
                text = { Text("Add destination") },
                icon = { Icon(Icons.Rounded.Add, null) },
                onClick = { vm.open(Screen.Picker(forSource = false)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        BoxWithConstraints {
            val start = padding.calculateStartPadding(direction)
            val end = padding.calculateEndPadding(direction)
            val margin = pageMargins(maxWidth - start - end)
            Column(
                Modifier.fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(
                        start = start + margin,
                        end = end + margin,
                        top = padding.calculateTopPadding(),
                        // The FAB's 56dp, the 16dp Scaffold keeps under it and a gap, so the last row stays clear of it
                        bottom = padding.calculateBottomPadding() + 88.dp,
                    ),
            ) {
                Text(
                    "Each destination becomes a button under the photo, laid out as below. Pressing it queues the photo " +
                        "for that destination, and nothing moves until you review and press Move. Hold a button to drag it " +
                        "elsewhere, or tap it to rename, move or remove it. For photos you want to delete, add a destination " +
                        "such as \"To delete\" and empty it later.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp, end = 4.dp, bottom = 16.dp).widthIn(max = 480.dp),
                )
                if (vm.dests.isNotEmpty()) DestGrid(vm) { sheetFor = it.path }
            }
        }
    }

    val open = vm.dests.firstOrNull { it.path == sheetFor }
    if (open != null) DestSheet(vm, open) { sheetFor = null }
}

/**
 * The folder buttons as the sorting screen lays them out in portrait, on a card like its panel.
 * They are cards here rather than buttons, because a dragged state belongs to cards
 */
@Composable
private fun DestGrid(vm: SiftViewModel, onOpen: (Dest) -> Unit) {
    val dests = vm.dests
    val n = dests.size
    val density = LocalDensity.current
    val cols = folderColumns(n, density.fontScale, landscape = false)
    val rows = ceil(n / cols.toFloat()).toInt()
    val rowHeight = folderRowHeight(density.fontScale)
    val gap = FolderGridGap
    val drag = remember { GridDrag() }
    val view = LocalView.current

    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        BoxWithConstraints(
            Modifier.padding(10.dp)
                .fillMaxWidth()
                .height(rowHeight * rows + gap * (rows - 1))
                .semantics { collectionInfo = CollectionInfo(rows, cols) },
        ) {
            val cellWidth = (maxWidth - gap * (cols - 1)) / cols
            with(density) {
                drag.cols = cols
                drag.rows = rows
                drag.cell = Offset(cellWidth.toPx(), rowHeight.toPx())
                drag.gap = gap.toPx()
                drag.bounds = Offset(maxWidth.toPx(), maxHeight.toPx())
            }
            Box(
                Modifier.fillMaxSize().pointerInput(Unit) {
                    // Watches before the tiles do, so it knows where the finger is when a long press lifts one
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        drag.finger = down.position
                        drag.pressed = true
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                drag.finger = change.position
                                if (drag.path != null) {
                                    // Kept from the scrolling page, which would otherwise take the drag over
                                    change.consume()
                                    if (drag.follow(vm)) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            drag.pressed = false
                            drag.drop()
                        }
                    }
                },
            ) {
                dests.forEachIndexed { i, dest ->
                    key(dest.path) {
                        DestTile(vm, dest, i, n, cellWidth, rowHeight, drag, onOpen)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DestTile(
    vm: SiftViewModel,
    dest: Dest,
    index: Int,
    count: Int,
    width: Dp,
    height: Dp,
    drag: GridDrag,
    onOpen: (Dest) -> Unit,
) {
    val view = LocalView.current
    val motion = MaterialTheme.motionScheme
    val interactions = remember { MutableInteractionSource() }
    val lifted = drag.path == dest.path
    val col = index % drag.cols
    val row = index / drag.cols
    val slot = drag.slot(index)

    // The tiles a drag passes slide to their new places. The lifted one follows the finger, and on release
    // it settles from where it was let go
    val place = remember { Animatable(slot, IntOffset.VectorConverter) }
    val spatial = motion.defaultSpatialSpec<IntOffset>()
    LaunchedEffect(slot, lifted) {
        if (lifted) return@LaunchedEffect
        drag.released.remove(dest.path)?.let { place.snapTo(it) }
        place.animateTo(slot, spatial)
    }
    val elevation by animateDpAsState(if (lifted) 8.dp else 0.dp, motion.fastSpatialSpec())

    val color = folderColor(dest.color)
    val ink = color.ink()
    val shape = MaterialTheme.shapes.large
    val moveEarlier = CustomAccessibilityAction("Move one place earlier") { vm.moveDest(index, index - 1); true }
    val moveLater = CustomAccessibilityAction("Move one place later") { vm.moveDest(index, index + 1); true }

    CompositionLocalProvider(LocalContentColor provides ink) {
        Box(
            Modifier
                .offset { if (lifted) drag.position() else place.value }
                .zIndex(if (lifted || place.isRunning) 1f else 0f)
                .size(width, height)
                .shadow(elevation, shape)
                .clip(shape)
                .background(color.tile())
                // Hold and drag is for fingers. TalkBack gets the same moves as actions
                .clearAndSetSemantics {
                    role = Role.Button
                    contentDescription = dest.label
                    onClick("Rename, move or remove") { onOpen(dest); true }
                    customActions = listOfNotNull(moveEarlier.takeIf { index > 0 }, moveLater.takeIf { index < count - 1 })
                    collectionItemInfo = CollectionItemInfo(row, 1, col, 1)
                }
                .combinedClickable(
                    interactionSource = interactions,
                    indication = ripple(),
                    onClick = { onOpen(dest) },
                    onLongClick = {
                        if (drag.pressed && drag.lift(dest.path, slot, interactions)) {
                            view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        }
                    },
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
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

/** The tile lifted by a long press, where the finger holds it, and the grid it moves through. In pixels */
private class GridDrag {
    var path by mutableStateOf<String?>(null)
    var finger by mutableStateOf(Offset.Zero)
    var pressed = false
    private var grab = Offset.Zero
    private var start: DragInteraction.Start? = null
    private var source: MutableInteractionSource? = null

    var cols = 1
    var rows = 1
    var cell = Offset.Zero
    var gap = 0f
    var bounds = Offset.Zero

    /** Where each tile was let go, for its settle animation to start from. */
    val released = mutableStateMapOf<String, IntOffset>()

    fun slot(index: Int): IntOffset =
        IntOffset(((index % cols) * (cell.x + gap)).roundToInt(), ((index / cols) * (cell.y + gap)).roundToInt())

    fun position(): IntOffset {
        val p = finger - grab
        return IntOffset(
            p.x.coerceIn(0f, (bounds.x - cell.x).coerceAtLeast(0f)).roundToInt(),
            p.y.coerceIn(0f, (bounds.y - cell.y).coerceAtLeast(0f)).roundToInt(),
        )
    }

    fun lift(path: String, slot: IntOffset, interactions: MutableInteractionSource): Boolean {
        if (this.path != null) return false
        grab = finger - Offset(slot.x.toFloat(), slot.y.toFloat())
        this.path = path
        source = interactions
        start = DragInteraction.Start().also { interactions.tryEmit(it) }
        return true
    }

    /** Moves the lifted tile to the cell under its middle. True when it changed places. */
    fun follow(vm: SiftViewModel): Boolean {
        val path = path ?: return false
        val list = vm.dests
        val at = list.indexOfFirst { it.path == path }
        if (at < 0) return false
        val p = position()
        val col = ((p.x + cell.x / 2) / (cell.x + gap)).toInt().coerceIn(0, cols - 1)
        val row = ((p.y + cell.y / 2) / (cell.y + gap)).toInt().coerceIn(0, rows - 1)
        val to = (row * cols + col).coerceIn(0, list.size - 1)
        if (to == at) return false
        vm.moveDest(at, to)
        return true
    }

    fun drop() {
        val path = path ?: return
        released[path] = position()
        start?.let { s -> source?.tryEmit(DragInteraction.Stop(s)) }
        start = null
        source = null
        this.path = null
    }
}

/** Rename, move and remove for one destination, with its full path, which the tiles have no room for. */
@Composable
private fun DestSheet(vm: SiftViewModel, dest: Dest, onDismiss: () -> Unit) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val closeThen = { action: () -> Unit ->
        scope.launch { state.hide() }.invokeOnCompletion {
            onDismiss()
            action()
        }
    }
    val index = vm.dests.indexOfFirst { it.path == dest.path }
    val color = folderColor(dest.color)
    val clear = Color.Transparent
    val rowColors = ListItemDefaults.colors(containerColor = clear, disabledContainerColor = clear)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Row(
            Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(MaterialTheme.shapes.medium).background(color.tile()))
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(dest.label, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Text(dest.path, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        ListItem(
            onClick = { closeThen { vm.dialog = Dialog.RenameDest(dest) } },
            leadingContent = { Icon(Icons.Rounded.Edit, null) },
            colors = rowColors,
        ) { Text("Rename") }
        // These stay open, so a destination can be walked several places along while the grid shows where it is
        ListItem(
            onClick = { vm.moveDest(index, index - 1) },
            enabled = index > 0,
            leadingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null) },
            colors = rowColors,
        ) { Text("Move one place earlier") }
        ListItem(
            onClick = { vm.moveDest(index, index + 1) },
            enabled = index < vm.dests.size - 1,
            leadingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null) },
            colors = rowColors,
        ) { Text("Move one place later") }
        ListItem(
            onClick = { closeThen { vm.askRemoveDest(dest) } },
            leadingContent = { Icon(Icons.Rounded.Close, null) },
            colors = rowColors,
        ) { Text("Remove") }
        Spacer(Modifier.height(8.dp))
    }
}
