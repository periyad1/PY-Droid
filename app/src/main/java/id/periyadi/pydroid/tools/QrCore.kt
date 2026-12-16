package id.periyadi.pydroid.tools

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.EncodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.Result
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.IDN
import id.periyadi.pydroid.util.tr

/** Inti pemindai & pembuat QR — semuanya diproses di HP (ZXing, tanpa internet). */
object QrCore {
    private val hints: Map<DecodeHintType, Any> = mapOf(
        DecodeHintType.TRY_HARDER to true,
        DecodeHintType.CHARACTER_SET to "UTF-8",
        DecodeHintType.POSSIBLE_FORMATS to listOf(
            BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC, BarcodeFormat.PDF_417,
            BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
            BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.CODE_93, BarcodeFormat.ITF, BarcodeFormat.CODABAR,
        ),
    )

    fun newReader() = MultiFormatReader().apply { setHints(hints) }

    private fun attempt(reader: MultiFormatReader, bmp: BinaryBitmap): Result? = try {
        reader.decodeWithState(bmp)
    } catch (_: ReaderException) {
        null
    } catch (_: Throwable) {
        null
    } finally {
        reader.reset()
    }

    /** Satu kali coba: biner hibrid, lalu histogram global, lalu warna terbalik (kode putih di atas hitam). */
    fun decode(reader: MultiFormatReader, src: LuminanceSource, thorough: Boolean = true): Result? =
        attempt(reader, BinaryBitmap(HybridBinarizer(src)))
            ?: if (!thorough) null else (
                attempt(reader, BinaryBitmap(GlobalHistogramBinarizer(src)))
                    ?: attempt(reader, BinaryBitmap(HybridBinarizer(src.invert())))
                )

    /** Bingkai kamera (bidang Y). [mode] bergiliran per bingkai agar ringan: 0 normal, 1 diputar 90°, 2 terbalik. */
    fun decodeFrame(reader: MultiFormatReader, y: ByteArray, w: Int, h: Int, stride: Int, mode: Int): Result? = when (mode) {
        1 -> {
            // Barcode garis yang dipegang tegak (HP potret) terbaca sebagai vertikal di sensor → putar.
            val out = ByteArray(w * h)
            var i = 0
            for (x in 0 until w) for (yy in h - 1 downTo 0) out[i++] = y[yy * stride + x]
            attempt(reader, BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(out, h, w, 0, 0, h, w, false))))
        }
        2 -> attempt(reader, BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(y, stride, h, 0, 0, w, h, false).invert())))
        else -> attempt(reader, BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(y, stride, h, 0, 0, w, h, false))))
    }

    /** Pindai dari gambar (galeri/screenshot). */
    fun decodeImage(ctx: Context, uri: Uri): Result? {
        val src = ImageDecoder.createSource(ctx.contentResolver, uri)
        var bmp = ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            dec.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val m = maxOf(info.size.width, info.size.height)
            if (m > 2000) { val f = 2000f / m; dec.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt()) }
        }
        val reader = newReader()
        repeat(2) { turn ->
            val w = bmp.width; val h = bmp.height
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, 0, 0, w, h)
            decode(reader, RGBLuminanceSource(w, h, px))?.let { return it }
            if (turn == 0) bmp = Bitmap.createBitmap(bmp, 0, 0, w, h, Matrix().apply { postRotate(90f) }, false)
        }
        return null
    }

    // ---------- Membuat QR ----------
    fun generate(text: String, size: Int = 900): Bitmap {
        val m = QRCodeWriter().encode(
            text, BarcodeFormat.QR_CODE, size, size,
            mapOf(EncodeHintType.CHARACTER_SET to "UTF-8", EncodeHintType.MARGIN to 2, EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M),
        )
        val w = m.width; val h = m.height
        val px = IntArray(w * h)
        for (y in 0 until h) { val o = y * w; for (x in 0 until w) px[o + x] = if (m[x, y]) Color.BLACK else Color.WHITE }
        return Bitmap.createBitmap(px, w, h, Bitmap.Config.ARGB_8888)
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\"", "\\\"")

    /** Format standar QR Wi-Fi (dibaca kamera Android/iPhone). type: WPA, WEP, nopass. */
    fun wifiPayload(ssid: String, pass: String, type: String, hidden: Boolean): String =
        "WIFI:T:$type;S:${esc(ssid)};" + (if (type != "nopass") "P:${esc(pass)};" else "") + (if (hidden) "H:true;" else "") + ";"

    fun saveToGallery(ctx: Context, bmp: Bitmap, name: String): Boolean {
        val v = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/PY-Droid")
        }
        val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: return false
        return ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
    }

    /** Berkas sementara untuk dibagikan (cache/qr/, dibersihkan otomatis oleh sistem bila perlu). */
    fun shareFile(ctx: Context, bmp: Bitmap): File {
        val dir = File(ctx.cacheDir, "qr").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        return File(dir, "PY-Droid-QR.png").also { f -> f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    // ---------- Keamanan tautan ----------
    private val shorteners = setOf(
        "bit.ly", "s.id", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "cutt.ly", "rb.gy", "shorturl.at",
        "tiny.cc", "rebrand.ly", "v.gd", "buff.ly", "lnkd.in", "t.ly", "bitly.ws",
    )

    data class UrlCheck(val host: String, val warnings: List<String>, val safeScheme: Boolean)

    fun checkUrl(raw: String): UrlCheck {
        val u = runCatching { Uri.parse(raw.trim()) }.getOrNull()
        val scheme = u?.scheme?.lowercase() ?: ""
        val host = u?.host?.lowercase() ?: ""
        val w = mutableListOf<String>()
        val safeScheme = scheme == "http" || scheme == "https"
        if (!safeScheme) w += tr("Bukan tautan web biasa (skema \"$scheme\") — tidak dibuka otomatis.", "Not a normal web link (scheme \"$scheme\") — won't be opened.")
        if (scheme == "http") w += tr("Tidak terenkripsi (http, bukan https).", "Not encrypted (http, not https).")
        if (host.split('.').any { it.startsWith("xn--") }) {
            val uni = runCatching { IDN.toUnicode(host) }.getOrDefault(host)
            w += tr("Nama domain memakai huruf khusus ($uni) — bisa meniru situs lain.", "Domain uses special characters ($uni) — may imitate another site.")
        }
        if (Regex("^\\d{1,3}(\\.\\d{1,3}){3}$").matches(host) || host.startsWith("[")) w += tr("Alamat berupa IP, bukan nama situs.", "Address is a raw IP, not a site name.")
        if (host in shorteners) w += tr("Tautan pemendek — tujuan aslinya tersembunyi.", "Link shortener — the real destination is hidden.")
        if (u?.userInfo != null) w += tr("Ada \"@\" sebelum domain — trik umum untuk menyamarkan situs.", "Contains \"@\" before the domain — a common disguise trick.")
        if ((u?.path ?: "").lowercase().endsWith(".apk")) w += tr("Mengunduh berkas APK (aplikasi) — pasang hanya dari sumber tepercaya.", "Downloads an APK (app) — install only from trusted sources.")
        return UrlCheck(host, w, safeScheme)
    }

    // ---------- QRIS / kode pembayaran EMVCo (merchant-presented) ----------
    data class Qris(
        val isQris: Boolean,
        val merchant: String?,
        val city: String?,
        val postal: String?,
        val nmid: String?,
        val criteria: String?,
        val providers: List<String>,
        val amount: String?,
        val dynamic: Boolean,
        val crcOk: Boolean?,
        val tip: String?,
        val bill: String?,
    )

    private fun tlv(s: String): LinkedHashMap<String, String>? {
        val m = LinkedHashMap<String, String>()
        var i = 0
        while (i < s.length) {
            if (i + 4 > s.length) return null
            val t = s.substring(i, i + 2)
            val l = s.substring(i + 2, i + 4).toIntOrNull() ?: return null
            if (i + 4 + l > s.length) return null
            m[t] = s.substring(i + 4, i + 4 + l)
            i += 4 + l
        }
        return m
    }

    /** CRC-16/CCITT-FALSE (poly 0x1021, awal 0xFFFF) — standar EMVCo tag 63. */
    private fun crc16(s: String): String {
        var c = 0xFFFF
        for (b in s.toByteArray(Charsets.UTF_8)) {
            c = c xor ((b.toInt() and 0xFF) shl 8)
            repeat(8) { c = if (c and 0x8000 != 0) ((c shl 1) xor 0x1021) and 0xFFFF else (c shl 1) and 0xFFFF }
        }
        return "%04X".format(c)
    }

    private val providerNames = mapOf(
        "ID.DANA.WWW" to "DANA", "ID.CO.QRIS.WWW" to "QRIS", "COM.GO-JEK.WWW" to "GoPay", "ID.CO.GOPAY.WWW" to "GoPay",
        "ID.CO.SHOPEE.WWW" to "ShopeePay", "ID.LINKAJA.WWW" to "LinkAja", "ID.CO.TELKOMSEL.WWW" to "LinkAja",
        "ID.OVO.WWW" to "OVO", "ID.CO.OVO.WWW" to "OVO", "ID.CO.BCA.WWW" to "BCA", "ID.CO.BANKMANDIRI.WWW" to "Mandiri",
        "ID.CO.BNI.WWW" to "BNI", "ID.CO.BRI.WWW" to "BRI", "ID.CO.BANKBSI.WWW" to "BSI", "ID.CO.CIMBNIAGA.WWW" to "CIMB Niaga",
        "ID.CO.BTN.WWW" to "BTN", "ID.CO.PERMATABANK.WWW" to "Permata", "ID.CO.BANKDKI.WWW" to "Bank DKI",
    )

    private fun provider(gui: String): String = providerNames[gui.uppercase()] ?: gui.uppercase()
        .removePrefix("ID.").removePrefix("CO.").removePrefix("COM.").removeSuffix(".WWW")

    /** null bila bukan kode pembayaran EMVCo. */
    fun parseQris(raw: String): Qris? {
        val s = raw.trim()
        if (!s.startsWith("000201")) return null
        val top = tlv(s) ?: return null
        val providers = mutableListOf<String>()
        var nmid: String? = null
        var criteria: String? = null
        var isQris = top["58"] == "ID"
        for (id in 26..51) {
            val sub = top[id.toString()]?.let { tlv(it) } ?: continue
            val gui = sub["00"] ?: continue
            if (gui.contains("QRIS", true)) {
                isQris = true
                nmid = sub["02"] ?: nmid
            } else providers += provider(gui)
            sub["03"]?.let { criteria = it }
        }
        val crcOk = top["63"]?.let { c -> if (c.length == 4 && s.endsWith(c)) crc16(s.dropLast(4)).equals(c, true) else false }
        val tip = when (top["55"]) {
            "01" -> tr("Pembayar boleh menambah tip", "Payer may add a tip")
            "02" -> top["56"]?.let { tr("Biaya tetap $it", "Fixed fee $it") }
            "03" -> top["57"]?.let { tr("Biaya $it%", "Fee $it%") }
            else -> null
        }
        val extra = top["62"]?.let { tlv(it) }
        return Qris(
            isQris = isQris,
            merchant = top["59"]?.trim(),
            city = top["60"]?.trim(),
            postal = top["61"],
            nmid = nmid,
            criteria = when (criteria?.uppercase()) {
                "UMI" -> tr("Usaha mikro (UMI)", "Micro business (UMI)")
                "UKE" -> tr("Usaha kecil (UKE)", "Small business (UKE)")
                "UME" -> tr("Usaha menengah (UME)", "Medium business (UME)")
                "UBE" -> tr("Usaha besar (UBE)", "Large business (UBE)")
                "URE" -> tr("Reguler (URE)", "Regular (URE)")
                else -> criteria
            },
            providers = providers.distinct(),
            amount = top["54"]?.let { a ->
                val v = a.toDoubleOrNull() ?: return@let a
                if (top["53"] == "360" || top["53"] == null) "Rp" + java.text.NumberFormat.getNumberInstance(java.util.Locale("in", "ID")).format(v)
                else a + " (" + (top["53"] ?: "") + ")"
            },
            dynamic = top["01"] == "12",
            crcOk = crcOk,
            tip = tip,
            bill = extra?.get("01") ?: extra?.get("05"),
        )
    }

    fun formatName(f: BarcodeFormat): String = when (f) {
        BarcodeFormat.QR_CODE -> "QR Code"
        BarcodeFormat.DATA_MATRIX -> "Data Matrix"
        BarcodeFormat.PDF_417 -> "PDF417"
        BarcodeFormat.AZTEC -> "Aztec"
        else -> f.name.replace('_', '-')
    }
}

/** Riwayat pindaian — hanya di penyimpanan pribadi aplikasi; bisa dimatikan/dihapus. */
data class QrEntry(val time: Long, val format: String, val text: String)

object QrHistory {
    private const val MAX = 100
    val items = MutableStateFlow<List<QrEntry>>(emptyList())
    private var loaded = false

    private fun file(ctx: Context) = File(ctx.filesDir, "qr_history.json")

    fun load(ctx: Context) {
        if (loaded) return
        loaded = true
        items.value = runCatching {
            val a = JSONArray(file(ctx).readText())
            (0 until a.length()).map { i -> a.getJSONObject(i).let { QrEntry(it.getLong("t"), it.getString("f"), it.getString("x")) } }
        }.getOrDefault(emptyList())
    }

    private fun save(ctx: Context) = runCatching {
        val a = JSONArray()
        items.value.forEach { a.put(JSONObject().put("t", it.time).put("f", it.format).put("x", it.text)) }
        file(ctx).writeText(a.toString())
    }

    fun add(ctx: Context, format: String, text: String) {
        load(ctx)
        items.value = (listOf(QrEntry(System.currentTimeMillis(), format, text)) + items.value.filter { it.text != text }).take(MAX)
        save(ctx)
    }

    fun remove(ctx: Context, e: QrEntry) { items.value = items.value - e; save(ctx) }

    fun clear(ctx: Context) { items.value = emptyList(); file(ctx).delete() }
}
