package id.periyadi.pydroid.tools

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Tekan lama lalu seret untuk memilih rentang (seperti Google Foto).
 * - Tekan lama lalu lepas tanpa pindah item → [onEnd] dengan moved = false (dipakai untuk menu aksi).
 * - Tekan lama lalu seret → [onOver] dipanggil setiap jari melewati item lain; gulir biasa tidak terganggu
 *   karena gerakan baru "diambil" setelah tekan lama terdeteksi.
 * [onEdge] menerima posisi jari selama menyeret (Offset.Unspecified saat selesai) untuk gulir otomatis di tepi.
 */
fun Modifier.longPressDragSelect(
    enabled: Boolean,
    hit: (Offset) -> Int?,
    onStart: (Int) -> Unit,
    onOver: (Int) -> Unit,
    onEnd: (moved: Boolean) -> Unit,
    onEdge: (Offset) -> Unit,
    haptic: () -> Unit,
): Modifier = if (!enabled) this else pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = hit(down.position) ?: return@awaitEachGesture
        // Tunggu sampai batas tekan lama; batal bila jari diangkat atau bergeser (= gulir biasa).
        val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
            while (true) {
                val e = awaitPointerEvent(PointerEventPass.Initial)
                val c = e.changes.firstOrNull { it.id == down.id }
                if (c == null || !c.pressed || (c.position - down.position).getDistance() > viewConfiguration.touchSlop) break
            }
        }
        if (ended != null) return@awaitEachGesture

        haptic()
        onStart(start)
        var last = start
        var moved = false
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            val c = e.changes.firstOrNull { it.id == down.id } ?: break
            c.consume() // gerakan ini milik seleksi, bukan gulir/klik
            if (!c.pressed) break
            onEdge(c.position)
            val i = hit(c.position)
            if (i != null && i != last) { last = i; moved = true; onOver(i) }
        }
        onEdge(Offset.Unspecified)
        onEnd(moved)
    }
}

/** Indeks file di bawah jari (kunci item "indeks|nama"); null untuk header/cloud. */
fun LazyListState.fileIndexAt(p: Offset): Int? =
    layoutInfo.visibleItemsInfo.firstOrNull { p.y.toInt() in it.offset until it.offset + it.size }
        ?.let { (it.key as? String)?.substringBefore('|', "")?.toIntOrNull() }

fun LazyGridState.fileIndexAt(p: Offset): Int? =
    layoutInfo.visibleItemsInfo.firstOrNull {
        p.x.toInt() in it.offset.x until it.offset.x + it.size.width && p.y.toInt() in it.offset.y until it.offset.y + it.size.height
    }?.let { (it.key as? String)?.substringBefore('|', "")?.toIntOrNull() }
