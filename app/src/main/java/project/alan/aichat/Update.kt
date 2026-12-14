package project.alan.aichat

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateRelease(val version: String, val url: String, val notes: String)

object Updates {
    const val REPO = "NotAlan-37/ai-chat-apikey"
    private const val API = "https://api.github.com/repos/" + REPO + "/releases/latest"

    fun apkFile(ctx: Context): File = File(File(ctx.filesDir, "update").apply { mkdirs() }, "update.apk")

    fun tmpFile(ctx: Context): File = File(File(ctx.filesDir, "update").apply { mkdirs() }, "update.apk.tmp")

    fun clearDownload(ctx: Context) {
        runCatching { apkFile(ctx).delete() }
        runCatching { tmpFile(ctx).delete() }
    }

    /** true kalau [candidate] lebih baru dari [current]. */
    fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String): List<Int> = v.trim()
            .removePrefix("v").removePrefix("V")
            .split('.', '-', '+')
            .map { s -> s.takeWhile { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun latest(cb: (UpdateRelease?, String?) -> Unit) {
        val main = Handler(Looper.getMainLooper())
        Thread {
            var result: UpdateRelease? = null
            var error: String? = null
            try {
                val conn = (URL(API).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 20000
                    requestMethod = "GET"
                    setRequestProperty("User-Agent", "AI-Chat-Android")
                    setRequestProperty("Accept", "application/vnd.github+json")
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    error = "GitHub membalas HTTP " + code
                } else {
                    val text = conn.inputStream.bufferedReader().use { it.readText() }
                    val o = JSONObject(text)
                    val version = o.optString("tag_name", "").removePrefix("v").removePrefix("V")
                    val notes = o.optString("body", "")
                    val assets = o.optJSONArray("assets")
                    var url = ""
                    var fallback = ""
                    if (assets != null) {
                        for (i in 0 until assets.length()) {
                            val a = assets.optJSONObject(i) ?: continue
                            val name = a.optString("name", "")
                            val dl = a.optString("browser_download_url", "")
                            if (!name.endsWith(".apk", true)) continue
                            if (fallback.isBlank()) fallback = dl
                            if (name.contains("release", true)) { url = dl; break }
                        }
                    }
                    if (url.isBlank()) url = fallback
                    if (version.isBlank() || url.isBlank()) {
                        error = "Rilis terbaru tidak punya APK."
                    } else {
                        result = UpdateRelease(version, url, notes)
                    }
                }
                conn.disconnect()
            } catch (e: Exception) {
                error = e.message ?: "Gagal menghubungi GitHub."
            }
            main.post { cb(result, error) }
        }.start()
    }

    fun startDownload(ctx: Context, rel: UpdateRelease) {
        val i = Intent(ctx, UpdateService::class.java).apply {
            putExtra(UpdateService.EXTRA_URL, rel.url)
            putExtra(UpdateService.EXTRA_VERSION, rel.version)
            putExtra(UpdateService.EXTRA_NOTES, rel.notes)
        }
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(i) else ctx.startService(i)
    }

    /** Ambil sertifikat penandatangan dari berkas .RSA di META-INF di dalam APK (DER). */
    fun certBytesInApk(file: File): ByteArray? = runCatching {
        java.util.zip.ZipFile(file).use { zip ->
            val entry = zip.entries().toList()
                .firstOrNull { it.name.startsWith("META-INF/") && it.name.endsWith(".RSA", true) }
                ?: return@use null
            zip.getInputStream(entry).use { input ->
                java.security.cert.CertificateFactory.getInstance("X.509")
                    .generateCertificates(input).firstOrNull()?.encoded
            }
        }
    }.getOrNull()

    /** Sertifikat app yang sedang terpasang (DER). */
    fun installedCert(ctx: Context): ByteArray? = runCatching {
        val pm = ctx.packageManager
        if (Build.VERSION.SDK_INT >= 28) {
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES)
                .signingInfo?.apkContentsSigners?.firstOrNull()?.toByteArray()
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(ctx.packageName, android.content.pm.PackageManager.GET_SIGNATURES)
                .signatures?.firstOrNull()?.toByteArray()
        }
    }.getOrNull()

    /** True kalau APK ditandatangani kunci yang sama dengan app terpasang. */
    fun signatureMatchesInstalled(ctx: Context, file: File): Boolean {
        val a = certBytesInApk(file) ?: return false
        val b = installedCert(ctx) ?: return false
        return sameCert(a, b)
    }

    /** Dibandingkan lewat sidik jari SHA-256 supaya tahan perbedaan encoding DER. */
    fun sameCert(a: ByteArray?, b: ByteArray?): Boolean {
        if (a == null || b == null) return false
        if (a.contentEquals(b)) return true
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(a).contentEquals(md.digest(b))
    }

    fun install(ctx: Context) {
        val f = apkFile(ctx)
        if (!f.exists() || f.length() < 1024) {
            Toast.makeText(ctx, "APK update belum diunduh.", Toast.LENGTH_SHORT).show()
            return
        }
        if (!signatureMatchesInstalled(ctx, f)) {
            clearDownload(ctx)
            Toast.makeText(ctx, "APK update ditolak: tanda tangannya beda dengan app ini.", Toast.LENGTH_LONG).show()
            return
        }
        runCatching {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            val i = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            ctx.startActivity(i)
        }.onFailure {
            Toast.makeText(ctx, "Tidak bisa membuka pemasang: " + (it.message ?: "error"), Toast.LENGTH_LONG).show()
        }
    }
}

class UpdateService : Service() {
    companion object {
        const val CHANNEL = "updates"
        const val NOTIF_ID = 771
        const val EXTRA_URL = "url"
        const val EXTRA_VERSION = "version"
        const val EXTRA_NOTES = "notes"
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val url = intent?.getStringExtra(EXTRA_URL)
        val version = intent?.getStringExtra(EXTRA_VERSION) ?: ""
        val notes = intent?.getStringExtra(EXTRA_NOTES) ?: ""
        if (url.isNullOrBlank()) {
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        val nm = NotificationManagerCompat.from(this)
        val start = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mengunduh update " + version)
            .setContentText("Berjalan di latar belakang")
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(NOTIF_ID, start, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIF_ID, start)
        }
        Thread { download(nm, url, version, notes) }.start()
        return START_NOT_STICKY
    }

    private fun download(nm: NotificationManagerCompat, url: String, version: String, notes: String) {
        var ok = false
        try {
            Updates.clearDownload(this)
            val tmp = Updates.tmpFile(this)
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 30000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "AI-Chat-Android")
            }
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var last = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        done += n
                        val now = System.currentTimeMillis()
                        if (now - last > 700) {
                            last = now
                            val pct = if (total > 0) ((done * 100) / total).toInt() else 0
                            showProgress(nm, version, pct)
                        }
                    }
                }
            }
            conn.disconnect()
            if (tmp.length() < 1024) throw IllegalStateException("Berkas kosong")
            // Hanya APK bertanda tangan kunci app ini yang boleh dipasang.
            if (!Updates.signatureMatchesInstalled(this, tmp)) {
                tmp.delete()
                throw IllegalStateException("Tanda tangan APK belum cocok dengan app ini")
            }
            val apk = Updates.apkFile(this)
            runCatching { apk.delete() }
            if (!tmp.renameTo(apk)) {
                tmp.copyTo(apk, overwrite = true)
                tmp.delete()
            }
            val store = Store(this)
            store.updateVersion = version
            store.updateNotes = notes
            ok = true
        } catch (e: Exception) {
            failNotification(nm, e.message ?: "unduhan gagal")
        }
        if (ok) doneNotification(nm, version)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun showProgress(nm: NotificationManagerCompat, version: String, pct: Int) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mengunduh update " + version)
            .setProgress(100, pct, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        runCatching { nm.notify(NOTIF_ID, n) }
    }

    private fun doneNotification(nm: NotificationManagerCompat, version: String) {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Update " + version + " siap dipasang")
            .setContentText("Buka AI Chat untuk memasang")
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(NOTIF_ID + 1, n) }
    }

    private fun failNotification(nm: NotificationManagerCompat, message: String) {
        val n = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Gagal mengunduh update")
            .setContentText(message)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        runCatching { nm.notify(NOTIF_ID + 2, n) }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL, "Pembaruan aplikasi", NotificationManager.IMPORTANCE_LOW)
            ch.description = "Unduhan update AI Chat"
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(ch)
        }
    }
}

@Composable
fun UpdatePrompt(state: ChatState) {
    val p = ai()
    val context = LocalContext.current
    val rel = state.updateRelease ?: return
    val downloaded = remember(rel) {
        Updates.apkFile(context).exists() && Store(context).updateVersion == rel.version
    }
    AlertDialog(
        onDismissRequest = { state.dismissUpdate() },
        shape = RoundedCornerShape(22.dp),
        containerColor = p.surface,
        title = { Text("Update " + rel.version + " tersedia", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = p.ink) },
        text = {
            Column {
                Text("Versi terpasang: " + BuildConfig.VERSION_NAME, fontSize = 12.5.sp, color = p.muted)
                if (rel.notes.isNotBlank()) {
                    Spacer(Modifier.height(10.dp))
                    Text(rel.notes.take(500), fontSize = 13.sp, lineHeight = 19.sp, color = p.ink2)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    if (downloaded) "Update sudah diunduh dan siap dipasang."
                    else "Unduhan berjalan di latar belakang; kamu bisa menutup app.",
                    fontSize = 12.5.sp, lineHeight = 18.sp, color = p.accent
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (downloaded) {
                    Updates.install(context)
                } else {
                    Updates.startDownload(context, rel)
                    Toast.makeText(context, "Mengunduh di latar belakang", Toast.LENGTH_SHORT).show()
                    state.dismissUpdate()
                }
            }) {
                Text(if (downloaded) "Pasang" else "Unduh & pasang", fontWeight = FontWeight.SemiBold, color = p.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = { state.dismissUpdate() }) { Text("Nanti", color = p.muted) }
        }
    )
}