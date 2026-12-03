package moe.nikableh.sift.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Transition
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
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
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.launch
import moe.nikableh.sift.AlbumStat
import moe.nikableh.sift.Dest
import moe.nikableh.sift.Dialog
import moe.nikableh.sift.R
import moe.nikableh.sift.Screen
import moe.nikableh.sift.SiftViewModel
import moe.nikableh.sift.Store

/** Where the app opens and where Back from sorting lands. */
@Composable
fun HomeScreen(vm: SiftViewModel, snackbar: SnackbarHostState) {
    val step = when {
        !vm.allowed -> Step.Access
        vm.sources.isEmpty() || vm.dests.isEmpty() -> Step.Welcome
        else -> Step.Content
    }
    PaneSwap(step) {
        when (it) {
            Step.Access -> AccessScreen(vm, onAbout = { vm.open(Screen.About) })

            Step.Welcome -> SetupWelcome(vm)

            Step.Content -> Home(vm, snackbar)
        }
    }
}

/** The steps before a screen shows its content, in the order the user goes through them. */
enum class Step { Access, Welcome, Content }

/**
 * Slides between the steps the way screens slide in SiftApp: forward when access or folders come in,
 * back when they go away
 */
@Composable
fun PaneSwap(
    step: Step,
    transition: Transition<Step> = updateTransition(step, label = "step"),
    content: @Composable (Step) -> Unit,
) {
    val animationsOn = rememberAnimationsOn()
    val surface = MaterialTheme.colorScheme.surface
    transition.AnimatedContent(
        transitionSpec = { screenSlide(targetState > initialState, animationsOn) },
    ) {
        // Opaque, or the step sliding away shows through the one coming in
        Box(Modifier.fillMaxSize().background(surface)) { content(it) }
    }
}

@Composable
private fun Home(vm: SiftViewModel, snackbar: SnackbarHostState) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val content = rememberScrollState()
        var albumsOpen by rememberSaveable { mutableStateOf(false) }
        var orderOpen by rememberSaveable { mutableStateOf(false) }
        val scroll = TopAppBarDefaults.pinnedScrollBehavior()
        val direction = LocalLayoutDirection.current
        val title = @Composable {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                LauncherIcon(28.dp, DRAWING_UNITS)
                Text("Sift", Modifier.semantics { heading() })
            }
        }
        val about = @Composable {
            IconButton(
                onClick = { vm.open(Screen.About) },
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.iconButtonVibrantColors(),
            ) { Icon(painterResource(R.drawable.ic_info), "About") }
        }
        Scaffold(
            modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
            topBar = {
                TopAppBar(
                    title = title,
                    actions = {
                        UndoBatchAction(vm)
                        about()
                    },
                    scrollBehavior = scroll,
                )
            },
            bottomBar = { Actions(vm) },
            snackbarHost = { SnackbarHost(snackbar) },
        ) { padding ->
            val start = padding.calculateStartPadding(direction)
            val end = padding.calculateEndPadding(direction)
            val margin = pageMargins(maxWidth - start - end)
            Column(
                // Bottom padding before the scroll ends the viewport above the buttons, which have no background.
                // Top padding inside it lets the cards pass under the bar
                Modifier.fillMaxSize()
                    .padding(start = start, end = end, bottom = padding.calculateBottomPadding())
                    .verticalScroll(content)
                    .padding(top = padding.calculateTopPadding()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val cards = Modifier.padding(horizontal = margin)
                if (!vm.manageMedia) Box(cards) { MediaManagementCard(vm) }
                AlbumHero(vm, cards)
                Tiles(vm, cards, onAlbums = { albumsOpen = true }, onOrder = { orderOpen = true })
                Spacer(Modifier.height(8.dp))
            }
        }
        if (albumsOpen && vm.sources.isNotEmpty()) AlbumsSheet(vm, onDismiss = { albumsOpen = false })
        if (orderOpen && vm.sources.isNotEmpty()) OrderSheet(vm, onDismiss = { orderOpen = false })
    }
}

/**
 * Undo for the last Move, in the bar once there is one. In the bar it takes no height, so Home still fits the screen
 * with the queue's two buttons under it. The dialog it opens says how many files go back
 */
@Composable
private fun UndoBatchAction(vm: SiftViewModel) {
    val batch = vm.lastBatchInfo ?: return
    val label = "Undo last batch"
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = { if (!vm.preparing) vm.dialog = Dialog.ConfirmUndoBatch(batch) },
            shapes = IconButtonDefaults.shapes(),
            colors = IconButtonDefaults.iconButtonVibrantColors(),
        ) {
            if (vm.preparing) {
                Loading(Modifier.size(24.dp).semantics { contentDescription = "Getting ready to move back" })
            } else {
                Icon(painterResource(R.drawable.ic_history), label)
            }
        }
    }
}

/**
 * The albums as one coloured block: how much waits to be sorted, whose covers, and the way to add more.
 * Below it everything else on Home is a tile, so this is the one place the albums' own colour shows
 */
@Composable
private fun AlbumHero(vm: SiftViewModel, modifier: Modifier) {
    if (vm.sources.isEmpty()) return
    val sources = vm.shownAlbums
    val single = sources.singleOrNull()
    val scheme = MaterialTheme.colorScheme
    val accent = if (isSystemInDarkTheme()) scheme.primary.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.3f)
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = scheme.primaryContainer) {
        Box {
            // Decoration only. It fills the card's box without sizing it, and the card's shape crops it
            Box(Modifier.matchParentSize()) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(54.dp, (-46).dp).requiredSize(220.dp)
                        .clip(MaterialShapes.Cookie9Sided.toShape()).background(accent),
                )
            }
            BoxWithConstraints(Modifier.padding(20.dp)) {
                // Beside the covers the count only gets the rest of the row, so at large font sizes it goes under them
                val beside = maxWidth - 140.dp >= 140.dp * LocalDensity.current.fontScale
                val count = @Composable { modifier: Modifier -> HeroCount(vm, single, sources.size, modifier) }
                Column {
                    if (beside) {
                        Row(verticalAlignment = Alignment.Top) {
                            count(Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            HeroCovers(vm, sources, single)
                        }
                    } else {
                        HeroCovers(vm, sources, single)
                        Spacer(Modifier.height(16.dp))
                        count(Modifier)
                    }
                    Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        // The folder name is already above, so the middle of a long path is the part to lose
                        Text(
                            single ?: albumNames(sources),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = if (single != null) TextOverflow.MiddleEllipsis else TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(12.dp))
                        Button(onClick = { vm.pickAlbums() }, shapes = ButtonDefaults.shapes()) {
                            Icon(painterResource(R.drawable.ic_add), null, Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text("Add albums")
                        }
                    }
                }
            }
        }
    }
}

/** Which albums, then how many items they hold as the headline, or that they are being read */
@Composable
private fun HeroCount(vm: SiftViewModel, single: String?, albums: Int, modifier: Modifier) {
    val total = vm.photos.size
    Column(modifier) {
        Text(
            single?.let { File(it).name } ?: "$albums albums",
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() },
        )
        // TalkBack announces a live region most reliably when the changed text is its own
        Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
            // As tall as the number, so the card keeps its height when reading ends
            Box(Modifier.heightIn(min = 52.dp), contentAlignment = Alignment.CenterStart) {
                when {
                    vm.scanning -> Loading(Modifier.size(48.dp))
                    vm.allSorted -> Text("All sorted", style = MaterialTheme.typography.headlineMediumEmphasized)
                    total == 0 -> Text("No items", style = MaterialTheme.typography.headlineMediumEmphasized)
                    else -> Text(total.grouped(), style = MaterialTheme.typography.displayMediumEmphasized, maxLines = 1)
                }
            }
            Text(
                when {
                    vm.scanning -> if (single != null) "Reading the album" else "Reading the albums"
                    vm.allSorted -> "Nothing left to sort"
                    total == 0 -> "Nothing to sort here"
                    total == 1 -> "item to sort"
                    else -> "items to sort"
                },
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

/**
 * The first album's cover cut to the cookie the empty states use, with the next two as small round covers on it.
 * The boxes are drawn before the read, so the card keeps its height
 */
@Composable
private fun HeroCovers(vm: SiftViewModel, sources: List<String>, single: String?) {
    val placeholder = when {
        vm.scanning -> null
        vm.allSorted -> R.drawable.ic_check
        else -> R.drawable.ic_photo_library
    }
    val first = if (single != null) vm.photos.firstOrNull()?.file else vm.statOf(sources[0])?.cover
    val others = if (single != null) emptyList() else sources.drop(1).take(2).map { vm.statOf(it)?.cover }
    val ring = MaterialTheme.colorScheme.primaryContainer
    Box(if (others.isEmpty()) Modifier.size(104.dp) else Modifier.size(128.dp, 122.dp)) {
        Cover(first, placeholder, Modifier.size(104.dp), MaterialShapes.Cookie9Sided.toShape())
        others.forEachIndexed { i, file ->
            Cover(
                file,
                placeholder,
                Modifier.offset(66.dp + 26.dp * i, 84.dp).size(38.dp)
                    .border(3.dp, ring, CircleShape)
                    // The ring would draw over the cover's own outline, so the cover sits inside it
                    .padding(3.dp),
                CircleShape,
            )
        }
    }
}

/** "Camera, Screenshots" while the names fit a line, otherwise the first two and how many follow. */
private fun albumNames(sources: List<String>): String {
    val names = sources.map { File(it).name }
    return if (names.size <= 4) names.joinToString(", ") else "${names[0]}, ${names[1]}, and ${names.size - 2} more"
}

/** Square like a gallery thumbnail, or in the hero's shapes. The box is drawn before the read so rows keep their height */
@Composable
private fun Cover(file: File?, @DrawableRes placeholder: Int?, modifier: Modifier, shape: Shape) {
    Box(
        // An album without a photo to show gets a blank cover, which needs to stand off what it sits on.
        // The outline keeps pale photos, like screenshots, from melting into the card or the page. A one-pixel
        // line turns into half-covered pixels along the rounded corners and fades out there, so it is half a dp
        modifier.clip(shape).background(MaterialTheme.colorScheme.surface)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (placeholder != null) {
            Icon(painterResource(placeholder), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * Tiles sit one tone below the page in light and above it in dark, the far end of the ramp in each theme, so they
 * stand apart from the page either way. lithlog uses the same rule for its cards
 */
@Composable
private fun tileColor(): Color =
    if (isSystemInDarkTheme()) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainerLow

/** The albums, the destinations and the two read options, two by two. Rows grow together at large font sizes */
@Composable
private fun Tiles(vm: SiftViewModel, modifier: Modifier, onAlbums: () -> Unit, onOrder: () -> Unit) {
    if (vm.sources.isEmpty()) return
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AlbumsTile(vm, Modifier.weight(1f).fillMaxHeight(), onAlbums)
            DestinationsTile(vm, Modifier.weight(1f).fillMaxHeight())
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SubfoldersTile(vm, Modifier.weight(1f).fillMaxHeight())
            OrderTile(vm, Modifier.weight(1f).fillMaxHeight(), onOrder)
        }
    }
}

/** A picture or icons at the top, a title and a line under it at the bottom */
@Composable
private fun TileContent(top: @Composable () -> Unit, title: String, subtitle: String, subtitleColor: Color) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.SpaceBetween) {
        top()
        Column(Modifier.padding(top = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = subtitleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val TileHeight = 156.dp

@Composable
private fun AlbumsTile(vm: SiftViewModel, modifier: Modifier, onClick: () -> Unit) {
    val sources = vm.shownAlbums
    val color = tileColor()
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = TileHeight).semantics { onClick(label = "Show albums", action = null) },
        shape = MaterialTheme.shapes.extraLarge,
        color = color,
        contentColor = scheme.onSurface,
    ) {
        TileContent(
            top = {
                val covers = sources.take(3).map { path ->
                    if (sources.size == 1) vm.photos.firstOrNull()?.file else vm.statOf(path)?.cover
                }
                Box(Modifier.size(44.dp + 22.dp * (covers.size - 1), 44.dp)) {
                    // Drawn back to front, the first album on top, each ringed in the tile's colour
                    for (k in covers.indices.reversed()) {
                        Cover(
                            covers[k],
                            R.drawable.ic_photo_library,
                            Modifier.offset(22.dp * k, 0.dp).size(44.dp).border(3.dp, color, CircleShape).padding(3.dp),
                            CircleShape,
                        )
                    }
                }
            },
            title = if (sources.size == 1) "1 album" else "${sources.size} albums",
            subtitle = if (vm.sortedAlbums.isEmpty()) "Add or remove" else "${vm.sortedAlbums.size} sorted",
            subtitleColor = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun DestinationsTile(vm: SiftViewModel, modifier: Modifier) {
    val dests = vm.dests
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = { vm.open(Screen.Setup) },
        modifier = modifier.heightIn(min = TileHeight).semantics { onClick(label = "Change destinations", action = null) },
        shape = MaterialTheme.shapes.extraLarge,
        color = tileColor(),
        contentColor = scheme.onSurface,
    ) {
        TileContent(
            top = { MiniButtons(dests) },
            title = if (dests.size == 1) "1 destination" else "${dests.size} destinations",
            subtitle = "Add, arrange, rename",
            subtitleColor = scheme.onSurfaceVariant,
        )
    }
}

/**
 * The sorting buttons in miniature, two by two in their own tile colours and labels, as Destinations and the panel
 * under the photo draw them. Past four the last cell counts the rest
 */
@Composable
private fun MiniButtons(dests: List<Dest>) {
    val shown = if (dests.size <= 4) dests else dests.take(3)
    val more = dests.size - shown.size
    val scheme = MaterialTheme.colorScheme
    val cells = shown.map { MiniCell(it.label, folderColor(it.color).tile(), folderColor(it.color).ink()) } +
        if (more > 0) listOf(MiniCell("+$more", scheme.surfaceContainerHighest, scheme.onSurfaceVariant)) else emptyList()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        cells.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { MiniButton(it, Modifier.weight(1f)) }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private class MiniCell(val label: String, val color: Color, val ink: Color)

@Composable
private fun MiniButton(cell: MiniCell, modifier: Modifier) {
    Box(
        modifier.heightIn(min = 28.dp).clip(MaterialTheme.shapes.small).background(cell.color).padding(horizontal = 6.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(cell.label, style = MaterialTheme.typography.labelMedium, color = cell.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * A toggle as a tile: primaryContainer while subfolders are read, the plain tile colour while they aren't.
 * It has no ripple. A ripple only fades after the finger lifts, which is when the switch flips, so the two never
 * landed together. The press shows in the switch's thumb instead, and on release the thumb, the tile's colour and a
 * toggle haptic all change at once
 */
@Composable
private fun SubfoldersTile(vm: SiftViewModel, modifier: Modifier) {
    val on = vm.recursive
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val press = remember { MutableInteractionSource() }
    val effects = MaterialTheme.motionScheme.fastEffectsSpec<Color>()
    val color by animateColorAsState(if (on) scheme.primaryContainer else tileColor(), effects)
    val content by animateColorAsState(if (on) scheme.onPrimaryContainer else scheme.onSurface, effects)
    val secondary by animateColorAsState(if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant, effects)
    Surface(
        modifier = modifier.heightIn(min = TileHeight)
            .toggleable(value = on, interactionSource = press, indication = null, role = Role.Switch) {
                // The lock dialog can refuse turning off, so the haptic follows the state that results
                vm.changeRecursive(it)
                if (vm.recursive == it) haptic.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            },
        shape = MaterialTheme.shapes.extraLarge,
        color = color,
        contentColor = content,
    ) {
        TileContent(
            top = {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_account_tree), null)
                    Spacer(Modifier.weight(1f))
                    Switch(checked = on, onCheckedChange = null, interactionSource = press)
                }
            },
            title = "Subfolders",
            subtitle = if (on) "Included" else "Left out",
            subtitleColor = secondary,
        )
    }
}

private class Order(val value: Int, val label: String, val detail: String)

private val orders = listOf(
    Order(Store.ORDER_NEWEST, "Newest first", "The latest photos and videos come first"),
    Order(Store.ORDER_OLDEST, "Oldest first", "The earliest photos and videos come first"),
    Order(Store.ORDER_NAME, "By name", "In file name order"),
)

/**
 * The order, in the plain tile colour. On Home a coloured tile means a switch that is on, and the order has no on
 * state. It opens a sheet, like the albums tile
 */
@Composable
private fun OrderTile(vm: SiftViewModel, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = TileHeight).semantics { onClick(label = "Change order", action = null) },
        shape = MaterialTheme.shapes.extraLarge,
        color = tileColor(),
        contentColor = scheme.onSurface,
    ) {
        TileContent(
            top = { Icon(painterResource(R.drawable.ic_sort), null) },
            title = (orders.firstOrNull { it.value == vm.order } ?: orders[0]).label,
            subtitle = "Order",
            subtitleColor = scheme.onSurfaceVariant,
        )
    }
}

/** The three orders as a single choice. Choosing one applies it and closes the sheet */
@Composable
private fun OrderSheet(vm: SiftViewModel, onDismiss: () -> Unit) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                "Order",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp, bottom = 16.dp).semantics { heading() },
            )
            Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                orders.forEachIndexed { i, order ->
                    val chosen = vm.order == order.value
                    SegmentedListItem(
                        selected = chosen,
                        onClick = {
                            vm.changeOrder(order.value)
                            scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index = i, count = orders.size),
                        colors = segmentColors(),
                        modifier = Modifier.semantics { role = Role.RadioButton },
                        leadingContent = { RadioButton(selected = chosen, onClick = null) },
                        supportingContent = { Text(order.detail) },
                    ) { Text(order.label) }
                }
            }
            if (vm.shownAlbums.size > 1) {
                Text(
                    "All albums are sorted as one list",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, top = 12.dp),
                )
            }
        }
    }
}

/**
 * Each album with its count and a way to remove it, and the albums a Move emptied, opened from the albums tile.
 * Rows appear as the albums are read
 */
@Composable
private fun AlbumsSheet(vm: SiftViewModel, onDismiss: () -> Unit) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    val active = vm.activeAlbums
    // A sorted album holds nothing to count
    val albums = vm.albumStats.filter { it.path in active }
    val read = albums.map { it.path } == active
    val sorted = vm.sortedAlbums
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Row(Modifier.padding(start = 4.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Albums",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                FilledTonalButton(
                    onClick = {
                        scope.launch { state.hide() }.invokeOnCompletion {
                            onDismiss()
                            vm.pickAlbums()
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                ) {
                    Icon(painterResource(R.drawable.ic_add), null, Modifier.size(ButtonDefaults.IconSize))
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text("Add")
                }
            }
            val count = albums.size + (if (sorted.isNotEmpty()) 1 else 0)
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                Column(
                    Modifier.semantics { collectionInfo = CollectionInfo(albums.size, 1) },
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    albums.forEachIndexed { index, album -> AlbumRow(vm, album, index, count) }
                }
                if (!read) {
                    Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                        Loading(Modifier.semantics { contentDescription = "Reading the albums" })
                    }
                }
                if (sorted.isNotEmpty()) SortedRow(vm, sorted, count - 1, count)
            }
        }
    }
}

@Composable
private fun AlbumRow(vm: SiftViewModel, album: AlbumStat, index: Int, count: Int) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = segmentColors(),
        modifier = Modifier.semantics(mergeDescendants = true) {
            collectionItemInfo = CollectionItemInfo(index, 1, 0, 1)
        },
        leadingContent = {
            Cover(album.cover, R.drawable.ic_photo_library, Modifier.size(56.dp), MaterialTheme.shapes.small)
        },
        supportingContent = { PathText(album.path) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(items(album.total), style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { vm.askRemoveSource(album.path) }, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(R.drawable.ic_close), "Remove ${album.name}")
                }
            }
        },
    ) {
        Text(album.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Albums a Move emptied, in one row however many there are. They come back by themselves when they fill up again */
@Composable
private fun SortedRow(vm: SiftViewModel, sorted: List<String>, index: Int, count: Int) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index = index, count = count),
        colors = segmentColors(),
        leadingContent = {
            Cover(null, R.drawable.ic_check, Modifier.size(56.dp), MaterialTheme.shapes.small)
        },
        supportingContent = { Text(sorted.joinToString(", ") { File(it).name }, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        trailingContent = { TextButton(onClick = { vm.clearSorted() }) { Text("Clear") } },
    ) { Text(if (sorted.size == 1) "1 album sorted" else "${sorted.size} albums sorted") }
}

/** Start and Review sit at the bottom, in thumb reach. */
@Composable
private fun Actions(vm: SiftViewModel) {
    val size = ButtonDefaults.MediumContainerHeight
    val queued = vm.queued
    val elsewhere = queued - vm.queuedHere
    val ready = !vm.scanning && !vm.busy
    BoxWithConstraints {
        val wide = maxWidth >= 600.dp
        val insets = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
        val direction = LocalLayoutDirection.current
        val sides = insets.asPaddingValues().let { it.calculateStartPadding(direction) + it.calculateEndPadding(direction) }
        Column(
            Modifier.fillMaxWidth()
                .windowInsetsPadding(insets)
                .padding(horizontal = pageMargins(maxWidth - sides), vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val review = @Composable { modifier: Modifier, interactions: MutableInteractionSource? ->
                FilledTonalButton(
                    onClick = { vm.reviewSelections() },
                    enabled = ready,
                    shapes = ButtonDefaults.shapesFor(size),
                    interactionSource = interactions,
                    modifier = modifier.heightIn(min = size),
                ) {
                    Icon(painterResource(R.drawable.ic_checklist), null, Modifier.size(ButtonDefaults.iconSizeFor(size)))
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                    val style = ButtonDefaults.textStyleFor(size)
                    ButtonLabel(reviewLabel(vm), style)
                }
            }
            val start = @Composable { modifier: Modifier, interactions: MutableInteractionSource? ->
                // With nothing to sort the button leads to more albums, like the one on the sorting screen
                val add = !vm.scanning && vm.photos.isEmpty()
                Button(
                    onClick = { if (add) vm.pickAlbums() else vm.open(Screen.Sort) },
                    enabled = ready,
                    shapes = ButtonDefaults.shapesFor(size),
                    interactionSource = interactions,
                    modifier = modifier.heightIn(min = size),
                ) {
                    Icon(
                        painterResource(if (add) R.drawable.ic_add else R.drawable.ic_play_arrow),
                        null,
                        Modifier.size(ButtonDefaults.iconSizeFor(size)),
                    )
                    Spacer(Modifier.width(ButtonDefaults.iconSpacingFor(size)))
                    val style = ButtonDefaults.textStyleFor(size)
                    ButtonLabel(
                        when {
                            add -> "Add albums"
                            vm.index > 0 || vm.queuedHere > 0 -> "Continue sorting"
                            else -> "Start sorting"
                        },
                        style,
                    )
                }
            }
            if (elsewhere > 0 && !vm.scanning) {
                // The queue spans albums, and the count on the button covers all of it
                Text(
                    "Includes ${elsewhere.grouped()} queued in other albums",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
            if (wide) {
                val reviewInteractions = remember { MutableInteractionSource() }
                val startInteractions = remember { MutableInteractionSource() }
                // Two buttons always fit the width, so the overflow menu never shows
                ButtonGroup(
                    overflowIndicator = { ButtonGroupDefaults.OverflowIndicator(it) },
                    // A label that wraps makes its button taller, and the other one matches it
                    modifier = Modifier.height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (queued > 0) {
                        customItem(
                            buttonGroupContent = {
                                review(Modifier.weight(1f).fillMaxHeight().animateWidth(reviewInteractions), reviewInteractions)
                            },
                            menuContent = {},
                        )
                    }
                    customItem(
                        buttonGroupContent = {
                            start(Modifier.weight(1f).fillMaxHeight().animateWidth(startInteractions), startInteractions)
                        },
                        menuContent = {},
                    )
                }
            } else {
                if (queued > 0) review(Modifier.fillMaxWidth(), null)
                start(Modifier.fillMaxWidth(), null)
            }
        }
    }
}
