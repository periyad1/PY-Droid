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

/** Satu foto/video untuk penampil: dari File Manager (ada [file]) atau dari aplikasi lain (hanya [uri]). */
data class ViewItem(val uri: Uri, val name: String, val video: Boolean, val size: Long = -1, val file: File? = null, val mime: String? = null) {
    val key: String get() = file?.absolutePath ?: uri.toString()

    companion object {
        fun of(f: File) = ViewItem(Uri.fromFile(f), f.name, FileCategory.of(f.name) == FileCategory.VIDEO, f.length(), f)
    }
}

/** Foto & video yang bisa dibuka penampil bawaan. */
fun isViewable(f: File): Boolean = !f.isDirectory && FileCategory.of(f.name).let { it == FileCategory.IMAGES || it == FileCategory.VIDEO }

/**
 * Penampil foto & video bawaan PY-Droid (layar penuh): geser antar file di folder/kategori yang sama,
 * cubit/ketuk ganda untuk zoom foto, pemutar video Media3. Tombol "Buka dengan" tetap tersedia.
 */
@Composable
fun MediaViewer(items: List<File>, start: Int, onClose: () -> Unit) =
    MediaViewerItems(remember(items) { items.map { ViewItem.of(it) } }, start, onClose = onClose)

/**
 * Penampil umum. [extraAction] (opsional) menambah tombol di bilah atas, mis. "Simpan salinan" untuk file dari aplikasi lain.
 */
@Composable
fun MediaViewerItems(
    items: List<ViewItem>,
    start: Int,
    extraAction: (@Composable (ViewItem) -> Unit)? = null,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val pager = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, userScrollEnabled = !zoomed, key = { items[it].key }) { page ->
                val f = items[page]
                if (f.video) {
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
                        Text("${pager.currentPage + 1}/${items.size}" + (f?.size?.takeIf { it >= 0 }?.let { " · " + it.bytes() } ?: ""), color = Color.White.copy(alpha = 0.75f))
                    }
                    if (f != null) {
                        extraAction?.invoke(f)
                        IconButton(onClick = { shareItem(ctx, f) }) { Icon(Icons.Rounded.Share, tr("Bagikan", "Share"), tint = Color.White) }
                        IconButton(onClick = { openWithItem(ctx, f) }) {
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
private fun ImagePage(f: ViewItem, onTap: () -> Unit, onZoom: (Boolean) -> Unit) {
    val ctx = LocalContext.current
    val conf = LocalConfiguration.current
    val target = with(LocalDensity.current) { maxOf(conf.screenWidthDp, conf.screenHeightDp).dp.roundToPx() } * 2
    val img by produceState<Result<ImageBitmap>?>(null, f.key) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val src = f.file?.let { ImageDecoder.createSource(it) } ?: ImageDecoder.createSource(ctx.contentResolver, f.uri)
                decode(src, target).asImageBitmap()
            }
        }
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
            .pointerInput(f.key) {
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
private fun decode(src: ImageDecoder.Source, target: Int): Bitmap =
    ImageDecoder.decodeBitmap(src) { dec, info, _ ->
        val w = info.size.width
        val h = info.size.height
        var sample = 1
        while (maxOf(w, h) / (sample * 2) >= target) sample *= 2
        dec.setTargetSampleSize(sample)
        dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

@Composable
private fun VideoPage(f: ViewItem, active: Boolean) {
    val ctx = LocalContext.current
    if (!active) {
        // Halaman di samping: cukup thumbnail agar hanya satu pemutar yang hidup
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val file = f.file
            if (file != null) FileThumb(file.absolutePath, FileCategory.VIDEO, size = 160.dp)
            else FileTypeGlyph(f.name, 96.dp)
        }
        return
    }
    val player = remember(f.key) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(f.uri))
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

private fun mimeOf(ctx: android.content.Context, f: ViewItem): String =
    f.mime ?: ctx.contentResolver.getType(f.uri) ?: if (f.video) "video/*" else "image/*"

private fun shareItem(ctx: android.content.Context, f: ViewItem) {
    val file = f.file
    if (file != null) { FileOps.share(ctx, listOf(file.absolutePath)); return }
    runCatching {
        ctx.startActivity(
            android.content.Intent.createChooser(
                android.content.Intent(android.content.Intent.ACTION_SEND).setType(mimeOf(ctx, f))
                    .putExtra(android.content.Intent.EXTRA_STREAM, f.uri)
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION),
                null,
            ),
        )
    }
}

/** "Buka dengan" aplikasi lain — PY-Droid sendiri tidak ditawarkan lagi agar tidak berputar. */
private fun openWithItem(ctx: android.content.Context, f: ViewItem) {
    val file = f.file
    if (file != null) { FileOpener.openExternal(ctx, file.absolutePath); return }
    runCatching {
        val view = android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(f.uri, mimeOf(ctx, f))
            .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = android.content.Intent.createChooser(view, tr("Buka dengan", "Open with")).putExtra(
            android.content.Intent.EXTRA_EXCLUDE_COMPONENTS,
            arrayOf(android.content.ComponentName(ctx, id.periyadi.pydroid.ViewerActivity::class.java)),
        )
        ctx.startActivity(chooser)
    }.onFailure {
        android.widget.Toast.makeText(ctx, tr("Tidak ada aplikasi lain untuk membukanya", "No other app can open it"), android.widget.Toast.LENGTH_SHORT).show()
    }
}
