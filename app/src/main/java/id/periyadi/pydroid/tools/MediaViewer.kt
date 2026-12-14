package id.periyadi.pydroid.tools

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import id.periyadi.pydroid.util.bytes
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Foto & video yang bisa dibuka penampil bawaan. */
fun isViewable(f: File): Boolean = !f.isDirectory && FileCategory.of(f.name).let { it == FileCategory.IMAGES || it == FileCategory.VIDEO }

/**
 * Penampil foto & video bawaan PY-Droid (layar penuh): geser antar file di folder/kategori yang sama,
 * cubit/ketuk ganda untuk zoom foto, pemutar video Media3. Tombol "Buka dengan" tetap tersedia.
 */
@Composable
fun MediaViewer(items: List<File>, start: Int, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = !zoomed, key = { items[it].absolutePath }) { page ->
                val f = items[page]
                if (FileCategory.of(f.name) == FileCategory.VIDEO) {
                    VideoPage(f, active = pager.currentPage == page)
                } else {
                    ImagePage(f, onTap = { chrome = !chrome }, onZoom = { if (pager.currentPage == page) zoomed = it })
                }
            }
            AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut()) {
                val f = items.getOrNull(pager.currentPage)
                Row(
                    Modifier.fillMaxWidth().background(Color.Black.copy(alpha = 0.55f)).statusBarsPadding().padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, tr("Kembali", "Back"), tint = Color.White) }
                    Column(Modifier.weight(1f)) {
                        Text(f?.name ?: "", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${pager.currentPage + 1}/${items.size}" + (f?.let { " · " + it.length().bytes() } ?: ""), color = Color.White.copy(alpha = 0.75f))
                    }
                    if (f != null) {
                        IconButton(onClick = { FileOps.share(ctx, listOf(f.absolutePath)) }) { Icon(Icons.Rounded.Share, tr("Bagikan", "Share"), tint = Color.White) }
                        IconButton(onClick = { FileOpener.openExternal(ctx, f.absolutePath) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, tr("Buka dengan aplikasi lain", "Open with another app"), tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun ImagePage(f: File, onTap: () -> Unit, onZoom: (Boolean) -> Unit) {
    val conf = LocalConfiguration.current
    val target = with(LocalDensity.current) { maxOf(conf.screenWidthDp, conf.screenHeightDp).dp.roundToPx() } * 2
    val img by produceState<Result<ImageBitmap>?>(null, f.absolutePath) {
        value = withContext(Dispatchers.IO) { runCatching { decode(f, target).asImageBitmap() } }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(scale) { onZoom(scale > 1.01f) }
    val tState = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale <= 1.01f) Offset.Zero else offset + pan
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(f.absolutePath) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { if (scale > 1.01f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f },
                )
            }
            .transformable(tState, canPan = { scale > 1.01f }),
        contentAlignment = Alignment.Center,
    ) {
        when (val r = img) {
            null -> CircularProgressIndicator(color = Color.White)
            else -> r.fold(
                onSuccess = { bmp ->
                    Image(
                        bmp, f.name, contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
                    )
                },
                onFailure = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.BrokenImage, null, tint = Color.White.copy(alpha = 0.6f))
                        Text(tr("Foto tidak bisa ditampilkan — coba \"Buka dengan\"", "Can't show this photo — try \"Open with\""), color = Color.White.copy(alpha = 0.8f))
                    }
                },
            )
        }
    }
}

/** Dekode foto (orientasi EXIF otomatis benar) dengan resolusi secukupnya untuk layar. */
private fun decode(f: File, target: Int): Bitmap =
    ImageDecoder.decodeBitmap(ImageDecoder.createSource(f)) { dec, info, _ ->
        val w = info.size.width
        val h = info.size.height
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= target) sample *= 2
        dec.setTargetSampleSize(sample)
        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

@Composable
private fun VideoPage(f: File, active: Boolean) {
    val ctx = LocalContext.current
    if (!active) {
        // Halaman di samping: cukup thumbnail agar hanya satu pemutar yang hidup
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            FileThumb(f.absolutePath, FileCategory.VIDEO, size = 160.dp)
        }
        return
    }
    val player = remember(f.absolutePath) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(f)))
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { c ->
            PlayerView(c).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                this.player = player
                setShowNextButton(false)
                setShowPreviousButton(false)
                keepScreenOn = true
            }
        },
        update = { it.player = player },
        modifier = Modifier.fillMaxSize(),
    )
}
