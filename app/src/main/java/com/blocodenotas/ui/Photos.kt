package com.blocodenotas.ui

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.TakePicture
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.blocodenotas.NotesApp
import com.blocodenotas.R
import java.io.File

@Composable
private fun notesApp() = LocalContext.current.applicationContext as NotesApp

/** Foto guardada no app; fica um retângulo neutro enquanto carrega ou se o arquivo sumiu. */
@Composable
fun Photo(
    name: String,
    description: String?,
    modifier: Modifier = Modifier,
    side: Int = 600,
    contentScale: ContentScale = ContentScale.Crop,
    placeholder: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f),
) {
    val photos = notesApp().photos
    val bitmap by produceState<Bitmap?>(photos.cached(name, side), name, side) { value = photos.load(name, side) }
    val image = bitmap
    if (image == null) Box(modifier.background(placeholder))
    else Image(remember(image) { image.asImageBitmap() }, description, modifier, contentScale = contentScale)
}

/** Capa de um cartão: a primeira foto e quantas mais existem. */
@Composable
fun PhotoCover(photos: List<String>, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(140.dp)) {
        Photo(photos.first(), stringResource(R.string.photo), Modifier.fillMaxSize())
        if (photos.size > 1) {
            Text(
                "+${photos.size - 1}",
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White,
            )
        }
    }
}

/** Fotos dentro do editor; encolhem com o teclado aberto para sobrar espaço para o texto. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhotoStrip(photos: List<String>, adding: Boolean, onRemove: (String) -> Unit, modifier: Modifier = Modifier) {
    var viewing by rememberSaveable { mutableStateOf<String?>(null) }
    val side by animateDpAsState(if (WindowInsets.isImeVisible) 72.dp else 148.dp, label = "fotos")
    LazyRow(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(photos, key = { _, name -> name }) { index, name ->
            Photo(
                name = name,
                description = stringResource(R.string.photo_number, index + 1),
                modifier = Modifier
                    .animateItem()
                    .size(side)
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { viewing = name },
            )
        }
        if (adding) {
            item(key = "adding") {
                Box(Modifier.size(side), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
    viewing?.takeIf { it in photos }?.let { start ->
        PhotoViewer(photos, start, onRemove = { viewing = null; onRemove(it) }, onDismiss = { viewing = null })
    }
}

@Composable
private fun PhotoViewer(photos: List<String>, start: String, onRemove: (String) -> Unit, onDismiss: () -> Unit) {
    var removing by remember { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            val pager = rememberPagerState(photos.indexOf(start)) { photos.size }
            HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
                var scale by remember { mutableFloatStateOf(1f) }
                var offset by remember { mutableStateOf(Offset.Zero) }
                val transform = rememberTransformableState { zoom, pan, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan * scale
                }
                Photo(
                    name = photos[page],
                    description = stringResource(R.string.photo_number, page + 1),
                    side = 2048,
                    contentScale = ContentScale.Fit,
                    placeholder = Color.Black,
                    modifier = Modifier
                        .fillMaxSize()
                        // Sem zoom, arrastar troca de foto em vez de mover a imagem.
                        .transformable(transform, canPan = { scale > 1f })
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            // Não deixa a foto sair inteira da tela.
                            val limitX = size.width * (scale - 1) / 2
                            val limitY = size.height * (scale - 1) / 2
                            translationX = offset.x.coerceIn(-limitX, limitX)
                            translationY = offset.y.coerceIn(-limitY, limitY)
                        },
                )
            }
            Row(Modifier.fillMaxWidth().safeDrawingPadding().padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                ViewerButton(onDismiss) { Icon(Icons.Default.Close, stringResource(R.string.close)) }
                ViewerButton({ removing = photos.getOrNull(pager.currentPage) }) {
                    Icon(Icons.Default.Delete, stringResource(R.string.remove_photo))
                }
            }
        }
    }
    removing?.let { name ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(stringResource(R.string.remove_photo_title)) },
            text = { Text(stringResource(R.string.remove_photo_body)) },
            confirmButton = {
                TextButton(onClick = { removing = null; onRemove(name) }) { Text(stringResource(R.string.remove)) }
            },
            dismissButton = { TextButton(onClick = { removing = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun ViewerButton(onClick: () -> Unit, icon: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(
            containerColor = Color.Black.copy(alpha = 0.5f),
            contentColor = Color.White,
        ),
        content = icon,
    )
}

/** Botão do editor para tirar uma foto ou escolher da galeria. */
@Composable
fun AddPhotoButton(onAdd: (List<Uri>) -> Unit) {
    val app = notesApp()
    var open by remember { mutableStateOf(false) }
    // O Android pode encerrar o app enquanto a câmera está aberta.
    var cameraFile by rememberSaveable { mutableStateOf<String?>(null) }
    val camera = rememberLauncherForActivityResult(TakePicture()) { taken ->
        val file = cameraFile?.let(::File)
        if (taken && file != null) onAdd(listOf(Uri.fromFile(file)))
    }
    val gallery = rememberLauncherForActivityResult(PickMultipleVisualMedia(20)) { if (it.isNotEmpty()) onAdd(it) }

    fun launch(start: () -> Unit) {
        open = false
        app.lock.expectReturn()
        try {
            start()
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(app, R.string.no_app_for_photo, Toast.LENGTH_LONG).show()
        }
    }

    Box {
        IconButton(onClick = { open = true }) {
            Icon(painterResource(R.drawable.ic_photo), stringResource(R.string.add_photo))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.take_photo)) },
                onClick = {
                    launch {
                        val file = app.photos.newCameraFile()
                        cameraFile = file.path
                        camera.launch(app.photos.shareUri(file))
                    }
                },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.choose_photos)) },
                onClick = { launch { gallery.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly)) } },
            )
        }
    }
}
