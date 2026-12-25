package eu.clearbudget.app.ui.receipt

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.clearbudget.app.R
import eu.clearbudget.app.ui.Message
import eu.clearbudget.app.ui.Messages
import eu.clearbudget.app.ui.theme.clearColors
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The photo of a form: its file [name], or null without one. */
class ReceiptField(val name: String?, val onChange: (String?) -> Unit)

/** What the photo button of a form shows and does. */
class ReceiptButton(val text: String, val filled: Boolean, val action: String, val onClick: () -> Unit)

/**
 * Camera, photo picker and dialogs for [field]. Call it once at the top of a form, not in the part that
 * changes when the phone is turned: a photo is often taken with the phone on its side.
 */
@Composable
fun receiptPicker(field: ReceiptField, viewModel: ReceiptViewModel = viewModel()): ReceiptButton {
    var choosing by rememberSaveable { mutableStateOf(false) }
    var showing by rememberSaveable { mutableStateOf(false) }
    // Saved, because Android may end the app while the camera is open.
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val importing by viewModel.importing.collectAsStateWithLifecycle()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val file = cameraFile?.let(::File)
        cameraFile = null
        when {
            file == null -> Unit
            taken -> viewModel.import(Uri.fromFile(file), temporary = file, onDone = field.onChange)
            else -> viewModel.discard(file)
        }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.import(uri, onDone = field.onChange)
    }
    val file = field.name?.let(viewModel::file)
    val missing = remember(field.name, showing) { file?.exists() == false }

    if (choosing) {
        ChooseDialog(
            onCamera = {
                choosing = false
                val target = viewModel.camera.create()
                if (target == null) {
                    Messages.showSaveFailed()
                } else {
                    cameraFile = target.path
                    try {
                        camera.launch(viewModel.camera.uri(target))
                    } catch (_: ActivityNotFoundException) {
                        cameraFile = null
                        viewModel.discard(target)
                        Messages.show(Message({ stringResource(R.string.no_camera) }))
                    }
                }
            },
            onGallery = {
                choosing = false
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            },
            onRemove = if (missing) ({ choosing = false; field.onChange(null) }) else null,
            onDismiss = { choosing = false },
        )
    }
    if (showing && file != null) {
        PhotoDialog(
            file = file,
            onReplace = { showing = false; choosing = true },
            onRemove = { showing = false; field.onChange(null) },
            onDismiss = { showing = false },
        )
    }
    if (importing) ReadingDialog()

    val hasPhoto = file != null && !missing
    return ReceiptButton(
        text = stringResource(if (missing) R.string.photo_missing else R.string.photo),
        filled = hasPhoto,
        action = stringResource(if (hasPhoto) R.string.show_photo else R.string.add_photo),
        onClick = { if (hasPhoto) showing = true else choosing = true },
    )
}

@Composable
private fun ChooseDialog(onCamera: () -> Unit, onGallery: () -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.photo)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ChooseRow(Icons.Outlined.PhotoCamera, stringResource(R.string.take_photo), onCamera)
                ChooseRow(Icons.Outlined.PhotoLibrary, stringResource(R.string.pick_photo), onGallery)
                onRemove?.let { ChooseRow(Icons.Outlined.Delete, stringResource(R.string.remove_photo), it) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ChooseRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = clearColors.body)
        Spacer(Modifier.width(16.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
    }
}

/** Cannot be tapped away: the photo belongs to the Entry that is saved next. */
@Composable
private fun ReadingDialog() {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        text = {
            Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(32.dp))
                Spacer(Modifier.width(16.dp))
                Text(stringResource(R.string.reading_photo), color = clearColors.heading)
            }
        },
        confirmButton = {},
    )
}

/** The photo over the whole screen; two fingers enlarge it. */
@Composable
private fun PhotoDialog(file: File, onReplace: () -> Unit, onRemove: () -> Unit, onDismiss: () -> Unit) {
    val picture by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(file.path)?.asImageBitmap() }
    }
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        // A dialog is a window of its own: its bar icons follow the phone, not the appearance chosen in the app.
        val view = LocalView.current
        val lightPage = clearColors.page.luminance() > 0.5f
        SideEffect {
            val window = (view.parent as? DialogWindowProvider)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightPage
                isAppearanceLightNavigationBars = lightPage
            }
        }
        Column(Modifier.fillMaxSize().background(clearColors.page).safeDrawingPadding()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = stringResource(R.string.close), tint = clearColors.heading)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) { picture?.let { ZoomableImage(it) } }
            FlowRow(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = onReplace, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.replace_photo)) }
                TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.remove_photo)) }
            }
        }
    }
}

@Composable
private fun ZoomableImage(picture: ImageBitmap) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 4f)
        // Never further than the edge of the enlarged picture.
        val maxX = size.width * (scale - 1) / 2
        val maxY = size.height * (scale - 1) / 2
        offset = Offset((offset.x + pan.x).coerceIn(-maxX, maxX), (offset.y + pan.y).coerceIn(-maxY, maxY))
    }
    Image(
        picture,
        contentDescription = stringResource(R.string.photo),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .clipToBounds()
            .onSizeChanged { size = it }
            .transformable(state)
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
    )
}
