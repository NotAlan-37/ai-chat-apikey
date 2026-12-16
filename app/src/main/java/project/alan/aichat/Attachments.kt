package project.alan.aichat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File

object Attachments {
    private const val MAX_TEXT = 1_000_000
    private const val MAX_IMAGE = 1536

    fun cameraUri(context: Context): Uri {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        val f = File(dir, "foto-" + System.currentTimeMillis() + ".jpg")
        return FileProvider.getUriForFile(context, context.packageName + ".fileprovider", f)
    }

    fun displayName(context: Context, uri: Uri): String {
        var name = uri.lastPathSegment ?: "berkas"
        runCatching {
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && c.moveToFirst()) name = c.getString(idx) ?: name
            }
        }
        return name.substringAfterLast('/')
    }

    fun load(context: Context, uri: Uri, onResult: (Attachment?, String?) -> Unit) {
        Thread {
            var att: Attachment? = null
            var err: String? = null
            try {
                val mime = context.contentResolver.getType(uri) ?: ""
                val name = displayName(context, uri)
                if (mime.startsWith("image/")) {
                    val bmp = readScaled(context, uri)
                    if (bmp == null) {
                        err = "Gambar tidak bisa dibaca."
                    } else {
                        val out = ByteArrayOutputStream()
                        bmp.compress(Bitmap.CompressFormat.JPEG, 80, out)
                        val bytes = out.toByteArray()
                        val dir = File(context.filesDir, "attach").apply { mkdirs() }
                        val f = File(dir, "img_" + System.currentTimeMillis() + "_" + (100..999).random() + ".jpg")
                        val saved = runCatching { f.writeBytes(bytes); f.absolutePath }.getOrDefault("")
                        att = Attachment(
                            name = name, mime = "image/jpeg", kind = "image",
                            base64 = Base64.encodeToString(bytes, Base64.NO_WRAP), bytes = bytes.size,
                            path = saved
                        )
                    }
                } else if (mime == "application/pdf" || name.lowercase().endsWith(".pdf")) {
                    err = "PDF belum didukung. Kirim teksnya atau ubah dulu jadi gambar."
                } else {
                    val input = context.contentResolver.openInputStream(uri)
                    if (input == null) {
                        err = "Berkas tidak bisa dibaca."
                    } else {
                        // Baca berbatas: jangan pernah memuat berkas raksasa ke memori.
                        val bytes = input.use { readBounded(it, MAX_TEXT) }
                        if (bytes == null) err = "Berkas terlalu besar (maks 1 MB untuk teks)."
                        else if (bytes.any { it == 0.toByte() }) err = "Berkas ini bukan teks. Hanya gambar dan berkas teks yang didukung."
                        else {
                            att = Attachment(
                                name = name, mime = mime.ifBlank { "text/plain" }, kind = "text",
                                text = String(bytes, Charsets.UTF_8), bytes = bytes.size
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                err = "Gagal membaca berkas: " + (e.message ?: "tidak diketahui")
            }
            Handler(Looper.getMainLooper()).post { onResult(att, err) }
        }.start()
    }

    /** Baca paling banyak [max] byte; null kalau berkas lebih besar dari batas. */
    private fun readBounded(input: java.io.InputStream, max: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            if (out.size() + n > max) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    private fun readScaled(context: Context, uri: Uri): Bitmap? {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        val w = opts.outWidth
        val h = opts.outHeight
        if (w <= 0 || h <= 0) return null
        var sample = 1
        while (w / sample > MAX_IMAGE * 2 || h / sample > MAX_IMAGE * 2) sample *= 2
        val dec = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, dec) } ?: return null
        val max = Math.max(bmp.width, bmp.height)
        if (max <= MAX_IMAGE) return bmp
        val scale = MAX_IMAGE.toFloat() / max
        return Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true)
    }
}

/** Bitmap kecil untuk pratinjau lampiran gambar. */
fun attachmentThumb(att: Attachment, maxPx: Int = 320): ImageBitmap? {
    if (!att.isImage) return null
    return runCatching {
        val f = if (att.path.isNotBlank()) File(att.path) else null
        val bytes: ByteArray = if (f != null && f.exists()) f.readBytes()
        else if (att.base64.isNotBlank()) Base64.decode(att.base64, Base64.DEFAULT)
        else return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= maxPx && bounds.outHeight / (sample * 2) >= maxPx) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }.getOrNull()
}

fun attachmentImage(att: Attachment): ImageBitmap? {
    if (!att.isImage) return null
    return runCatching {
        if (att.base64.isNotBlank()) {
            val bytes = Base64.decode(att.base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        } else {
            val f = File(att.path)
            if (!f.exists()) null else BitmapFactory.decodeFile(f.absolutePath)?.asImageBitmap()
        }
    }.getOrNull()
}

/** Ukuran berkas dalam bentuk pendek, mis. 84 KB. */
fun fileSizeLabel(bytes: Int): String = when {
    bytes <= 0 -> ""
    bytes < 1024 -> bytes.toString() + " B"
    bytes < 1024 * 1024 -> (bytes / 1024).toString() + " KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1048576.0)
}
