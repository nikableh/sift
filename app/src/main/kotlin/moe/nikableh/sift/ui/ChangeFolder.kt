package moe.nikableh.sift.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import moe.nikableh.sift.Dest
import moe.nikableh.sift.R
import moe.nikableh.sift.SiftViewModel
import moe.nikableh.sift.Store

/** The review viewer's bottom bar: where the file goes, which opens the folder sheet, and the X from the list. */
@Composable
fun FolderToolbar(dest: String, colorIndex: Int, enabled: Boolean, onChange: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    val label = Store.labelFor(dest)
    val container = if (colorIndex >= 0) folderColor(colorIndex).tile() else MaterialTheme.colorScheme.inverseSurface
    val content = if (colorIndex >= 0) folderColor(colorIndex).ink() else MaterialTheme.colorScheme.inverseOnSurface
    HorizontalFloatingToolbar(
        expanded = true,
        modifier = modifier,
        // The bar sits on the picture, which can be any colour, so the shadow gives it its edge
        expandedShadowElevation = 6.dp,
    ) {
        Button(
            onClick = onChange,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = content),
            contentPadding = PaddingValues(start = 16.dp, end = 8.dp),
            modifier = Modifier.semantics { contentDescription = "Going to $label, change folder" },
        ) {
            Icon(painterResource(R.drawable.ic_arrow_forward), null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(4.dp))
            Icon(painterResource(R.drawable.ic_arrow_drop_down), null)
        }
        IconButton(onClick = onRemove, enabled = enabled, shapes = IconButtonDefaults.shapes()) {
            Icon(painterResource(R.drawable.ic_close), "Remove from selections")
        }
    }
}

/**
 * The sorting panel in a sheet, for files already queued. A tap sends them to that folder alone and closes the
 * sheet. With [onHold] a hold adds or takes off a folder and the sheet stays, as on the sorting screen
 */
@Composable
fun FolderSheet(
    vm: SiftViewModel,
    subtitle: String,
    going: Set<String>,
    onTap: (Dest) -> Unit,
    onHold: ((Dest) -> Boolean)?,
    onDismiss: () -> Unit,
) {
    val state = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                "Change folder",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 8.dp).semantics { heading() },
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.MiddleEllipsis,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 16.dp),
            )
            FolderTiles(vm.dests, landscape = false) { dest, modifier ->
                FolderTile(
                    dest,
                    selected = dest.path in going,
                    count = vm.counts[dest.path] ?: 0,
                    onTap = {
                        onTap(dest)
                        scope.launch { state.hide() }.invokeOnCompletion { onDismiss() }
                        true
                    },
                    onHold = onHold?.let { hold -> { hold(dest) } },
                    modifier = modifier,
                )
            }
            Text(
                if (onHold != null) "Tap a folder to send it there instead. Hold to add or take off a folder and stay"
                else "Tap a folder to send them all there instead",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 12.dp),
            )
        }
    }
}
